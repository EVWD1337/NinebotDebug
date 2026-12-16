# F2z 110 DIS v865 (3.5.5, `RAW F2ZVCU`) Ambient RGB Lighting & Display-Cap-25 Firmware

> **Verification Status**: Built from clean stock `app/src/main/assets/F2Z_DIS_v865_stock.bin`, verified via static Thumb-2 disassembly (Capstone), 12 ARM Cortex-M4 CPU emulation tests (Unicorn), end-to-end Java-patched -> Cortex-M4 emulation, and Java self-tests. **Pending real-vehicle hardware flash verification.**

## Overview

- **Clean Base**: `F2Z_DIS_v865_stock.bin` (`RAW F2ZVCU`, DIS `3.5.5` / `0x0355`, build `3.85.7802`, Flash load base `0x00010400`).
- **Scope**:
  - Three independent RGB zones (**P-gear**, **Riding**, **Nitro**) × 6 modes (Solid/Stock, Strobe 1–10 Hz, Single Breath 0.5–8s, Dual Alternating 1–10 Hz, 32-segment Rainbow, Dual Breath 0.5–8s), full 24-bit RGB, P-gear `#000000` black-off.
  - 5 Nitro trigger sources (`Off`, `Stock Recolor`, `Stock + Custom`, `Custom Only`, `Stock Original Priority`) × 3 mutually exclusive custom triggers (Fixed kW via `0xBD`/`0x26`, 24MZ Peak %, Throttle % via `0x44`), min trigger speed, confirm/exit delays, headlight 50% night auto-dimming (`[0x20000ACC]`), and stock safety/fault/charge color protection.
  - Optional **25 km/h speedometer display-cap unlock** (`0x271A4`: `67 DC` `bgt #0x37676` -> `00 BF` `nop`, byte-identical to `F2Z_DIS_v865_25.bin`; does not modify motor/ESC speed limits or TFT).
  - Optional **Safe Mode (Zero BLE RX Hook, enabled by default in Android Studio UI)**: restores the exact 4 stock bytes (`30 B5 CB B0`) at `0x02B6A0` so the BLE/UART/OTA RX path is 100% untouched; disabling Safe Mode enables live BLE control (`F1`/`F4`/`F5`/`F8`).
- **RAM Safety**: Shrinks `_sbrk` heap top literal at payload `0x0426EC` from `0x2002FC00` to `0x2002FB00`, isolating the 256-byte runtime state (`<= 0x8C` bytes used) at `0x2002FB00..0x2002FBFF` cleanly below the MSP main stack (`0x2002FC00..0x20030000`).

## Verified Symbol Map (`F2Z_DIS_v865_stock.bin`, base `0x00010400`)

| Item | Payload Offset / Address | Notes |
| --- | --- | --- |
| RGB Flush Hook | `0x019FD8` (VA `0x0002A3D8`) | Displaced `LDR r3,=0x2000F5A0; PUSH {r4}`, resumes `0x019FDC` |
| BLE RX Hook (optional) | `0x02B6A0` (VA `0x0003BAA0`) | Displaced `PUSH {r4,r5,lr}; SUB sp,#0x12C`, resumes `0x02B6A4` (`30 B5 CB B0` in Safe Mode) |
| Speed Display 25 Cap | `0x271A4` (VA `0x000375A4`) | `67 DC` (`bgt #0x37676`) <-> `00 BF` (`nop`) |
| `_sbrk` Heap Top | `0x0426EC` | `0x2002FC00` -> `0x2002FB00` |
| Config Block (`F2ZL`, 80B) | `0x0648A0` (VA `0x00074CA0`) | Decrypted file offset `0x64CA0` (`const volatile`) |
| Code Cave | `0x0648F0` (VA `0x00074CF0`) | 3,696 bytes Thumb-2 C99 code |
| WS2811 RGB Output | `0x2000F5AD..AF` | R, G, B |
| Stock RGB State / Night Dim | `0x200106A0` / `0x20000ACC` | Color ID, stock mode, headlight dim (`100` / `50`) |

## Build & Verification

```bash
# 1. Compile C firmware & rebuild app/src/main/assets/F2Z_DIS_v865_lighting_v1.bin (requires Zig 0.13+ & capstone)
python firmware_f2z110/build_f2z110_fw.py

# 2. Run 12 ARM Cortex-M4 CPU emulation tests (requires unicorn)
python firmware_f2z110/verify_f2z110_unicorn.py

# 3. Compile & run Java builder/protocol self-test + end-to-end Cortex-M4 emulation
javac -encoding UTF-8 -d firmware_f2z110/selftest_classes \
  app/src/main/java/com/reawork/tftpatcher/{NinebotTea,LightingProtocol,PowerPeakProtocol,F2zLightingConfig,F2zLightingFirmwareBuilder,F2zLightingBleProtocol}.java \
  app/src/test/java/com/reawork/tftpatcher/F2zLightingSelfTest.java
java -cp firmware_f2z110/selftest_classes com.reawork.tftpatcher.F2zLightingSelfTest \
  app/src/main/assets firmware_f2z110/java_patched_test.bin
python firmware_f2z110/verify_java_patched_e2e.py firmware_f2z110/java_patched_test.bin
```
