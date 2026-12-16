package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.CRC32;

/**
 * Patches the fixed 80-byte "F2ZL" config block inside F2Z_DIS_v865_lighting_v1.bin,
 * recalculates the RAW F2ZVCU payload CRC-32, re-encrypts with Ninebot TEA, and verifies round-trip.
 */
final class F2zLightingFirmwareBuilder {
    static final String BASE_ASSET = "F2Z_DIS_v865_lighting_v1.bin";
    static final int BASE_ENCRYPTED_SIZE = 416616;
    static final String BASE_SHA256 =
            "0BC76FCFD5E761192C0DC51E4F67D8964B737476027A0DC7A02EC1A0E8E543B1";

    static final int HEADER_SIZE = 0x400;
    static final int SPEED_CAP_FILE_OFFSET = 0x275A4; // 0x400 + 0x271A4 (VA 0x000375A4)
    static final byte SPEED_CAP_STOCK_LO = 0x67;      // bgt #0x37676
    static final byte SPEED_CAP_STOCK_HI = (byte) 0xDC;
    static final byte SPEED_CAP_NOP_LO = 0x00;        // nop (F2Z_DIS_v865_25.bin)
    static final byte SPEED_CAP_NOP_HI = (byte) 0xBF;
    static final int RX_HOOK_FILE_OFFSET = 0x02BAA0;  // 0x400 + 0x02B6A0 (VA 0x0003BAA0)
    static final byte[] RX_STOCK_BYTES = {0x30, (byte) 0xB5, (byte) 0xCB, (byte) 0xB0}; // push {r4,r5,lr}; sub sp,#0x12c
    static final byte[] RX_HOOK_BYTES  = {0x39, (byte) 0xF0, 0x36, (byte) 0xB9};        // b.w #0x00074d10
    static final int CONFIG_FILE_OFFSET = 0x64CA0; // 0x400 header + 0x648A0 stock payload end
    static final int CONFIG_MAGIC = 0x4C5A3246;    // "F2ZL"
    static final int CONFIG_VERSION = 1;
    private static final byte[] EXPECTED_RAW_MAGIC = {
            'R', 'A', 'W', ' ', 'F', '2', 'Z', 'V', 'C', 'U', 0, 0
    };

    private F2zLightingFirmwareBuilder() { }

    static byte[] build(byte[] baseEncrypted, F2zLightingConfig config) {
        if (baseEncrypted == null || baseEncrypted.length != BASE_ENCRYPTED_SIZE) {
            throw new IllegalArgumentException("F2z 110 灯效底包大小校验失败");
        }
        if (config == null) {
            throw new IllegalArgumentException("灯效配置不能为空");
        }
        String baseHash = sha256Hex(baseEncrypted);
        if (!BASE_SHA256.equalsIgnoreCase(baseHash)) {
            throw new SecurityException("F2z 110 灯效底包 SHA-256 校验失败");
        }

        config.sanitize();
        NinebotTea tea = new NinebotTea();
        byte[] plain = tea.decrypt(baseEncrypted);

        // Verify RAW F2ZVCU container header & "F2ZL" config block
        if (plain.length < CONFIG_FILE_OFFSET + 0x50) {
            throw new IllegalStateException("解密后固件长度异常");
        }
        for (int i = 0; i < EXPECTED_RAW_MAGIC.length; i++) {
            if (plain[i] != EXPECTED_RAW_MAGIC[i]) {
                throw new IllegalStateException("底包容器头不是 RAW F2ZVCU");
            }
        }
        int payloadLen = readIntLE(plain, 0x0C);
        if (payloadLen <= 0x648A0 + 0x50 || HEADER_SIZE + payloadLen > plain.length) {
            throw new IllegalStateException("底包载荷长度字段异常");
        }
        if (readIntLE(plain, CONFIG_FILE_OFFSET) != CONFIG_MAGIC
                || readIntLE(plain, CONFIG_FILE_OFFSET + 4) != CONFIG_VERSION) {
            throw new IllegalStateException("未找到有效的 F2ZL 配置块");
        }
        boolean isStockCap = plain[SPEED_CAP_FILE_OFFSET] == SPEED_CAP_STOCK_LO
                && plain[SPEED_CAP_FILE_OFFSET + 1] == SPEED_CAP_STOCK_HI;
        boolean isNopCap = plain[SPEED_CAP_FILE_OFFSET] == SPEED_CAP_NOP_LO
                && plain[SPEED_CAP_FILE_OFFSET + 1] == SPEED_CAP_NOP_HI;
        if (!isStockCap && !isNopCap) {
            throw new IllegalStateException("25 km/h 速度显示上限指令校验失败");
        }
        if (config.unlockSpeedDisplay25) {
            plain[SPEED_CAP_FILE_OFFSET] = SPEED_CAP_NOP_LO;
            plain[SPEED_CAP_FILE_OFFSET + 1] = SPEED_CAP_NOP_HI;
        } else {
            plain[SPEED_CAP_FILE_OFFSET] = SPEED_CAP_STOCK_LO;
            plain[SPEED_CAP_FILE_OFFSET + 1] = SPEED_CAP_STOCK_HI;
        }
        if (!matchesBytes(plain, RX_HOOK_FILE_OFFSET, RX_STOCK_BYTES)
                && !matchesBytes(plain, RX_HOOK_FILE_OFFSET, RX_HOOK_BYTES)) {
            throw new IllegalStateException("蓝牙 RX 入口指令校验失败");
        }
        byte[] desiredRx = config.safeModeNoBleHook ? RX_STOCK_BYTES : RX_HOOK_BYTES;
        System.arraycopy(desiredRx, 0, plain, RX_HOOK_FILE_OFFSET, desiredRx.length);

        // Write 20 configuration words at CONFIG_FILE_OFFSET (0x64CA0..0x64CEF)
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x00, CONFIG_MAGIC);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x04, CONFIG_VERSION);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x08, config.park.packWord0());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x0C, config.park.packWord1());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x10, config.ride.packWord0());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x14, config.ride.packWord1());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x18, config.nitro.packWord0());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x1C, config.nitro.packWord1());
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x20, config.nitroSource);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x24, config.customTriggerType);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x28, config.powerKwWatts);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x2C, config.peakPercent);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x30, config.throttlePercent);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x34, config.minSpeedMkmh);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x38, config.confirmDelayMs);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x3C, config.exitDelayMs);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x40, config.followHeadlightDim ? 1 : 0);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x44, config.bootDelayMs);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x48, 0);
        writeIntLE(plain, CONFIG_FILE_OFFSET + 0x4C, 0);

        // Recalculate standard IEEE CRC-32 over payload
        CRC32 crc32 = new CRC32();
        crc32.update(plain, HEADER_SIZE, payloadLen);
        int newCrc = (int) crc32.getValue();
        writeIntLE(plain, 0x10, newCrc);

        // Re-encrypt with Ninebot TEA (using exact payload + 0x400 header; NinebotTea.encrypt pads to 8B)
        byte[] rawToEncrypt = Arrays.copyOf(plain, HEADER_SIZE + payloadLen);
        byte[] encrypted = tea.encrypt(rawToEncrypt);

        // Mandatory round-trip verification before returning flashable bytes
        byte[] verifyPlain = tea.decrypt(encrypted);
        CRC32 verifyCrc = new CRC32();
        verifyCrc.update(verifyPlain, HEADER_SIZE, payloadLen);
        if ((int) verifyCrc.getValue() != newCrc || readIntLE(verifyPlain, 0x10) != newCrc) {
            throw new IllegalStateException("重加密后 CRC-32 自检失败");
        }
        byte expSpdLo = config.unlockSpeedDisplay25 ? SPEED_CAP_NOP_LO : SPEED_CAP_STOCK_LO;
        byte expSpdHi = config.unlockSpeedDisplay25 ? SPEED_CAP_NOP_HI : SPEED_CAP_STOCK_HI;
        if (readIntLE(verifyPlain, CONFIG_FILE_OFFSET + 0x08) != config.park.packWord0()
                || readIntLE(verifyPlain, CONFIG_FILE_OFFSET + 0x18) != config.nitro.packWord0()
                || readIntLE(verifyPlain, CONFIG_FILE_OFFSET + 0x20) != config.nitroSource
                || verifyPlain[SPEED_CAP_FILE_OFFSET] != expSpdLo
                || verifyPlain[SPEED_CAP_FILE_OFFSET + 1] != expSpdHi
                || !matchesBytes(verifyPlain, RX_HOOK_FILE_OFFSET, desiredRx)) {
            throw new IllegalStateException("重加密后配置自检失败");
        }
        return encrypted;
    }

    static F2zLightingConfig readConfigFromEncrypted(byte[] encrypted) {
        NinebotTea tea = new NinebotTea();
        byte[] plain = tea.decrypt(encrypted);
        if (plain.length < CONFIG_FILE_OFFSET + 0x50
                || readIntLE(plain, CONFIG_FILE_OFFSET) != CONFIG_MAGIC) {
            throw new IllegalArgumentException("不是有效的 F2z 110 灯效固件");
        }
        F2zLightingConfig cfg = F2zLightingConfig.defaults();
        cfg.park = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x08),
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x0C));
        cfg.ride = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x10),
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x14));
        cfg.nitro = F2zLightingConfig.Zone.fromWords(
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x18),
                readIntLE(plain, CONFIG_FILE_OFFSET + 0x1C));
        cfg.nitroSource = readIntLE(plain, CONFIG_FILE_OFFSET + 0x20);
        cfg.customTriggerType = readIntLE(plain, CONFIG_FILE_OFFSET + 0x24);
        cfg.powerKwWatts = readIntLE(plain, CONFIG_FILE_OFFSET + 0x28);
        cfg.peakPercent = readIntLE(plain, CONFIG_FILE_OFFSET + 0x2C);
        cfg.throttlePercent = readIntLE(plain, CONFIG_FILE_OFFSET + 0x30);
        cfg.minSpeedMkmh = readIntLE(plain, CONFIG_FILE_OFFSET + 0x34);
        cfg.confirmDelayMs = readIntLE(plain, CONFIG_FILE_OFFSET + 0x38);
        cfg.exitDelayMs = readIntLE(plain, CONFIG_FILE_OFFSET + 0x3C);
        cfg.followHeadlightDim = readIntLE(plain, CONFIG_FILE_OFFSET + 0x40) != 0;
        cfg.unlockSpeedDisplay25 = plain[SPEED_CAP_FILE_OFFSET] == SPEED_CAP_NOP_LO
                && plain[SPEED_CAP_FILE_OFFSET + 1] == SPEED_CAP_NOP_HI;
        cfg.safeModeNoBleHook = matchesBytes(plain, RX_HOOK_FILE_OFFSET, RX_STOCK_BYTES);
        cfg.bootDelayMs = readIntLE(plain, CONFIG_FILE_OFFSET + 0x44);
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
