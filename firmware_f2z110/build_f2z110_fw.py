import os, pathlib, shutil, struct, subprocess, tempfile, zlib, hashlib, sys
from capstone import Cs, CS_ARCH_ARM, CS_MODE_THUMB

PROJ = pathlib.Path(__file__).resolve().parent.parent
FW_DIR = PROJ / "firmware_f2z110"
ASSETS = PROJ / "app" / "src" / "main" / "assets"

FLASH_BASE = 0x00010400

# All 9 supported modern Cortex-M4 Ninebot DIS models (excluding MZMIX2024 which has its own v14 suite).
# Only F2Z_110 has been real-vehicle verified; all other 8 models are emulation-verified ONLY (untested on hardware!).
MODEL_SPECS = [
    {
        "id": "F2Z_110",
        "stock": "F2Z_DIS_v865_stock.bin",
        "speed": "F2Z_DIS_v865_25.bin",
        "out":   "F2Z_DIS_v865_lighting_v1.bin",
        "magic": b"RAW F2ZVCU\x00\x00",
        "cave_off": 0x0648A0,
        "hook_rgb_off": 0x019FD8,
        "rgb_orig4": "0f4b10b4",
        "rgb_9b_lr": 0,
        "rgb_ctx": 0x2000F5A0,
        "rgb_led": 0x2000F5AD,
        "stock_rgb_state": 0x200106A0,
        "headlight_dim": 0x20000ACC,
        "sbrk_lit_off": 0x0426EC,
        "off_get_tick": 0x041204,
        "off_get_data": 0x015A08,
        "off_reg_read": 0x02D364,
        "addr_reg_table": 0x0006704C,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": 0x02B6A0,
        "verified_on_vehicle": True,
    },
    {
        "id": "F2Z_110MAX",
        "stock": "F2Z_110MAX_DIS_2401_stock.bin",
        "speed": "F2Z_110MAX_DIS_2401_speed.bin",
        "out":   "F2Z_110MAX_DIS_2401_lighting_v1.bin",
        "magic": b"RAW D3X2FCT\x00",
        "cave_off": 0x067194,
        "hook_rgb_off": 0x01D9A0,
        "rgb_orig4": "0f4b10b4",
        "rgb_9b_lr": 0,
        "rgb_ctx": 0x2000FCA0,
        "rgb_led": 0x2000FCAD,
        "stock_rgb_state": 0x20010DA0,
        "headlight_dim": 0x20000C38,
        "sbrk_lit_off": 0x048E50,
        "off_get_tick": 0x047918,
        "off_get_data": 0x01A0E4,
        "off_reg_read": 0x032CDC,
        "addr_reg_table": 0x0006F144,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "CZ90",
        "stock": "CZ90_DIS_v1323_stock.bin",
        "speed": "CZ90_DIS_v1323_speed.bin",
        "out":   "CZ90_DIS_v1323_lighting_v1.bin",
        "magic": b"RAW CzMIXVCU",
        "cave_off": 0x06AB04,
        "hook_rgb_off": 0x01E828,
        "rgb_orig4": "0f4b10b4",
        "rgb_9b_lr": 0,
        "rgb_ctx": 0x2000F940,
        "rgb_led": 0x2000F94D,
        "stock_rgb_state": 0x20010A40,
        "headlight_dim": 0x20000B44,
        "sbrk_lit_off": 0x046D28,
        "off_get_tick": 0x045840,
        "off_get_data": 0x01A24C,
        "off_reg_read": 0x031998,
        "addr_reg_table": 0x0006CA60,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "MZMIX25",
        "stock": "MZMIX25_stock.bin",
        "speed": "MZMIX25_speed.bin",
        "out":   "MZMIX25_DIS_lighting_v1.bin",
        "magic": b"RAW MZPROVC1",
        "cave_off": 0x064838,
        "hook_rgb_off": 0x018F88,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x2000F568,
        "rgb_led": 0x2000F56C,
        "stock_rgb_state": 0x20013B4C,
        "headlight_dim": 0x20013B7C,
        "sbrk_lit_off": 0x043074,
        "off_get_tick": 0x041B3C,
        "off_get_data": 0x014C04,
        "off_reg_read": 0x02D8F4,
        "addr_reg_table": 0x00068AB0,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "MMAX2_110P",
        "stock": "MMAX2_110P_stock.bin",
        "speed": "MMAX2_110P_speed.bin",
        "out":   "MMAX2_110P_DIS_lighting_v1.bin",
        "magic": b"RAW D2X2FCT\x00",
        "cave_off": 0x0690C8,
        "hook_rgb_off": 0x01E7F0,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x200100E0,
        "rgb_led": 0x200100E4,
        "stock_rgb_state": 0x2001476C,
        "headlight_dim": 0x2001479C,
        "sbrk_lit_off": 0x04B120,
        "off_get_tick": 0x049BE8,
        "off_get_data": 0x01A99C,
        "off_reg_read": 0x034F18,
        "addr_reg_table": 0x00071308,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "MMAX110_MK2",
        "stock": "MMAX110_MK2_stock.bin",
        "speed": None,
        "out":   "MMAX110_MK2_DIS_lighting_v1.bin",
        "magic": b"RAW D2X2FCT\x00",
        "cave_off": 0x069DDC,
        "hook_rgb_off": 0x01EFC0,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x20011324,
        "rgb_led": 0x20011328,
        "stock_rgb_state": 0x20015CEC,
        "headlight_dim": 0x20015D1C,
        "sbrk_lit_off": 0x04EA18,
        "off_get_tick": 0x04D4E0,
        "off_get_data": 0x01AF9C,
        "off_reg_read": 0x035B1C,
        "addr_reg_table": 0x00071FF4,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "MZ3_30",
        "stock": "MZ3_30_original.bin",
        "speed": "MZ3_30_speed.bin",
        "out":   "MZ3_30_DIS_lighting_v1.bin",
        "magic": b"RAW 95PROVC1",
        "cave_off": 0x065D34,
        "hook_rgb_off": 0x017AF4,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x2000F4A0,
        "rgb_led": 0x2000F4A4,
        "stock_rgb_state": 0x20013ADC,
        "headlight_dim": 0x20013B0C,
        "sbrk_lit_off": 0x042AF4,
        "off_get_tick": 0x0415BC,
        "off_get_data": 0x0132C4,
        "off_reg_read": 0x02D300,
        "addr_reg_table": 0x000695F4,
        "reg_bd_off": 0x17A,
        "reg_read_arg2": 0,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "FZ330",
        "stock": "FZ330_DIS_61358_stock.bin",
        "speed": "FZ330_DIS_61358_speed_v4.bin",
        "out":   "FZ330_DIS_61358_lighting_v1.bin",
        "magic": b"RAW 24X03\x00\x00\x00",
        "cave_off": 0x0628F4,
        "hook_rgb_off": 0x015260,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x20011678,
        "rgb_led": 0x2001167C,
        "stock_rgb_state": 0x20016D34,
        "headlight_dim": 0x20016D64,
        "sbrk_lit_off": 0x03C270,
        "off_get_tick": 0x03AD88,
        "off_get_data": 0x00FE14,
        "off_reg_read": 0x027D70,
        "addr_reg_table": 0x20003704,
        "reg_bd_off": 0x17C,
        "reg_read_arg2": 2,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
    {
        "id": "FZ3_110",
        "stock": "FZ3_110_DIS_v14_1_11_stock.bin",
        "speed": "FZ3_110_DIS_v14_1_11_speed.bin",
        "out":   "FZ3_110_DIS_v14_1_11_lighting_v1.bin",
        "magic": b"RAW 24X03\x00\x00\x00",
        "cave_off": 0x064860,
        "hook_rgb_off": 0x0158D4,
        "rgb_orig4": "70b50e4c",
        "rgb_9b_lr": 1,
        "rgb_ctx": 0x200118E8,
        "rgb_led": 0x200118EC,
        "stock_rgb_state": 0x2001723C,
        "headlight_dim": 0x2001726C,
        "sbrk_lit_off": 0x03D5B0,
        "off_get_tick": 0x03C0C8,
        "off_get_data": 0x010474,
        "off_reg_read": 0x0290B4,
        "addr_reg_table": 0x20003884,
        "reg_bd_off": 0x17C,
        "reg_read_arg2": 2,
        "rx_stock_off": None,
        "verified_on_vehicle": False,
    },
]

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
        shdrs.append(struct.unpack_from("<10I", elf_bytes, e_shoff + i * e_shentsize))
    shstr_off = shdrs[e_shstrndx][4]
    def get_str(base_off, idx):
        end = elf_bytes.index(b"\x00", base_off + idx)
        return elf_bytes[base_off + idx:end].decode("ascii", errors="replace")
    sections, symbols = {}, {}
    for sh in shdrs:
        name = get_str(shstr_off, sh[0])
        sh_type, sh_flags, sh_addr, sh_offset, sh_size, sh_link = sh[1], sh[2], sh[3], sh[4], sh[5], sh[6]
        sections[name] = (sh_type, sh_flags, sh_addr, sh_offset, sh_size)
        if sh_type == 2:
            str_off = shdrs[sh_link][4]
            for so in range(sh_offset, sh_offset + sh_size, 16):
                st_name, st_value, st_size, st_info, st_other, st_shndx = struct.unpack_from("<3I2BH", elf_bytes, so)
                sname = get_str(str_off, st_name)
                if sname:
                    symbols[sname] = (st_value, st_size, st_shndx)
    return sections, symbols

def build_model(zig_bin: pathlib.Path, spec: dict, tmp_dir: pathlib.Path) -> dict:
    cave_off = spec["cave_off"]
    cave_va  = FLASH_BASE + cave_off
    resume_thumb = (FLASH_BASE + spec["hook_rgb_off"] + 4) | 1

    ld_text = f"""ENTRY(hook_rgb_flush_trampoline)
MEMORY {{
    CAVE_CFG (rx) : ORIGIN = 0x{cave_va:08X}, LENGTH = 0x50
    CAVE_TXT (rx) : ORIGIN = 0x{cave_va + 0x50:08X}, LENGTH = 0x1FB0
}}
SECTIONS {{
    .f2z_config 0x{cave_va:08X} : {{ KEEP(*(.f2z_config)) }} > CAVE_CFG
    .text 0x{cave_va + 0x50:08X} : {{ *(.text.hook_rgb_flush_trampoline) *(.text*) *(.rodata*) }} > CAVE_TXT
    /DISCARD/ : {{ *(.ARM.exidx*) *(.ARM.extab*) *(.comment) *(.note*) *(.bss*) *(.data*) }}
}}
"""
    ld_path = tmp_dir / f"{spec['id']}.ld"
    elf_path = tmp_dir / f"{spec['id']}.elf"
    ld_path.write_text(ld_text, encoding="ascii")

    defines = [
        f"-DFLASH_BASE=0x{FLASH_BASE:08X}",
        f"-DCAVE_OFF=0x{cave_off:06X}",
        f"-DHOOK_RGB_OFF=0x{spec['hook_rgb_off']:06X}",
        f"-DRGB_VARIANT_9B_LR={spec['rgb_9b_lr']}",
        f"-DADDR_RGB_CTX=0x{spec['rgb_ctx']:08X}",
        f"-DADDR_RGB_LED=0x{spec['rgb_led']:08X}",
        f"-DADDR_STOCK_RGB_STATE=0x{spec['stock_rgb_state']:08X}",
        f"-DADDR_HEADLIGHT_DIM=0x{spec['headlight_dim']:08X}",
        f"-DADDR_REG_TABLE=0x{spec['addr_reg_table']:08X}",
        f"-DREG_BD_EXPECTED_OFF=0x{spec['reg_bd_off']:X}",
        f"-DREG_READ_ARG2={spec['reg_read_arg2']}",
        f"-DOFF_GET_TICK=0x{spec['off_get_tick']:06X}",
        f"-DOFF_GET_DATA=0x{spec['off_get_data']:06X}",
        f"-DOFF_REG_READ=0x{spec['off_reg_read']:06X}",
        f"-DVA_RGB_HOOK_RESUME_THUMB=0x{resume_thumb:08X}",
    ]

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
        *defines,
        f"-T{ld_path}",
        "-Wl,--gc-sections,-e,hook_rgb_flush_trampoline",
        "-o", str(elf_path),
        str(FW_DIR / "f2z110_lighting.c"),
    ]
    subprocess.run(cmd, check=True)

    elf_bytes = elf_path.read_bytes()
    sections, symbols = parse_elf32(elf_bytes)
    for name, (st, sf, addr, off, sz) in sections.items():
        if sz > 0 and (sf & 2):
            assert name in (".f2z_config", ".text"), f"{spec['id']}: unexpected alloc section {name}"

    cfg_sec = sections[".f2z_config"]
    txt_sec = sections[".text"]
    assert cfg_sec[2] == cave_va and cfg_sec[4] == 0x50
    assert txt_sec[2] == cave_va + 0x50

    cave = bytearray(0x50 + txt_sec[4])
    cave[0:0x50] = elf_bytes[cfg_sec[3]:cfg_sec[3] + 0x50]
    cave[0x50:0x50 + txt_sec[4]] = elf_bytes[txt_sec[3]:txt_sec[3] + txt_sec[4]]
    while len(cave) % 4 != 0:
        cave.append(0)

    va_rgb = symbols["hook_rgb_flush_trampoline"][0] & ~1
    assert symbols["f2z_cfg"][0] == cave_va

    # Load clean stock binary
    stock_dec = tea_decrypt((ASSETS / spec["stock"]).read_bytes())
    assert stock_dec[:12] == spec["magic"], f"{spec['id']} magic mismatch: {stock_dec[:12]!r}"
    stock_plen = struct.unpack_from("<I", stock_dec, 0x0C)[0]
    assert stock_plen == cave_off, f"{spec['id']} plen mismatch: {stock_plen:#x} != {cave_off:#x}"

    hdr = bytearray(stock_dec[:0x400])
    payload = bytearray(stock_dec[0x400:0x400 + stock_plen])

    # Verify original bytes before patching
    assert struct.unpack_from("<I", payload, spec["sbrk_lit_off"])[0] == 0x2002FC00
    assert payload[spec["hook_rgb_off"]:spec["hook_rgb_off"] + 4] == bytes.fromhex(spec["rgb_orig4"])
    if spec["rx_stock_off"] is not None:
        assert payload[spec["rx_stock_off"]:spec["rx_stock_off"] + 4] == bytes.fromhex("30b5cbb0")

    # Extract exact speed-display-25 byte patches directly from repo *_speed*.bin!
    speed_patches = []
    if spec["speed"]:
        spd_dec = tea_decrypt((ASSETS / spec["speed"]).read_bytes())
        spd_pay = spd_dec[0x400:0x400 + stock_plen]
        for i in range(stock_plen):
            if payload[i] != spd_pay[i]:
                speed_patches.append((0x400 + i, payload[i], spd_pay[i]))
        assert 1 <= len(speed_patches) <= 8, f"{spec['id']}: unexpected speed diff count {len(speed_patches)}"
        # Apply speed-display-25 patch by default (toggleable in Android builder!)
        for foff, old_b, new_b in speed_patches:
            payload[foff - 0x400] = new_b

    # 1. Shrink _sbrk heap top: 0x2002FC00 -> 0x2002FB00
    struct.pack_into("<I", payload, spec["sbrk_lit_off"], 0x2002FB00)

    # 2. Patch ONLY Hook 1 (RGB flush); ZERO BLE RX Hook!
    bw_rgb = encode_thumb_bw(FLASH_BASE + spec["hook_rgb_off"], va_rgb)
    payload[spec["hook_rgb_off"]:spec["hook_rgb_off"] + 4] = bw_rgb

    md = Cs(CS_ARCH_ARM, CS_MODE_THUMB)
    rgb_ins = list(md.disasm(bw_rgb, FLASH_BASE + spec["hook_rgb_off"]))
    assert len(rgb_ins) == 1 and rgb_ins[0].mnemonic == "b.w"
    assert int(rgb_ins[0].op_str.lstrip("#"), 16) == va_rgb

    # 3. Append cave & update header length + CRC-32
    payload.extend(cave)
    new_plen = len(payload)
    assert FLASH_BASE + new_plen <= 0x00080000, f"{spec['id']} exceeds 512KB flash!"
    new_crc = zlib.crc32(payload) & 0xFFFFFFFF
    struct.pack_into("<I", hdr, 0x0C, new_plen)
    struct.pack_into("<I", hdr, 0x10, new_crc)

    plain = bytes(hdr) + bytes(payload)
    if (len(plain) + 4) % 8 != 0:
        plain += b"\x00" * (8 - ((len(plain) + 4) % 8))
    assert (len(plain) + 4) % 8 == 0

    enc = tea_encrypt(plain)
    dec_check = tea_decrypt(enc)
    assert dec_check == plain
    assert (zlib.crc32(dec_check[0x400:0x400 + new_plen]) & 0xFFFFFFFF) == new_crc

    out_asset = ASSETS / spec["out"]
    out_asset.write_bytes(enc)
    sha256 = hashlib.sha256(enc).hexdigest().upper()
    print(f"[OK] {spec['id']:12s} -> {spec['out']:38s} | enc={len(enc):6d}B cave={len(cave):4d}B cfg=0x{0x400+cave_off:05x} spd={len(speed_patches)}B sha256={sha256}")
    return {
        "id": spec["id"],
        "out": spec["out"],
        "magic": spec["magic"],
        "enc_size": len(enc),
        "cfg_file_off": 0x400 + cave_off,
        "sbrk_file_off": 0x400 + spec["sbrk_lit_off"],
        "sha256": sha256,
        "speed_patches": speed_patches,
        "verified": spec["verified_on_vehicle"],
    }

def main():
    zig_bin = find_zig()
    filter_ids = set(sys.argv[1:])
    results = []
    with tempfile.TemporaryDirectory() as td:
        tmp_dir = pathlib.Path(td)
        for spec in MODEL_SPECS:
            if filter_ids and spec["id"] not in filter_ids:
                continue
            results.append(build_model(zig_bin, spec, tmp_dir))
    print("\n=== JAVA SPEC SUMMARY ===")
    for r in results:
        sp = ", ".join(f"new int[]{{0x{o:X}, 0x{a:02X}, 0x{b:02X}}}" for o, a, b in r["speed_patches"])
        print(f"  {r['id']:12s}: asset=\"{r['out']}\", size={r['enc_size']}, cfgOff=0x{r['cfg_file_off']:X}, sbrkOff=0x{r['sbrk_file_off']:X}, sha=\"{r['sha256']}\", spd=[{sp}]")

if __name__ == "__main__":
    main()
