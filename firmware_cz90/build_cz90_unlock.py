#!/usr/bin/env python3
"""Cz90 (0MDA) DIS 自定义解速固件构建器。

在原厂 DIS v1.3.23 基础上，动态生成「解速 + 自定义电流 + 自定义功率上限」固件：

  - 关闭 25 km/h 显示/速度限制分支（5 处代码补丁）
  - 电流上限写入 NV 记录 12（0MDA）
  - 功率上限：任意瓦数（movw 指令补丁），或 0 = 关闭功率上限（不限）

原理详见 firmware_cz90/README.md。与浏览器版 cz90_simulator.html 的
`Cz90CustomUnlock.build()` 逐字节等价，可用于交叉校验。

用法：
  python3 build_cz90_unlock.py cz90_dis_v1323_official.bin out.bin \
      --current 60 --speed 60 --power 1200

  --power 0 表示关闭功率上限（不限）。

不依赖第三方库，仅用标准库。
"""
import struct
import sys
import zlib

DEFAULT_KEY = bytes([0xFE, 0x80, 0x1C, 0xB2, 0xD1, 0xEF, 0x41, 0xA6,
                     0xA4, 0x17, 0x31, 0xF5, 0xA0, 0x68, 0x24, 0xF0])
DELTA = 0x9E3779B9
ROUNDS = 32
M = 0xFFFFFFFF


def rd(b, o):
    return struct.unpack_from('<I', b, o)[0]


def wr(b, o, v):
    struct.pack_into('<I', b, o, v & M)


def key_init():
    return [rd(DEFAULT_KEY, i * 4) for i in range(4)]


def key_update(k):
    out = []
    for idx in range(4):
        v = k[idx]
        u = 0
        for bi in range(4):
            u |= (((v >> (bi * 8)) & 0xFF) + idx * 4 + bi & 0xFF) << (bi * 8)
        out.append(u & M)
    return out


def img_checksum(data, length):
    s = 0
    for o in range(0, length, 4):
        s = (s + rd(data, o)) & M
    folded = ((s >> 16) & 0xFFFF) | ((s & 0xFFFF) << 16)
    return (~folded) & M


def decrypt(inp):
    plain = bytearray(len(inp))
    k = key_init()
    prev = bytearray(8)
    proc = 0
    for off in range(0, len(inp), 8):
        if proc == 1024:
            k = key_update(k)
            proc = 0
        y = rd(inp, off)
        z = rd(inp, off + 4)
        s = (DELTA * ROUNDS) & M
        for _ in range(ROUNDS):
            z = (z - (((y << 4) + k[2]) ^ (y + s) ^ ((y >> 5) + k[3]))) & M
            y = (y - (((z << 4) + k[0]) ^ (z + s) ^ ((z >> 5) + k[1]))) & M
            s = (s - DELTA) & M
        wr(plain, off, y ^ rd(prev, 0))
        wr(plain, off + 4, z ^ rd(prev, 4))
        prev[:] = inp[off:off + 8]
        proc += 8
    return bytes(plain)


def encrypt(plain):
    out = bytearray(len(plain))
    k = key_init()
    prev = bytearray(8)
    proc = 0
    for off in range(0, len(plain), 8):
        if proc == 1024:
            k = key_update(k)
            proc = 0
        y = rd(plain, off) ^ rd(prev, 0)
        z = rd(plain, off + 4) ^ rd(prev, 4)
        s = 0
        for _ in range(ROUNDS):
            s = (s + DELTA) & M
            y = (y + (((z << 4) + k[0]) ^ (z + s) ^ ((z >> 5) + k[1]))) & M
            z = (z + (((y << 4) + k[2]) ^ (y + s) ^ ((y >> 5) + k[3]))) & M
        wr(out, off, y)
        wr(out, off + 4, z)
        prev[:] = out[off:off + 8]
        proc += 8
    return bytes(out)


# ---- NV 记录 codec ----
NV_TABLE = 0x66804
NV_KEY_OFF = 0x66800
REC = 0xAC
N_REC = 85
NV_ADD = 0xA55AAEA4
NV_POLY = 0xA2729272
CHECK_CONST_OFF = 0x25C64


def crc_table():
    t = []
    for i in range(256):
        c = i
        for _ in range(8):
            c = (c >> 1) ^ (NV_POLY if c & 1 else 0)
        t.append(c & M)
    return t


TBL = crc_table()


def crc_update(c, buf):
    for b in buf:
        c = TBL[(c ^ b) & 0xFF] ^ (c >> 8)
    return c & M


def decode_rec(buf, base, i, key):
    o = base + i * REC
    return bytearray().join(
        struct.pack('<I', ((rd(buf, o + 4 * k) ^ key) + NV_ADD) & M)
        for k in range(REC // 4)
    )


def encode_rec(buf, base, i, key, plain):
    o = base + i * REC
    for k in range(REC // 4):
        v = rd(plain, 4 * k)
        wr(buf, o + 4 * k, ((v - NV_ADD) & M) ^ key)


# ---- 代码补丁 ----
# 关闭速度/显示上限分支（5 处单字节，file offset，运行时 = +0x10000）
SPEED_PATCHES = [
    (0x2BBD8, 0x00),
    (0x2BBD9, 0xBF),
    (0x2BBF7, 0xE0),
    (0x2BC4F, 0xE0),
    (0x2BCA4, 0x00),
]

# 功率钳位代码块（file 0x13D44，12 字节）；关闭上限只改 0x13D49 ble->b
POWER_BLOCK_OFF = 0x13D44
POWER_CLOSE_OFF = 0x13D49


def power_patch_bytes(w):
    """任意功率 W 的 Thumb-2 补丁（12 字节）：
    movw r3,#W; cmp r2,r3; ble skip; str r3,[sp,#4]; nop
    """
    hi1 = (0xF240 | (((w >> 11) & 1) << 10) | ((w >> 12) & 0xF)) & 0xFFFF
    lo1 = ((((w >> 8) & 0x7) << 12) | (3 << 8) | (w & 0xFF)) & 0xFFFF
    return bytes([
        hi1 & 0xFF, (hi1 >> 8) & 0xFF,
        lo1 & 0xFF, (lo1 >> 8) & 0xFF,
        0x42, 0x9A,   # cmp r2, r3
        0xDD, 0x00,   # ble skip
        0x93, 0x01,   # str r3, [sp, #4]
        0xBF, 0x00,   # nop
    ])


def build(src_path, out_path, current_a, speed_kmh, power_w):
    current_a = max(0, min(255, int(current_a)))
    speed_kmh = max(0, min(255, int(speed_kmh)))
    power_w = int(power_w) if power_w is not None else 0
    close_power = power_w <= 0
    if not close_power:
        power_w = max(1, min(65535, power_w))

    raw = open(src_path, 'rb').read()
    plain = bytearray(decrypt(raw)[:-4])

    for off, val in SPEED_PATCHES:
        plain[off] = val

    if close_power:
        plain[POWER_CLOSE_OFF] = 0xE0  # ble -> b，关闭钳位
        print(f'  [power] off @0x{POWER_CLOSE_OFF:x} (0xdd -> 0xe0)')
    else:
        patch = power_patch_bytes(power_w)
        plain[POWER_BLOCK_OFF:POWER_BLOCK_OFF + len(patch)] = patch
        print(f'  [power] {power_w}W movw block @0x{POWER_BLOCK_OFF:x} = {patch.hex()}')

    key = rd(plain, NV_KEY_OFF)
    rec_index = 12
    rec = decode_rec(plain, NV_TABLE, rec_index, key)
    assert rec[:4] == b'0MDA', rec[:4]
    ah = current_a * 10
    nv_fields = [
        (0x08, current_a, 'B'),
        (0x0D, speed_kmh, 'B'),
        (0x0E, 1, 'B'),
        (0x0F, current_a, 'B'),
        (0x10, 1, 'B'),
        (0x43, current_a, 'B'),
        (0x45, current_a, 'B'),
        (0x58, ah, 'H'),
    ]
    for off, val, fmt in nv_fields:
        if fmt == 'B':
            rec[off] = val
        elif fmt == 'H':
            struct.pack_into('<H', rec, off, val)
    encode_rec(plain, NV_TABLE, rec_index, key, rec)

    c = 0xFFFFFFFF
    for i in range(N_REC):
        c = crc_update(c, decode_rec(plain, NV_TABLE, i, key))
    wr(plain, CHECK_CONST_OFF, key ^ c)
    print(f'  [nv] current={current_a}A speed={speed_kmh}km/h key={key:#x} crc={c:#x} check_const={key ^ c:#x}')

    struct.pack_into('<I', plain, 0x0C, len(plain) - 0x400)
    struct.pack_into('<I', plain, 0x10, zlib.crc32(plain[0x400:]) & 0xFFFFFFFF)

    body = bytes(plain)
    chk = img_checksum(body, len(body))
    full = body + struct.pack('<I', chk)
    enc = encrypt(full)
    open(out_path, 'wb').write(enc)
    print(f'  -> {out_path} ({len(enc)} bytes) checksum={chk:#010x}')


if __name__ == '__main__':
    import argparse

    ap = argparse.ArgumentParser(description='Cz90 自定义解速固件构建器')
    ap.add_argument('src', help='原厂 DIS 固件 cz90_dis_v1323_official.bin')
    ap.add_argument('out', help='输出固件路径')
    ap.add_argument('--current', type=int, default=60, help='电流上限 A（默认 60）')
    ap.add_argument('--speed', type=int, default=60, help='显示速度上限 km/h（默认 60）')
    ap.add_argument('--power', type=int, default=0, help='功率上限 W，0=关闭上限（默认 0）')
    args = ap.parse_args()

    build(args.src, args.out, args.current, args.speed, args.power)
