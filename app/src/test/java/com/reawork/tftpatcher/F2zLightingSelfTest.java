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

        // Ensure MZMIX2024 is explicitly excluded and MZMAX2025 shares MZMIX25 base
        require(F2zLightingFirmwareBuilder.specForProfile("MZMIX2024") == null, "MZMIX2024 excluded");
        require(F2zLightingFirmwareBuilder.specForProfile("NZMIX") == null, "NZMIX excluded");
        require(F2zLightingFirmwareBuilder.specForProfile("MZMAX2025") != null, "MZMAX2025 mapped");
        require(F2zLightingFirmwareBuilder.specForProfile("F2Z 110/90").verifiedOnVehicle, "F2Z 110/90 verified");
        require(!F2zLightingFirmwareBuilder.specForProfile("F2z 110 Max").verifiedOnVehicle, "F2z 110 Max untested");

        // Test every compiled lighting firmware base (all 9 Cortex-M4 models)
        for (F2zLightingFirmwareBuilder.ModelSpec spec : F2zLightingFirmwareBuilder.ALL_UNIQUE_SPECS) {
            byte[] baseEnc = Files.readAllBytes(assets.resolve(spec.assetName));
            require(baseEnc.length == spec.encryptedSize, spec.id + " base size");

            F2zLightingConfig embedded = F2zLightingFirmwareBuilder.readConfigFromEncrypted(spec, baseEnc);
            require(embedded.park.mode == F2zLightingConfig.MODE_BREATH, spec.id + " default park");
            require(embedded.ride.mode == F2zLightingConfig.MODE_DUAL_BREATH, spec.id + " default ride");
            require(embedded.nitro.mode == F2zLightingConfig.MODE_STROBE, spec.id + " default nitro");
            require(embedded.nitroSource == F2zLightingConfig.SOURCE_STOCK_ORIG_PRIORITY, spec.id + " default src");
            require(embedded.followHeadlightDim, spec.id + " default dim ON");
            require(embedded.unlockSpeedDisplay25 == spec.hasSpeedPatch(), spec.id + " default speed patch");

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
            custom.unlockSpeedDisplay25 = true;

            byte[] patchedEnc = F2zLightingFirmwareBuilder.build(spec, baseEnc, custom);
            require(patchedEnc.length == baseEnc.length, spec.id + " patched length preserved");
            if (args.length > 1 && "F2Z_110".equals(spec.id)) {
                Files.write(Path.of(args[1]), patchedEnc);
            }

            byte[] plain = new NinebotTea().decrypt(patchedEnc);
            int plen = readIntLE(plain, 0x0C);
            int hcrc = readIntLE(plain, 0x10);
            CRC32 crc = new CRC32();
            crc.update(plain, 0x400, plen);
            require((int) crc.getValue() == hcrc, spec.id + " CRC-32 matches");
            require(readIntLE(plain, spec.sbrkFileOffset) == 0x2002FB00, spec.id + " _sbrk shrunk");
            if ("F2Z_110".equals(spec.id)) {
                require(plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET] == 0x30
                        && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 1] == (byte) 0xB5
                        && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 2] == (byte) 0xCB
                        && plain[F2zLightingFirmwareBuilder.RX_HOOK_FILE_OFFSET + 3] == (byte) 0xB0,
                        "F2Z_110 RX untouched stock");
            }

            F2zLightingConfig back = F2zLightingFirmwareBuilder.readConfigFromEncrypted(spec, patchedEnc);
            require(back.park.packWord0() == custom.park.packWord0(), spec.id + " park w0");
            require(back.ride.packWord0() == custom.ride.packWord0(), spec.id + " ride w0");
            require(back.nitro.packWord0() == custom.nitro.packWord0(), spec.id + " nitro w0");
            require(back.nitroSource == F2zLightingConfig.SOURCE_CUSTOM_ONLY, spec.id + " nitroSrc");
            require(back.powerKwWatts == 1800, spec.id + " watts");
            require(!back.followHeadlightDim, spec.id + " dim off");
            require(back.unlockSpeedDisplay25 == spec.hasSpeedPatch(), spec.id + " spd unlocked");

            if (spec.hasSpeedPatch()) {
                F2zLightingConfig stockSpdCfg = custom.copy();
                stockSpdCfg.unlockSpeedDisplay25 = false;
                byte[] stockSpdEnc = F2zLightingFirmwareBuilder.build(spec, baseEnc, stockSpdCfg);
                require(!F2zLightingFirmwareBuilder.readConfigFromEncrypted(spec, stockSpdEnc).unlockSpeedDisplay25,
                        spec.id + " spd restored stock");
            }
            if (!spec.verifiedOnVehicle) {
                require(custom.suggestedFileName(spec).contains("未测试慎用"), spec.id + " untested filename tag");
                require(custom.summaryText(spec).contains("未经实车测试"), spec.id + " untested summary tag");
            }
        }

        System.out.println("F2zLightingSelfTest PASS (" + assertions + " assertions across "
                + F2zLightingFirmwareBuilder.ALL_UNIQUE_SPECS.size() + " models)");
    }

    private static int readIntLE(byte[] b, int o) {
        return ByteBuffer.wrap(b, o, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static void require(boolean ok, String label) {
        assertions++;
        if (!ok) throw new AssertionError(label);
    }
}
