#!/usr/bin/env python3
"""Cz90 (0MDA) DIS 灯效实验室固件构建器。

在「灯效底包」（cz90_dis_v1323_lighting_base.bin，440032 字节）的静态配置块
（F2ZL 块，CFG_OFF=0x6AF04，20 个字）写入灯效参数后重新打包。

底包已经包含 25 km/h 表显解锁字节；本脚本只写灯效配置，不再改动速度/功率。
原理详见 firmware_cz90/README.md。

用法（默认配置）：
  python3 build_cz90_lighting.py cz90_dis_v1323_lighting_base.bin out.bin

用法（自定义 JSON 配置）：
  python3 build_cz90_lighting.py cz90_dis_v1323_lighting_base.bin out.bin \
      --config scheme.json

不依赖第三方库，仅用标准库。
"""
import argparse
import json
import struct
import sys
import zlib

DEFAULT_KEY = bytes([0xFE, 0x80, 0x1C, 0xB2, 0xD1, 0xEF, 0x41, 0xA6,
                     0xA4, 0x17, 0x31, 0xF5, 0xA0, 0x68, 0x24, 0xF0])
DELTA = 0x9E3779B9
ROUNDS = 32
M = 0xFFFFFFFF

CFG_OFF = 0x6AF04
CFG_MAGIC = 0x4C5A3246
CFG_VERSION = 1
HEADER = 0x400
BASE_SIZE = 440032
BASE_SHA256 = '55a668f5bb812858d78d0c8b58255dcf0341425575482ba02b4861c830079cbb'

# 25 km/h 表显上限补丁（底包应已处于「解锁」字节；此处用于一致性校验）
SPEED_UNLOCKED = {
    0x2BBD8: 0x00,
    0x2BBD9: 0xBF,
    0x2BBF7: 0xE0,
    0x2BC4F: 0xE0,
    0x2BCA4: 0x00,
}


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


def clamp_int(v, lo, hi):
    try:
        n = int(round(float(v)))
    except (TypeError, ValueError):
        n = lo
    return max(lo, min(hi, n))


def hex_to_rgb(value):
    m = str(value or '').strip().lstrip('#')
    try:
        return int(m[:6], 16) & 0xFFFFFF if len(m) >= 6 else 0xFFFFFF
    except ValueError:
        return 0xFFFFFF


def pack_word0(z):
    f = clamp_int(z.get('freq', 4), 1, 10) - 1
    m = clamp_int(z.get('mode', 0), 0, 5)
    return ((f << 27) | (m << 24) | hex_to_rgb(z.get('c1'))) & M


def pack_word1(z):
    s = clamp_int(z.get('shift', 3), 1, 5)
    return ((s << 24) | hex_to_rgb(z.get('c2'))) & M


def config_words(cfg):
    words = [
        CFG_MAGIC,
        CFG_VERSION,
        pack_word0(cfg['park']),
        pack_word1(cfg['park']),
        pack_word0(cfg['ride']),
        pack_word1(cfg['ride']),
        pack_word0(cfg['nitro']),
        pack_word1(cfg['nitro']),
        clamp_int(cfg.get('nitroSource', 4), 0, 4),
        clamp_int(cfg.get('trigger', 0), 0, 2),
        clamp_int(round(float(cfg.get('powerKw', 2.0)) * 1000), 100, 30000),
        clamp_int(cfg.get('peak', 50), 0, 100),
        clamp_int(cfg.get('throttle', 60), 1, 100),
        clamp_int(round(float(cfg.get('minSpeed', 0)) * 1000), 0, 99900),
        clamp_int(cfg.get('confirmDelay', 100), 0, 5000),
        clamp_int(cfg.get('exitDelay', 250), 0, 5000),
        1 if cfg.get('dim', True) else 0,
        clamp_int(cfg.get('bootDelay', 5000), 0, 15000),
        0,
        0,
    ]
    return words


def default_config():
    return {
        'park': {'use': True, 'mode': 2, 'freq': 4, 'shift': 3, 'c1': '#ff69b4', 'c2': '#00d7ff'},
        'ride': {'use': True, 'mode': 5, 'freq': 4, 'shift': 3, 'c1': '#87cefa', 'c2': '#ff4fd8'},
        'nitro': {'use': True, 'mode': 1, 'freq': 4, 'shift': 3, 'c1': '#ff69b4', 'c2': '#00d7ff'},
        'nitroSource': 4,
        'trigger': 0,
        'powerKw': 2.0,
        'peak': 50,
        'throttle': 60,
        'minSpeed': 0,
        'confirmDelay': 100,
        'exitDelay': 250,
        'dim': True,
        'unlock25': True,
        'bootDelay': 5000,
    }


def pack(body, words):
    buf = bytearray(body)
    struct.pack_into('<I', buf, 0x0C, len(buf) - HEADER)
    struct.pack_into('<I', buf, 0x10, zlib.crc32(buf[HEADER:]) & 0xFFFFFFFF)
    data = bytes(buf)
    raw = encrypt(data + struct.pack('<I', img_checksum(data, len(data))))
    plain = decrypt(raw)
    assert plain[:-4] == data, '往返自检失败'
    assert struct.unpack_from('<I', data, 0x10)[0] == zlib.crc32(data[HEADER:]) & 0xFFFFFFFF
    for i, word in enumerate(words):
        assert struct.unpack_from('<I', plain, CFG_OFF + 4 * i)[0] == (word & 0xFFFFFFFF), f'配置字 {i} 自检失败'
    return raw


def build(base_path, out_path, cfg):
    import hashlib
    raw = open(base_path, 'rb').read()
    assert len(raw) == BASE_SIZE, f'底包大小异常 {len(raw)} != {BASE_SIZE}'
    assert hashlib.sha256(raw).hexdigest() == BASE_SHA256, '底包 SHA-256 不匹配'

    body = bytearray(decrypt(raw)[:-4])
    for off, unlocked in SPEED_UNLOCKED.items():
        if body[off] != unlocked:
            raise SystemExit(f'表显补丁偏移 0x{off:X} 期望 0x{unlocked:02X}，实际 0x{body[off]:02X}')
    words = config_words(cfg)
    for i, word in enumerate(words):
        struct.pack_into('<I', body, CFG_OFF + 4 * i, word & 0xFFFFFFFF)

    out = pack(body, words)
    open(out_path, 'wb').write(out)
    print(f'  -> {out_path} ({len(out)} bytes)')


def main():
    ap = argparse.ArgumentParser(description='Cz90 灯效实验室固件构建器')
    ap.add_argument('base', help='灯效底包 cz90_dis_v1323_lighting_base.bin')
    ap.add_argument('out', help='输出固件路径')
    ap.add_argument('--config', help='灯效配置 JSON（缺省用默认方案）')
    args = ap.parse_args()

    cfg = default_config()
    if args.config:
        with open(args.config, 'r', encoding='utf-8') as fp:
            loaded = json.load(fp)
        cfg = loaded.get('config', loaded) if isinstance(loaded, dict) else cfg
    build(args.base, args.out, cfg)


if __name__ == '__main__':
    main()
