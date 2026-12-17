# Multi-Model Zero-BLE-Hook Ambient RGB Lighting & Display-Cap-25 Firmware (`RAW` Cortex-M4 Fleet)

> **IMPORTANT SAFETY WARNING**  
> - **Real-Vehicle Verified**: **`F2Z 110/90`** (`F2Z_DIS_v865_lighting_v1.bin`) — OTA flashing & custom RGB verified on physical F2z 110 hardware.  
> - **UNTESTED ON REAL HARDWARE — USE WITH CAUTION (`未经实车测试，请慎用`)**: All **8 newly ported Cortex-M4 firmware bases** (`F2z 110 Max`, `Cz90`, `MZ MIX 25 / MZMAX2025`, `Mmax2 110P`, `MMax110MK2`, `MZ3 30`, `FZ330`, `Fz3 110`) have passed static disassembly (Capstone), 117 ARM Cortex-M4 CPU emulation tests (Unicorn, 13 tests per model including BLE OTA warm-reset reload, exact `GET_DATA(0x2A)` Watts triggering, and real-hardware `color_id=0xFF` safety fallback), and Java self-tests, **but have NOT been flashed on physical vehicles yet**. Always confirm the vehicle has physical RGB LED strips and keep stock rollback ready.  
> - **Excluded**: `MZMIX2024` (keeps its own v14 lighting suite untouched), `NZMIX` & `F90M` (legacy STM32 platform).

## Supported Models & Architecture Matrix

All 9 bases share the same zero-BLE-hook C99 source (`f2z110_lighting.c`), shrink `_sbrk` heap top (`0x2002FC00 -> 0x2002FB00`) to isolate runtime RAM (`0x2002FB00..0x2002FBFF`) cleanly below the MSP stack (`0x2002FC00..0x20030000`), leave BLE/UART/Auth/OTA RX 100% untouched stock, and never touch TFT or motor/ESC speed limits.

| Profile(s) | Container | Output Lighting Asset | RGB Driver | Speed-25 Patch | Hardware Status |
| --- | --- | --- | --- | --- | --- |
| **F2Z 110/90** | `RAW F2ZVCU` | `F2Z_DIS_v865_lighting_v1.bin` | 12B single (`+9..11`) | 2 B (`0x271A4`) | **Real-vehicle verified** |
| **F2z 110 Max** | `RAW D3X2FCT` | `F2Z_110MAX_DIS_2401_lighting_v1.bin` | 12B single (`+9..11`) | 1 B (`0x2CB99`) | **Untested (慎用)** |
| **Cz90** | `RAW CzMIXVCU` | `CZ90_DIS_v1323_lighting_v1.bin` | 12B single (`+9..11`) | 5 B (`0x2B7D8..`) | **Untested (慎用)** |
| **MZ MIX 25 / MZMAX2025** | `RAW MZPROVC1` | `MZMIX25_DIS_lighting_v1.bin` | 9B dual L+R (`+0..5`) | 5 B (`0x27619..`) | **Untested (慎用)** |
| **Mmax2 110P** | `RAW D2X2FCT` | `MMAX2_110P_DIS_lighting_v1.bin` | 9B dual L+R (`+0..5`) | 5 B (`0x2EB81..`) | **Untested (慎用)** |
| **MMax110MK2** | `RAW D2X2FCT` | `MMAX110_MK2_DIS_lighting_v1.bin` | 9B dual L+R (`+0..5`) | None (stock) | **Untested (慎用)** |
| **MZ3 30** | `RAW 95PROVC1` | `MZ3_30_DIS_lighting_v1.bin` | 9B dual L+R (`+0..5`) | 5 B (`0x26F81..`) | **Untested (慎用)** |
| **FZ330** | `RAW 24X03` | `FZ330_DIS_61358_lighting_v1.bin` | 9B dual L+R (`+0..5`) | 4 B (`0x22656..`) | **Untested (慎用)** |
| **Fz3 110** | `RAW 24X03` | `FZ3_110_DIS_v14_1_11_lighting_v1.bin` | 9B dual L+R (`+0..5`) | 4 B (`0x23556..`) | **Untested (慎用)** |

## Build & Verification

```bash
# 1. Compile all 9 Cortex-M4 lighting firmware bases (requires Zig 0.13+ & capstone)
python firmware_f2z110/build_f2z110_fw.py

# 2. Run 117 ARM Cortex-M4 CPU emulation tests across all 9 models (requires unicorn)
python firmware_f2z110/verify_f2z110_unicorn.py

# 3. Run multi-model Java builder self-test + end-to-end Cortex-M4 emulation
javac -encoding UTF-8 -d firmware_f2z110/selftest_classes \
  app/src/main/java/com/reawork/tftpatcher/{NinebotTea,F2zLightingConfig,F2zLightingFirmwareBuilder}.java \
  app/src/test/java/com/reawork/tftpatcher/F2zLightingSelfTest.java
java -cp firmware_f2z110/selftest_classes com.reawork.tftpatcher.F2zLightingSelfTest \
  app/src/main/assets firmware_f2z110/java_patched_test.bin
python firmware_f2z110/verify_java_patched_e2e.py firmware_f2z110/java_patched_test.bin
```
