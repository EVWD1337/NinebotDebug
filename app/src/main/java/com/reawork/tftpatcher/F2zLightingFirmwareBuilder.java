package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Multi-model on-device firmware builder for Ninebot Cortex-M4 DIS zero-BLE-hook RGB lighting bases.
 * Supports F2Z 110/90 (real-vehicle verified) and 8 additional Cortex-M4 models (9 UI profiles,
 * emulation-verified only / UNTESTED on real vehicle hardware). Excludes MZMIX2024.
 */
final class F2zLightingFirmwareBuilder {
    static final int HEADER_SIZE = 0x400;
    static final int CONFIG_MAGIC = 0x4C5A3246;    // "F2ZL"
    static final int CONFIG_VERSION = 1;

    // Legacy F2Z 110/90 constants retained for compatibility with existing checks
    static final String BASE_ASSET = "F2Z_DIS_v865_lighting_v1.bin";
    static final int BASE_ENCRYPTED_SIZE = 414800;
    static final String BASE_SHA256 =
            "5BA857F5300DDB6E9061C4D40A9B679E2B82B76E992ECBA87B0FAF92FCD483F8";
    static final int SPEED_CAP_FILE_OFFSET = 0x275A4;
    static final int RX_HOOK_FILE_OFFSET = 0x02BAA0;
    static final byte[] RX_STOCK_BYTES = {0x30, (byte) 0xB5, (byte) 0xCB, (byte) 0xB0};

    static final class ModelSpec {
        final String id;
        final String displayName;
        final String shortFileTag;
        final String versionLabel;
        final String containerLabel;
        final String assetName;
        final String stockAsset;
        final int encryptedSize;
        final int configFileOffset;
        final int sbrkFileOffset;
        final String sha256;
        final byte[] rawMagic12;
        final int[][] speedPatches; // each {fileOffset, stockByte, unlockedByte}
        final boolean verifiedOnVehicle;

        ModelSpec(String id, String displayName, String shortFileTag, String versionLabel,
                  String containerLabel, String assetName, String stockAsset,
                  int encryptedSize, int configFileOffset, int sbrkFileOffset,
                  String sha256, String rawMagic, int[][] speedPatches,
                  boolean verifiedOnVehicle) {
            this.id = id;
            this.displayName = displayName;
            this.shortFileTag = shortFileTag;
            this.versionLabel = versionLabel;
            this.containerLabel = containerLabel;
            this.assetName = assetName;
            this.stockAsset = stockAsset;
            this.encryptedSize = encryptedSize;
            this.configFileOffset = configFileOffset;
            this.sbrkFileOffset = sbrkFileOffset;
            this.sha256 = sha256;
            byte[] m = new byte[12];
            byte[] raw = rawMagic.getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(raw, 0, m, 0, Math.min(12, raw.length));
            this.rawMagic12 = m;
            this.speedPatches = speedPatches == null ? new int[0][] : speedPatches;
            this.verifiedOnVehicle = verifiedOnVehicle;
        }

        boolean hasSpeedPatch() {
            return speedPatches.length > 0;
        }

        ModelSpec withDisplayName(String newDisplayName, String newShortTag) {
            return new ModelSpec(
                    id, newDisplayName, newShortTag, versionLabel, containerLabel,
                    assetName, stockAsset, encryptedSize, configFileOffset, sbrkFileOffset,
                    sha256, new String(rawMagic12, StandardCharsets.US_ASCII).replace("\0", ""),
                    speedPatches, verifiedOnVehicle
            );
        }
    }

    static final ModelSpec SPEC_F2Z_110 = new ModelSpec(
            "F2Z_110", "F2Z 110/90", "F2Z110_90_DIS355", "DIS 3.5.5 (v865)", "RAW F2ZVCU",
            "F2Z_DIS_v865_lighting_v1.bin", "F2Z_DIS_v865_stock.bin",
            414800, 0x64CA0, 0x42AEC,
            "5BA857F5300DDB6E9061C4D40A9B679E2B82B76E992ECBA87B0FAF92FCD483F8",
            "RAW F2ZVCU",
            new int[][]{{0x275A4, 0x67, 0x00}, {0x275A5, 0xDC, 0xBF}},
            true
    );

    static final ModelSpec SPEC_F2Z_110MAX = new ModelSpec(
            "F2Z_110MAX", "F2z 110 Max", "F2Z110MAX_DIS2401", "DIS 2401 (3.97.8739)", "RAW D3X2FCT",
            "F2Z_110MAX_DIS_2401_lighting_v1.bin", "F2Z_110MAX_DIS_2401_stock.bin",
            425288, 0x67594, 0x49250,
            "AEABA6DC821AE63D18E9275F743203176E85C5589ADB016908F06311D7CA3A38",
            "RAW D3X2FCT",
            new int[][]{{0x2CF99, 0xDD, 0xE0}},
            false
    );

    static final ModelSpec SPEC_CZ90 = new ModelSpec(
            "CZ90", "Cz90", "CZ90_DIS1323", "DIS v1323", "RAW CzMIXVCU",
            "CZ90_DIS_v1323_lighting_v1.bin", "CZ90_DIS_v1323_stock.bin",
            439992, 0x6AF04, 0x47128,
            "4263785F4973D98C127E90F8EA9A18008DCC315A2AF750256F10ABC12767E043",
            "RAW CzMIXVCU",
            new int[][]{{0x2BBD8, 0x67, 0x00}, {0x2BBD9, 0xDC, 0xBF}, {0x2BBF7, 0xDD, 0xE0},
                    {0x2BC4F, 0xDD, 0xE0}, {0x2BCA4, 0xA8, 0x00}},
            false
    );

    static final ModelSpec SPEC_MZMIX25 = new ModelSpec(
            "MZMIX25", "MZ MIX 25", "MZMIX25_DIS315", "DIS v3.1.5", "RAW MZPROVC1",
            "MZMIX25_DIS_lighting_v1.bin", "MZMIX25_stock.bin",
            414736, 0x64C38, 0x43474,
            "DDBCAB22654F8DC748D8BED704A5C7FD67C7AAD253323D228F79F7FAC5E4BE54",
            "RAW MZPROVC1",
            new int[][]{{0x27A19, 0xDD, 0xE0}, {0x27A84, 0xA8, 0x3C}, {0x27A85, 0xBF, 0x46},
                    {0x27A86, 0x3C, 0x00}, {0x27A87, 0x46, 0xBF}},
            false
    );

    static final ModelSpec SPEC_MMAX2_110P = new ModelSpec(
            "MMAX2_110P", "Mmax2 110P", "MMAX2_110P_DIS641", "DIS v6.4.1", "RAW D2X2FCT",
            "MMAX2_110P_DIS_lighting_v1.bin", "MMAX2_110P_stock.bin",
            433304, 0x694C8, 0x4B520,
            "493AF8E2BF3715B68B624FE52CA05486E7C2CF2E37ABA849B46B804198A443B9",
            "RAW D2X2FCT",
            new int[][]{{0x2EF81, 0xDD, 0xE0}, {0x2EFEC, 0xA8, 0x3C}, {0x2EFED, 0xBF, 0x46},
                    {0x2EFEE, 0x3C, 0x00}, {0x2EFEF, 0x46, 0xBF}},
            false
    );

    static final ModelSpec SPEC_MMAX110_MK2 = new ModelSpec(
            "MMAX110_MK2", "MMax110MK2", "MMAX110MK2_DIS", "DIS 原厂基线", "RAW D2X2FCT",
            "MMAX110_MK2_DIS_lighting_v1.bin", "MMAX110_MK2_stock.bin",
            436656, 0x6A1DC, 0x4EE18,
            "BFA0826425FD0C45069FEC767551BA074664223B469D3C6B7DA1C3E866A43E83",
            "RAW D2X2FCT",
            new int[0][],
            false
    );

    static final ModelSpec SPEC_MZ3_30 = new ModelSpec(
            "MZ3_30", "MZ3 30", "MZ3_30_DIS237", "DIS v2.37.8412", "RAW 95PROVC1",
            "MZ3_30_DIS_lighting_v1.bin", "MZ3_30_original.bin",
            420104, 0x66134, 0x42EF4,
            "D1B9EB350683917D1E9270617312BBB31B52EDD29D6159D122B9B44E8B6E56CF",
            "RAW 95PROVC1",
            new int[][]{{0x27381, 0xDD, 0xE0}, {0x273EC, 0xA8, 0x3C}, {0x273ED, 0xBF, 0x46},
                    {0x273EE, 0x3C, 0x00}, {0x273EF, 0x46, 0xBF}},
            false
    );

    static final ModelSpec SPEC_FZ330 = new ModelSpec(
            "FZ330", "FZ330", "FZ330_DIS61358", "DIS 61358", "RAW 24X03",
            "FZ330_DIS_61358_lighting_v1.bin", "FZ330_DIS_61358_stock.bin",
            406720, 0x62CF4, 0x3C670,
            "505FF77D20BA815E3A77E21DED50D5EFBB2E542D6FE915247055269729F71B7A",
            "RAW 24X03",
            new int[][]{{0x22A56, 0x40, 0x00}, {0x22A57, 0xF3, 0xF0},
                    {0x22A59, 0x80, 0xB8}, {0x22B49, 0xDD, 0xE0}},
            false
    );

    static final ModelSpec SPEC_FZ3_110 = new ModelSpec(
            "FZ3_110", "Fz3 110", "FZ3_110_DIS14111", "DIS v14.1.11", "RAW 24X03",
            "FZ3_110_DIS_v14_1_11_lighting_v1.bin", "FZ3_110_DIS_v14_1_11_stock.bin",
            414768, 0x64C60, 0x3D9B0,
            "DD1A3EDA4B4641D8EF3B0B441702C5AEA539522DB66DAAF2059237FA8A567D29",
            "RAW 24X03",
            new int[][]{{0x23956, 0x40, 0x00}, {0x23957, 0xF3, 0xF0},
                    {0x23959, 0x80, 0xB8}, {0x23A49, 0xDD, 0xE0}},
            false
    );

    static final List<ModelSpec> ALL_UNIQUE_SPECS = Collections.unmodifiableList(Arrays.asList(
            SPEC_F2Z_110, SPEC_F2Z_110MAX, SPEC_CZ90, SPEC_MZMIX25,
            SPEC_MMAX2_110P, SPEC_MMAX110_MK2, SPEC_MZ3_30, SPEC_FZ330, SPEC_FZ3_110
    ));

    private static final Map<String, ModelSpec> PROFILE_MAP = new LinkedHashMap<>();
    static {
        // Note: MZMIX2024 is intentionally excluded (uses its own v14 lighting suite).
        PROFILE_MAP.put("F2Z 110/90", SPEC_F2Z_110);
        PROFILE_MAP.put("F2z 110 Max", SPEC_F2Z_110MAX);
        PROFILE_MAP.put("Cz90", SPEC_CZ90);
        PROFILE_MAP.put("MZ MIX 25", SPEC_MZMIX25);
        PROFILE_MAP.put("MZMAX2025", SPEC_MZMIX25.withDisplayName("MZMAX2025", "MZMAX2025_DIS315"));
        PROFILE_MAP.put("Mmax2 110P", SPEC_MMAX2_110P);
        PROFILE_MAP.put("MMax110MK2", SPEC_MMAX110_MK2);
        PROFILE_MAP.put("MZ3 30", SPEC_MZ3_30);
        PROFILE_MAP.put("FZ330", SPEC_FZ330);
        PROFILE_MAP.put("Fz3 110", SPEC_FZ3_110);
    }

    private F2zLightingFirmwareBuilder() { }

    static ModelSpec specForProfile(String profileName) {
        return profileName == null ? null : PROFILE_MAP.get(profileName);
    }

    static byte[] build(byte[] baseEncrypted, F2zLightingConfig config) {
        return build(SPEC_F2Z_110, baseEncrypted, config);
    }

    static byte[] build(ModelSpec spec, byte[] baseEncrypted, F2zLightingConfig config) {
        if (spec == null) {
            throw new IllegalArgumentException("不支持该车型的灯效底包");
        }
        if (baseEncrypted == null || baseEncrypted.length != spec.encryptedSize) {
            throw new IllegalArgumentException(spec.displayName + " 灯效底包大小校验失败");
        }
        if (config == null) {
            throw new IllegalArgumentException("灯效配置不能为空");
        }
        String baseHash = sha256Hex(baseEncrypted);
        if (!spec.sha256.equalsIgnoreCase(baseHash)) {
            throw new SecurityException(spec.displayName + " 灯效底包 SHA-256 校验失败");
        }

        config.sanitize();
        NinebotTea tea = new NinebotTea();
        byte[] plain = tea.decrypt(baseEncrypted);

        int cfgOff = spec.configFileOffset;
        if (plain.length < cfgOff + 0x50) {
            throw new IllegalStateException("解密后固件长度异常");
        }
        for (int i = 0; i < spec.rawMagic12.length; i++) {
            if (plain[i] != spec.rawMagic12[i]) {
                throw new IllegalStateException("底包容器头与 " + spec.containerLabel + " 不匹配");
            }
        }
        int payloadLen = readIntLE(plain, 0x0C);
        if (payloadLen <= (cfgOff - HEADER_SIZE) + 0x50 || HEADER_SIZE + payloadLen > plain.length) {
            throw new IllegalStateException("底包载荷长度字段异常");
        }
        if (readIntLE(plain, cfgOff) != CONFIG_MAGIC
                || readIntLE(plain, cfgOff + 4) != CONFIG_VERSION) {
            throw new IllegalStateException("未找到有效的 F2ZL 配置块");
        }
        if (readIntLE(plain, spec.sbrkFileOffset) != 0x2002FB00) {
            throw new IllegalStateException("底包 _sbrk 堆栈隔离边界校验失败");
        }
        if ("F2Z_110".equals(spec.id) && !matchesBytes(plain, RX_HOOK_FILE_OFFSET, RX_STOCK_BYTES)) {
            throw new IllegalStateException("蓝牙 RX 入口非原厂指令，终止打包");
        }

        // Apply or revert 25 km/h speed display patch bytes
        for (int[] p : spec.speedPatches) {
            int foff = p[0];
            byte stockB = (byte) p[1];
            byte unlB = (byte) p[2];
            if (plain[foff] != stockB && plain[foff] != unlB) {
                throw new IllegalStateException(
                        String.format(Locale.US, "速度显示补丁偏移 0x%X 校验失败", foff));
            }
            plain[foff] = config.unlockSpeedDisplay25 ? unlB : stockB;
        }

        // Write 20 configuration words at cfgOff..cfgOff+0x4F
        writeIntLE(plain, cfgOff + 0x00, CONFIG_MAGIC);
        writeIntLE(plain, cfgOff + 0x04, CONFIG_VERSION);
        writeIntLE(plain, cfgOff + 0x08, config.park.packWord0());
        writeIntLE(plain, cfgOff + 0x0C, config.park.packWord1());
        writeIntLE(plain, cfgOff + 0x10, config.ride.packWord0());
        writeIntLE(plain, cfgOff + 0x14, config.ride.packWord1());
        writeIntLE(plain, cfgOff + 0x18, config.nitro.packWord0());
        writeIntLE(plain, cfgOff + 0x1C, config.nitro.packWord1());
        writeIntLE(plain, cfgOff + 0x20, config.nitroSource);
        writeIntLE(plain, cfgOff + 0x24, config.customTriggerType);
        writeIntLE(plain, cfgOff + 0x28, config.powerKwWatts);
        writeIntLE(plain, cfgOff + 0x2C, config.peakPercent);
        writeIntLE(plain, cfgOff + 0x30, config.throttlePercent);
        writeIntLE(plain, cfgOff + 0x34, config.minSpeedMkmh);
        writeIntLE(plain, cfgOff + 0x38, config.confirmDelayMs);
        writeIntLE(plain, cfgOff + 0x3C, config.exitDelayMs);
        writeIntLE(plain, cfgOff + 0x40, config.followHeadlightDim ? 1 : 0);
        writeIntLE(plain, cfgOff + 0x44, config.bootDelayMs);
        writeIntLE(plain, cfgOff + 0x48, 0);
        writeIntLE(plain, cfgOff + 0x4C, 0);

        // Recalculate standard IEEE CRC-32 over payload
        CRC32 crc32 = new CRC32();
        crc32.update(plain, HEADER_SIZE, payloadLen);
        int newCrc = (int) crc32.getValue();
        writeIntLE(plain, 0x10, newCrc);

        // Re-encrypt with Ninebot TEA
        byte[] rawToEncrypt = Arrays.copyOf(plain, HEADER_SIZE + payloadLen);
        byte[] encrypted = tea.encrypt(rawToEncrypt);

        // Mandatory round-trip verification before returning flashable bytes
        byte[] verifyPlain = tea.decrypt(encrypted);
        CRC32 verifyCrc = new CRC32();
        verifyCrc.update(verifyPlain, HEADER_SIZE, payloadLen);
        if ((int) verifyCrc.getValue() != newCrc || readIntLE(verifyPlain, 0x10) != newCrc) {
            throw new IllegalStateException("重加密后 CRC-32 自检失败");
        }
        if (readIntLE(verifyPlain, cfgOff + 0x08) != config.park.packWord0()
                || readIntLE(verifyPlain, cfgOff + 0x18) != config.nitro.packWord0()
                || readIntLE(verifyPlain, cfgOff + 0x20) != config.nitroSource
                || readIntLE(verifyPlain, spec.sbrkFileOffset) != 0x2002FB00) {
            throw new IllegalStateException("重加密后配置自检失败");
        }
        for (int[] p : spec.speedPatches) {
            byte exp = (byte) (config.unlockSpeedDisplay25 ? p[2] : p[1]);
            if (verifyPlain[p[0]] != exp) {
                throw new IllegalStateException("重加密后速度显示补丁自检失败");
            }
        }
        return encrypted;
    }

    static F2zLightingConfig readConfigFromEncrypted(byte[] encrypted) {
        return readConfigFromEncrypted(SPEC_F2Z_110, encrypted);
    }

    static F2zLightingConfig readConfigFromEncrypted(ModelSpec spec, byte[] encrypted) {
        NinebotTea tea = new NinebotTea();
        byte[] plain = tea.decrypt(encrypted);
        int cfgOff = spec.configFileOffset;
        if (plain.length < cfgOff + 0x50 || readIntLE(plain, cfgOff) != CONFIG_MAGIC) {
            throw new IllegalArgumentException("不是有效的 " + spec.displayName + " 灯效固件");
        }
        F2zLightingConfig cfg = F2zLightingConfig.defaults();
        cfg.park = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, cfgOff + 0x08), readIntLE(plain, cfgOff + 0x0C));
        cfg.ride = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, cfgOff + 0x10), readIntLE(plain, cfgOff + 0x14));
        cfg.nitro = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, cfgOff + 0x18), readIntLE(plain, cfgOff + 0x1C));
        cfg.nitroSource = readIntLE(plain, cfgOff + 0x20);
        cfg.customTriggerType = readIntLE(plain, cfgOff + 0x24);
        cfg.powerKwWatts = readIntLE(plain, cfgOff + 0x28);
        cfg.peakPercent = readIntLE(plain, cfgOff + 0x2C);
        cfg.throttlePercent = readIntLE(plain, cfgOff + 0x30);
        cfg.minSpeedMkmh = readIntLE(plain, cfgOff + 0x34);
        cfg.confirmDelayMs = readIntLE(plain, cfgOff + 0x38);
        cfg.exitDelayMs = readIntLE(plain, cfgOff + 0x3C);
        cfg.followHeadlightDim = readIntLE(plain, cfgOff + 0x40) != 0;
        if (spec.hasSpeedPatch()) {
            boolean allUnlocked = true;
            for (int[] p : spec.speedPatches) {
                if (plain[p[0]] != (byte) p[2]) {
                    allUnlocked = false;
                    break;
                }
            }
            cfg.unlockSpeedDisplay25 = allUnlocked;
        } else {
            cfg.unlockSpeedDisplay25 = false;
        }
        cfg.bootDelayMs = readIntLE(plain, cfgOff + 0x44);
        cfg.sanitize();
        return cfg;
    }

    private static boolean matchesBytes(byte[] data, int offset, byte[] expected) {
        if (offset < 0 || offset + expected.length > data.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if (data[offset + i] != expected[i]) return false;
        }
        return true;
    }

    private static int readIntLE(byte[] data, int offset) {
        return ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static void writeIntLE(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
        data[offset + 2] = (byte) (value >>> 16);
        data[offset + 3] = (byte) (value >>> 24);
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02X", b & 0xFF));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
