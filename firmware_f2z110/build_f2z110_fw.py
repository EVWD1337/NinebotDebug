import os, pathlib, shutil, struct, subprocess, zlib, hashlib, sys
from capstone import Cs, CS_ARCH_ARM, CS_MODE_THUMB

PROJ = pathlib.Path(__file__).resolve().parent.parent
FW_DIR = PROJ / "firmware_f2z110"
ASSETS = PROJ / "app" / "src" / "main" / "assets"

def find_zig() -> pathlib.Path:
    env_zig = os.environ.get("ZIG")
    if env_zig and pathlib.Path(env_zig).is_file():
        return pathlib.Path(env_zig)
    found = shutil.which("zig")
    if found:
        return pathlib.Path(found)
    local_fallback = PROJ.parent / ".toolchain" / "zig" / ("zig.exe" if os.name == "nt" else "zig")
    if local_fallback.is_file():
        return local_fallback
    raise FileNotFoundError("zig compiler not found; install Zig 0.13+ or set ZIG=/path/to/zig")

FLASH_BASE = 0x00010400
CAVE_OFF   = 0x0648A0
CAVE_VA    = FLASH_BASE + CAVE_OFF   # 0x00074CA0

HOOK_RGB_OFF = 0x019FD8
HOOK_RX_OFF  = 0x02B6A0
SBRK_LIT_OFF = 0x0426EC
SPEED_CAP_OFF = 0x271A4  # VA 0x000375A4: bgt #0x37676 (67 dc) -> nop (00 bf), exact match to F2Z_DIS_v865_25.bin

# ---------------- Ninebot TEA (exact match to NinebotTea.java) ----------------
DEFAULT_KEY = bytes([
    0xFE, 0x80, 0x1C, 0xB2,
    0xD1, 0xEF, 0x41, 0xA6,
    0xA4, 0x17, 0x31, 0xF5,
    0xA0, 0x68, 0x24, 0xF0,
])
DELTA = 0x9E3779B9
ROUNDS = 32
MASK32 = 0xFFFFFFFF

def tea_checksum(data: bytes) -> int:
    s = 0
    for i in range(0, len(data), 4):
        s = (s + struct.unpack_from("<I", data, i)[0]) & MASK32
    folded = ((s >> 16) & 0xFFFF) | ((s & 0xFFFF) << 16)
    return (~folded) & MASK32

def update_key(key):
    res = []
    for idx in range(4):
        val = key[idx]
        upd = 0
        for b in range(4):
            src = (val >> (b * 8)) & 0xFF
            tr = (src + idx * 4 + b) & 0xFF
            upd |= tr << (b * 8)
        res.append(upd)
    return res

def tea_decrypt(data: bytes) -> bytes:
    assert len(data) > 0 and len(data) % 8 == 0
    out = bytearray(len(data))
    key = list(struct.unpack("<4I", DEFAULT_KEY))
    prev0, prev1 = 0, 0
    processed = 0
    for off in range(0, len(data), 8):
        if processed == 1024:
            key = update_key(key)
            processed = 0
        c0, c1 = struct.unpack_from("<2I", data, off)
        y, z = c0, c1
        s = (DELTA * ROUNDS) & MASK32
        k0, k1, k2, k3 = key
        for _ in range(ROUNDS):
            z = (z - ((((y << 4) & MASK32) + k2) ^ ((y + s) & MASK32) ^ ((y >> 5) + k3))) & MASK32
            y = (y - ((((z << 4) & MASK32) + k0) ^ ((z + s) & MASK32) ^ ((z >> 5) + k1))) & MASK32
            s = (s - DELTA) & MASK32
        struct.pack_into("<2I", out, off, y ^ prev0, z ^ prev1)
        prev0, prev1 = c0, c1
        processed += 8
    expected = struct.unpack_from("<I", out, len(out) - 4)[0]
    actual = tea_checksum(out[:-4])
    if expected != actual:
        raise ValueError(f"TEA checksum mismatch: {expected:#x} != {actual:#x}")
    return bytes(out[:-4])

def tea_encrypt(plain: bytes) -> bytes:
    # Plain + 4-byte checksum must be multiple of 8
    assert (len(plain) + 4) % 8 == 0, f"Plain len {len(plain)} + 4 not multiple of 8"
    buf = plain + struct.pack("<I", tea_checksum(plain))
    out = bytearray(len(buf))
    key = list(struct.unpack("<4I", DEFAULT_KEY))
    prev0, prev1 = 0, 0
    processed = 0
    for off in range(0, len(buf), 8):
        if processed == 1024:
            key = update_key(key)
            processed = 0
        p0, p1 = struct.unpack_from("<2I", buf, off)
        y = p0 ^ prev0
        z = p1 ^ prev1
        s = 0
        k0, k1, k2, k3 = key
        for _ in range(ROUNDS):
            s = (s + DELTA) & MASK32
            y = (y + ((((z << 4) & MASK32) + k0) ^ ((z + s) & MASK32) ^ ((z >> 5) + k1))) & MASK32
            z = (z + ((((y << 4) & MASK32) + k2) ^ ((y + s) & MASK32) ^ ((y >> 5) + k3))) & MASK32
        struct.pack_into("<2I", out, off, y, z)
        prev0, prev1 = y, z
        processed += 8
    return bytes(out)

def encode_thumb_bw(src_va: int, dst_va: int) -> bytes:
    # Thumb-2 unconditional B.W T4 encoding
    diff = dst_va - (src_va + 4)
    assert diff % 2 == 0 and -16777216 <= diff <= 16777214, f"B.W out of range: {diff}"
    S = 1 if diff < 0 else 0
    imm25 = diff & 0x1FFFFFF
    I1 = (imm25 >> 23) & 1
    I2 = (imm25 >> 22) & 1
    imm10 = (imm25 >> 12) & 0x3FF
    imm11 = (imm25 >> 1) & 0x7FF
    J1 = (1 ^ I1) ^ S
    J2 = (1 ^ I2) ^ S
    hw1 = 0xF000 | (S << 10) | imm10
    hw2 = 0x9000 | (J1 << 13) | (J2 << 11) | imm11
    return struct.pack("<2H", hw1, hw2)

def parse_elf32(elf_bytes: bytes):
    assert elf_bytes[:4] == b"\x7fELF"
    e_shoff = struct.unpack_from("<I", elf_bytes, 32)[0]
    e_shentsize, e_shnum, e_shstrndx = struct.unpack_from("<3H", elf_bytes, 46)
    shdrs = []
    for i in range(e_shnum):
        o = e_shoff + i * e_shentsize
        shdrs.append(struct.unpack_from("<10I", elf_bytes, o))
    shstr_off = shdrs[e_shstrndx][4]
    def get_str(base_off, idx):
        end = elf_bytes.index(b"\x00", base_off + idx)
        return elf_bytes[base_off + idx:end].decode("ascii", errors="replace")

    sections = {}
    symbols = {}
    for sh in shdrs:
        name = get_str(shstr_off, sh[0])
        sh_type, sh_flags, sh_addr, sh_offset, sh_size, sh_link = sh[1], sh[2], sh[3], sh[4], sh[5], sh[6]
        sections[name] = (sh_type, sh_flags, sh_addr, sh_offset, sh_size)
        if sh_type == 2:  # SHT_SYMTAB
            str_off = shdrs[sh_link][4]
            for so in range(sh_offset, sh_offset + sh_size, 16):
                st_name, st_value, st_size, st_info, st_other, st_shndx = struct.unpack_from("<3I2BH", elf_bytes, so)
                sname = get_str(str_off, st_name)
                if sname:
                    symbols[sname] = (st_value, st_size, st_shndx)
    return sections, symbols

def main():
    zig_bin = find_zig()
    c_src = FW_DIR / "f2z110_lighting.c"
    ld_scr = FW_DIR / "linker.ld"
    elf_out = FW_DIR / "f2z110_lighting.elf"
    bin_out = FW_DIR / "f2z110_lighting.bin"

    cmd = [
        str(zig_bin), "cc",
        "-target", "thumb-freestanding-eabi",
        "-mcpu=cortex_m4",
        "-Os", "-fno-lto", "-g",
        "-Wall", "-Wextra", "-Werror",
        "-ffreestanding", "-fno-builtin", "-fno-exceptions",
        "-fno-unwind-tables", "-fno-asynchronous-unwind-tables",
        "-ffunction-sections", "-fdata-sections",
        "-nostdlib",
        f"-T{ld_scr}",
        "-Wl,--gc-sections,-e,hook_rgb_flush_trampoline",
        "-o", str(elf_out),
        str(c_src),
    ]
    print("Compiling:", " ".join(cmd))
    subprocess.run(cmd, check=True)

    elf_bytes = elf_out.read_bytes()
    sections, symbols = parse_elf32(elf_bytes)
    print("ELF sections:")
    for name, (st, sf, addr, off, sz) in sections.items():
        if sz > 0 and (sf & 2):  # SHF_ALLOC
            print(f"  {name:<16s} addr=0x{addr:08x} off=0x{off:x} size=0x{sz:x} ({sz}B)")
            assert name in (".f2z_config", ".text"), f"Unexpected alloc section {name}!"

    # Build flat cave binary starting at CAVE_VA
    cfg_sec = sections[".f2z_config"]
    txt_sec = sections[".text"]
    assert cfg_sec[2] == CAVE_VA, f".f2z_config at {cfg_sec[2]:#x} != {CAVE_VA:#x}"
    assert cfg_sec[4] == 0x50, f".f2z_config size {cfg_sec[4]} != 0x50"
    assert txt_sec[2] == CAVE_VA + 0x50, f".text at {txt_sec[2]:#x} != {CAVE_VA+0x50:#x}"

    cave = bytearray(0x50 + txt_sec[4])
    cave[0:0x50] = elf_bytes[cfg_sec[3]:cfg_sec[3] + 0x50]
    cave[0x50:0x50 + txt_sec[4]] = elf_bytes[txt_sec[3]:txt_sec[3] + txt_sec[4]]
    # Pad cave to 4-byte multiple
    while len(cave) % 4 != 0:
        cave.append(0)
    bin_out.write_bytes(cave)

    va_rgb = symbols["hook_rgb_flush_trampoline"][0] & ~1
    va_rx  = symbols["hook_rx_trampoline"][0] & ~1
    va_cfg = symbols["f2z_cfg"][0]
    print(f"Symbols: f2z_cfg=0x{va_cfg:08x}, hook_rgb=0x{va_rgb:08x}, hook_rx=0x{va_rx:08x}, cave_len={len(cave)}B")
    assert va_cfg == CAVE_VA

    # Load clean stock F2z 110 DIS v865
    stock_enc = (ASSETS / "F2Z_DIS_v865_stock.bin").read_bytes()
    stock_dec = tea_decrypt(stock_enc)
    assert stock_dec[:12] == b"RAW F2ZVCU\x00\x00"
    stock_plen = struct.unpack_from("<I", stock_dec, 0x0C)[0]
    assert stock_plen == CAVE_OFF, f"Unexpected stock plen {stock_plen:#x}"

    hdr = bytearray(stock_dec[:0x400])
    payload = bytearray(stock_dec[0x400:0x400 + stock_plen])

    # Verify original bytes before patching!
    assert struct.unpack_from("<I", payload, SBRK_LIT_OFF)[0] == 0x2002FC00
    assert payload[HOOK_RGB_OFF:HOOK_RGB_OFF + 4] == bytes.fromhex("0f4b10b4")
    assert payload[HOOK_RX_OFF:HOOK_RX_OFF + 4]   == bytes.fromhex("30b5cbb0")
    assert payload[SPEED_CAP_OFF:SPEED_CAP_OFF + 2] == bytes.fromhex("67dc")

    # 1. Shrink _sbrk heap top: 0x2002FC00 -> 0x2002FB00 (reserving 256B at 0x2002FB00..0x2002FBFF)
    struct.pack_into("<I", payload, SBRK_LIT_OFF, 0x2002FB00)

    # 1b. Apply original repo 25 km/h speedometer display-cap patch (identical to F2Z_DIS_v865_25.bin)
    payload[SPEED_CAP_OFF:SPEED_CAP_OFF + 2] = bytes.fromhex("00bf")

    # 2. Patch Hook 1 (RGB flush) & Hook 2 (BLE RX)
    bw_rgb = encode_thumb_bw(FLASH_BASE + HOOK_RGB_OFF, va_rgb)
    bw_rx  = encode_thumb_bw(FLASH_BASE + HOOK_RX_OFF,  va_rx)
    payload[HOOK_RGB_OFF:HOOK_RGB_OFF + 4] = bw_rgb
    payload[HOOK_RX_OFF:HOOK_RX_OFF + 4]   = bw_rx

    # Verify B.W & NOP disassembly with Capstone!
    md = Cs(CS_ARCH_ARM, CS_MODE_THUMB)
    spd_ins = list(md.disasm(payload[SPEED_CAP_OFF:SPEED_CAP_OFF + 2], FLASH_BASE + SPEED_CAP_OFF))
    assert len(spd_ins) == 1 and spd_ins[0].mnemonic == "nop"
    print(f"  Speed25   @0x{SPEED_CAP_OFF:05x}: {spd_ins[0].mnemonic} (display cap >25.099 km/h unlocked)")
    for label, off, bs, exp_va in [
        ("Hook1 RGB", HOOK_RGB_OFF, bw_rgb, va_rgb),
        ("Hook2 RX",  HOOK_RX_OFF,  bw_rx,  va_rx),
    ]:
        ins = list(md.disasm(bs, FLASH_BASE + off))
        assert len(ins) == 1 and ins[0].mnemonic == "b.w"
        print(f"  {label} @0x{off:05x}: {ins[0].mnemonic} {ins[0].op_str} (expected 0x{exp_va:08x})")
        assert int(ins[0].op_str.lstrip("#"), 16) == exp_va

    # 3. Append cave & update header length + CRC-32
    payload.extend(cave)
    new_plen = len(payload)
    new_crc = zlib.crc32(payload) & 0xFFFFFFFF
    struct.pack_into("<I", hdr, 0x0C, new_plen)
    struct.pack_into("<I", hdr, 0x10, new_crc)

    plain = bytes(hdr) + bytes(payload)
    # Pad with 4 zero bytes if needed so (len(plain) + 4) % 8 == 0
    if (len(plain) + 4) % 8 != 0:
        plain += b"\x00" * (8 - ((len(plain) + 4) % 8))
    assert (len(plain) + 4) % 8 == 0

    enc = tea_encrypt(plain)
    # Round-trip verify!
    dec_check = tea_decrypt(enc)
    assert dec_check == plain
    assert (zlib.crc32(dec_check[0x400:0x400 + new_plen]) & 0xFFFFFFFF) == new_crc

    out_asset = ASSETS / "F2Z_DIS_v865_lighting_v1.bin"
    out_asset.write_bytes(enc)
    (FW_DIR / "F2Z_DIS_v865_lighting_v1.dec").write_bytes(plain)
    sha256 = hashlib.sha256(enc).hexdigest().upper()
    print(f"\nSUCCESS: Wrote {out_asset}")
    print(f"  encrypted_size = {len(enc)} bytes")
    print(f"  payload_len    = 0x{new_plen:x} ({new_plen} bytes, cave={len(cave)} bytes)")
    print(f"  header_crc32   = 0x{new_crc:08x}")
    print(f"  config_file_off= 0x{0x400 + CAVE_OFF:x} (magic='F2ZL')")
    print(f"  sha256         = {sha256}")

if __name__ == "__main__":
    main()
