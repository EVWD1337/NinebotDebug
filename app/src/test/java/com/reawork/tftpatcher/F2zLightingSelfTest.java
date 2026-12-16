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

        // 1. Read default config embedded in compiled zero-BLE-hook firmware
        F2zLightingConfig embedded = F2zLightingFirmwareBuilder.readConfigFromEncrypted(baseEnc);
        require(embedded.park.mode == F2zLightingConfig.MODE_BREATH, "default park breath");
        require(embedded.ride.mode == F2zLightingConfig.MODE_DUAL_BREATH, "default ride dual breath");
        require(embedded.nitro.mode == F2zLightingConfig.MODE_STROBE, "default nitro strobe");
        require(embedded.nitroSource == F2zLightingConfig.SOURCE_STOCK_ORIG_PRIORITY, "default source 4");
        require(embedded.followHeadlightDim, "default headlight dim ON");
        require(embedded.unlockSpeedDisplay25, "default base includes 25km/h speed display unlock");

        // 2. Patch custom config simulating studio options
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

        // 3. Round-trip decrypt, verify RAW F2ZVCU, _sbrk limit, zero BLE RX hook, CRC-32, and all config words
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
                "BLE RX prologue 100% untouched stock (30 B5 CB B0)");

        F2zLightingConfig back = F2zLightingFirmwareBuilder.readConfigFromEncrypted(patchedEnc);
        require(back.unlockSpeedDisplay25, "unlockSpeedDisplay25 round-trip true");

        // 3b. Verify toggling unlockSpeedDisplay25 = false restores stock bgt (67 DC) while keeping RX stock
        F2zLightingConfig stockCapCfg = custom.copy();
        stockCapCfg.unlockSpeedDisplay25 = false;
        byte[] stockCapEnc = F2zLightingFirmwareBuilder.build(baseEnc, stockCapCfg);
        byte[] stockCapPlain = new NinebotTea().decrypt(stockCapEnc);
        require(stockCapPlain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET] == 0x67
                && stockCapPlain[F2zLightingFirmwareBuilder.SPEED_CAP_FILE_OFFSET + 1] == (byte) 0xDC,
                "speed display 25 cap stock restored (67 DC)");
        require(stockCapPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET] == 0x30
                && stockCapPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 1] == (byte) 0xB5
                && stockCapPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 2] == (byte) 0xCB
                && stockCapPlain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 3] == (byte) 0xB0,
                "BLE RX remains untouched stock");
        require(!F2zLightingFirmwareBuilder.readConfigFromEncrypted(stockCapEnc).unlockSpeedDisplay25,
                "unlockSpeedDisplay25 round-trip false");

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
