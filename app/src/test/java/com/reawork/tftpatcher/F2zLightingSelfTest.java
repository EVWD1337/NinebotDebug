package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

public final class F2zLightingSelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        Path assets = args.length > 0 ? Path.of(args[0]) : Path.of("app/src/main/assets");
        byte[] baseEnc = Files.readAllBytes(assets.resolve(F2zLightingFirmwareBuilder.BASE_ASSET));
        require(baseEnc.length == F2zLightingFirmwareBuilder.BASE_ENCRYPTED_SIZE, "base encrypted size");

        // 1. Read default config embedded in compiled firmware
        F2zLightingConfig embedded = F2zLightingFirmwareBuilder.readConfigFromEncrypted(baseEnc);
        require(embedded.park.mode == F2zLightingConfig.MODE_BREATH, "default park breath");
        require(embedded.ride.mode == F2zLightingConfig.MODE_DUAL_BREATH, "default ride dual breath");
        require(embedded.nitro.mode == F2zLightingConfig.MODE_STROBE, "default nitro strobe");
        require(embedded.nitroSource == F2zLightingConfig.SOURCE_STOCK_ORIG_PRIORITY, "default source 4");
        require(embedded.followHeadlightDim, "default headlight dim ON");
        require(embedded.unlockSpeedDisplay25, "default base includes 25km/h speed display unlock");

        // 2. Patch custom config simulating website options
        F2zLightingConfig custom = F2zLightingConfig.defaults();
        custom.park = new F2zLightingConfig.Zone(F2zLightingConfig.MODE_SOLID, 4, 2, 0xFF000000, 0xFF2BFF00);
        custom.ride = new F2zLightingConfig.Zone(F2zLightingConfig.MODE_RAINBOW, 7, 4, 0xFF00FFEE, 0xFF0011FF);
        custom.nitro = new F2zLightingConfig.Zone(F2zLightingConfig.MODE_DUAL_ALT, 10, 5, 0xFFC400FA, 0xFFFF9500);
        custom.nitroSource = F2zLightingConfig.SOURCE_CUSTOM_ONLY;
        custom.customTriggerType = F2zLightingConfig.TRIGGER_FIXED_KW;
        custom.powerKwWatts = 1800;
        custom.peakPercent = 65;
        custom.throttlePercent = 72;
        custom.minSpeedMkmh = 5500;
        custom.confirmDelayMs = 200;
        custom.exitDelayMs = 500;
        custom.followHeadlightDim = false;

        byte[] patchedEnc = F2zLightingFirmwareBuilder.build(baseEnc, custom);
        require(patchedEnc.length == baseEnc.length, "patched encrypted length preserved");
        if (args.length > 1) {
            Files.write(Path.of(args[1]), patchedEnc);
        }

        // 3. Round-trip decrypt, verify RAW F2ZVCU, _sbrk limit, CRC-32, and all config words
        byte[] plain = new NinebotTea().decrypt(patchedEnc);
        int plen = readIntLE(plain, 0x0C);
        int hcrc = readIntLE(plain, 0x10);
        CRC32 crc = new CRC32();
        crc.update(plain, 0x400, plen);
        require((int) crc.getValue() == hcrc, "patched CRC-32 matches header");
        require(readIntLE(plain, 0x400 + 0x0426EC) == 0x2002FB00, "_sbrk shrunk to 0x2002FB00");
        require(plain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET] == 0x00
                && plain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET + 1] == (byte) 0xBF,
                "speed display 25 cap unlocked (NOP 00 BF)");
        require(plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET] == 0x30
                && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 1] == (byte) 0xB5
                && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 2] == (byte) 0xCB
                && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 3] == (byte) 0xB0,
                "safe mode default restores exact stock RX prologue (30 B5 CB B0)");

        F2zLightingConfig back = F2zLightingFirmwareBuilder.readConfigFromEncrypted(patchedEnc);
        require(back.unlockSpeedDisplay25, "unlockSpeedDisplay25 round-trip true");
        require(back.safeModeNoBleHook, "safeModeNoBleHook round-trip true");

        // 3b. Verify toggling unlockSpeedDisplay25 = false & safeModeNoBleHook = false
        F2zLightingConfig altCfg = custom.copy();
        altCfg.unlockSpeedDisplay25 = false;
        altCfg.safeModeNoBleHook = false;
        byte[] altEnc = F2zLightingFirmwareBuilder.build(baseEnc, altCfg);
        byte[] altPlain = new NinebotTea().decrypt(altEnc);
        require(altPlain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET] == 0x67
                && altPlain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET + 1] == (byte) 0xDC,
                "speed display 25 cap stock restored (67 DC)");
        require(altPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET] == 0x39
                && altPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 1] == (byte) 0xF0
                && altPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 2] == 0x36
                && altPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 3] == (byte) 0xB9,
                "full BLE mode enables Hook 2 RX branch (39 F0 36 B9)");
        F2zLightingConfig altBack = F2zLightingFirmwareBuilder.readConfigFromEncrypted(altEnc);
        require(!altBack.unlockSpeedDisplay25, "unlockSpeedDisplay25 round-trip false");
        require(!altBack.safeModeNoBleHook, "safeModeNoBleHook round-trip false");
        require(back.park.packWord0() == custom.park.packWord0(), "park word0 round-trip");
        require(back.park.packWord1() == custom.park.packWord1(), "park word1 round-trip");
        require(back.ride.packWord0() == custom.ride.packWord0(), "ride word0 round-trip");
        require(back.ride.packWord1() == custom.ride.packWord1(), "ride word1 round-trip");
        require(back.nitro.packWord0() == custom.nitro.packWord0(), "nitro word0 round-trip");
        require(back.nitro.packWord1() == custom.nitro.packWord1(), "nitro word1 round-trip");
        require(back.nitroSource == F2zLightingConfig.SOURCE_CUSTOM_ONLY, "nitroSource round-trip");
        require(back.customTriggerType == F2zLightingConfig.TRIGGER_FIXED_KW, "triggerType round-trip");
        require(back.powerKwWatts == 1800, "powerKwWatts round-trip");
        require(back.peakPercent == 65, "peakPercent round-trip");
        require(back.throttlePercent == 72, "throttlePercent round-trip");
        require(back.minSpeedMkmh == 5500, "minSpeed round-trip");
        require(back.confirmDelayMs == 200, "confirmDelay round-trip");
        require(back.exitDelayMs == 500, "exitDelay round-trip");
        require(!back.followHeadlightDim, "headlightDim round-trip");

        // 4. Verify BLE protocol framing (F1, F5, F8)
        byte[] f1Req = F2zLightingBleProtocol.f1SetRequest(custom.park, custom.ride);
        require(f1Req.length == 23 && (f1Req[5] & 255) == 0x70 && (f1Req[6] & 255) == 0xF1, "F1 set req");
        byte[] f1Rep = f1Req.clone();
        f1Rep[3] = 0x01; f1Rep[4] = 0x3E; f1Rep[5] = 0x71;
        F2zLightingBleProtocol.F1Snapshot f1 = F2zLightingBleProtocol.parseF1Reply(f1Rep, 2, 4);
        require(f1.park.mode == F2zLightingConfig.MODE_SOLID && f1.ride.mode == F2zLightingConfig.MODE_RAINBOW, "F1 parse");

        byte[] f5Clr = F2zLightingBleProtocol.f5ClearPeakRequest();
        require(f5Clr.length == 15 && (f5Clr[2] & 255) == 8, "F5 clearPeak 8 zero bytes");

        byte[] f8Req = F2zLightingBleProtocol.f8SetRequest(custom);
        require(f8Req.length == 18 && (f8Req[2] & 255) == 11 && (f8Req[17] & 255) == 0xA5, "F8 set req");

        System.out.println("F2zLightingSelfTest PASS (" + assertions + " assertions)");
    }

    private static int readIntLE(byte[] b, int o) {
        return ByteBuffer.wrap(b, o, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static void require(boolean ok, String label) {
        assertions++;
        if (!ok) throw new AssertionError(label);
    }
}
