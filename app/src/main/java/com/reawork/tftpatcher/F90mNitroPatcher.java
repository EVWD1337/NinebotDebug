package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;

/**
 * Real-time V4 display patcher for Ninebot F90M DIS v2.5.11 (Steeldust_DIS_F).
 *
 * <p>Patches the bundled speed-unlocked base image ({@code F90M_DIS_v2_5_11_speed.bin})
 * to drive side RGB purple blink from bus current {@code [0x200002E6 + 0x08]} (0.01 A/LSB)
 * in gears 2 and 3 with a configurable entry threshold and 80% exit while keeping stock VA LCD
 * dynamic range, ODO, SIDE, and SIT behavior untouched.
 */
final class F90mNitroPatcher {
    static final String BASE_ASSET = "F90M_DIS_v2_5_11_speed.bin";
    static final int ENCRYPTED_SIZE = 103_688;
    static final int PLAINTEXT_SIZE = 103_684;
    static final int FLASH_BASE = 0x08003000;

    static final String BASE_ENCRYPTED_SHA256 =
            "a55c25797249abb41282b1095c1d096d46562d8d8e8e663c3e4d99c56ea9a12c";
    static final String BASE_PLAINTEXT_SHA256 =
            "984ff4793011bc3033bc46e4097adf4b61338697dd3dbf376ac476c1743e683c";

    static final int MIN_THRESHOLD_RAW = 1;
    static final int MAX_THRESHOLD_RAW = 32_767;
    static final int DEFAULT_ENTER_AMPS = 35;
    static final int UI_MIN_ENTER_AMPS = 10;
    static final int UI_MAX_ENTER_AMPS = 80;
    static final int EXIT_PERCENT = 80;

    /** One write only. An unchecked switch must never inherit an earlier threshold. */
    static final class Options {
        final boolean enabled;
        final int enterRaw;
        final int exitRaw;

        Options(boolean enabled, int enterAmps) {
            if (enabled && (enterAmps < UI_MIN_ENTER_AMPS || enterAmps > UI_MAX_ENTER_AMPS)) {
                throw new IllegalArgumentException("触发电流超出可选范围");
            }
            this.enabled = enabled;
            enterRaw = enabled ? enterAmps * 100 : 0;
            // Calculate in 0.01 A units. For instance, 28 A exits at 22.4 A.
            exitRaw = enterRaw * EXIT_PERCENT / 100;
        }

        String enterLabel() {
            return enterRaw / 100 + " A";
        }

        String exitLabel() {
            int tenths = exitRaw % 100 / 10;
            return exitRaw / 100 + (tenths == 0 ? "" : "." + tenths) + " A";
        }

        String summary() {
            return enabled
                    ? "氮气补丁开启 · 2/3 挡强制紫闪\n高于 " + enterLabel() + " 触发，低于 " + exitLabel() + " 退出"
                    : "氮气补丁关闭 · 仅写入表显解锁固件";
        }
    }

    private static final int REGION_A_ADDR = 0x080030C0;
    private static final int REGION_A_LEN = 64;
    private static final int REGION_B_ADDR = 0x08010588;
    private static final int REGION_B_LEN = 34;
    private static final int HOOK_CALL_ADDR = 0x080138B2;
    private static final int GEAR_CHECK_ADDR = 0x08010598;
    private static final int CLEAR_RX_AND_BE_ADDR = 0x0801058A;
    private static final int MEMSET_ADDR = 0x0801A8C6;
    private static final int STATUS_LITERAL_ADDR = 0x08010634;
    private static final int STATUS_STRUCT_ADDR = 0x20000B88;
    private static final int ESC_COMM_FLAG_ADDR = 0x200016C2;

    static final class Result {
        final byte[] encrypted;
        final byte[] plaintext;
        final int enterRaw;
        final int exitRaw;
        final int iapCrc;
        final String encryptedSha256;
        final String plaintextSha256;

        Result(
                byte[] encrypted,
                byte[] plaintext,
                int enterRaw,
                int exitRaw,
                int iapCrc,
                String encryptedSha256,
                String plaintextSha256
        ) {
            this.encrypted = encrypted;
            this.plaintext = plaintext;
            this.enterRaw = enterRaw;
            this.exitRaw = exitRaw;
            this.iapCrc = iapCrc;
            this.encryptedSha256 = encryptedSha256;
            this.plaintextSha256 = plaintextSha256;
        }
    }

    private F90mNitroPatcher() {
    }

    static int calculateIapCrc(byte[] encrypted) {
        if (encrypted == null) {
            throw new IllegalArgumentException("Encrypted firmware is null");
        }
        int sum = 0;
        for (byte value : encrypted) {
            sum += value & 0xFF;
        }
        return ~sum;
    }

    static byte[] prepareFirmware(byte[] baseEncrypted, Options options) {
        if (!options.enabled) {
            verifyBase(baseEncrypted);
            return baseEncrypted;
        }
        return patchEncrypted(baseEncrypted, options.enterRaw, options.exitRaw).encrypted;
    }

    private static void verifyBase(byte[] baseEncrypted) {
        if (baseEncrypted == null || baseEncrypted.length != ENCRYPTED_SIZE) {
            throw new IllegalArgumentException(
                    "Expected " + ENCRYPTED_SIZE + " encrypted bytes, got "
                            + (baseEncrypted == null ? -1 : baseEncrypted.length)
            );
        }
        String encInSha = sha256Hex(baseEncrypted);
        if (!BASE_ENCRYPTED_SHA256.equalsIgnoreCase(encInSha)) {
            throw new IllegalArgumentException(
                    "Base F90M encrypted SHA-256 mismatch: " + encInSha
            );
        }
    }

    static Result patchEncrypted(byte[] baseEncrypted, int enterRaw, int exitRaw) {
        validateThresholds(enterRaw, exitRaw);
        verifyBase(baseEncrypted);
        NinebotTea tea = new NinebotTea();
        byte[] basePlain = tea.decrypt(baseEncrypted);
        byte[] patchedPlain = patchPlaintext(basePlain, enterRaw, exitRaw);
        byte[] encrypted = tea.encrypt(patchedPlain);
        if (encrypted.length != ENCRYPTED_SIZE) {
            throw new IllegalStateException(
                    "Unexpected encrypted length: " + encrypted.length
            );
        }
        if (!Arrays.equals(tea.decrypt(encrypted), patchedPlain)) {
            throw new IllegalStateException("NinebotTEA round-trip verification failed");
        }
        return new Result(
                encrypted,
                patchedPlain,
                enterRaw,
                exitRaw,
                calculateIapCrc(encrypted),
                sha256Hex(encrypted),
                sha256Hex(patchedPlain)
        );
    }

    static byte[] patchPlaintext(byte[] basePlaintext, int enterRaw, int exitRaw) {
        validateThresholds(enterRaw, exitRaw);
        if (basePlaintext == null || basePlaintext.length != PLAINTEXT_SIZE) {
            throw new IllegalArgumentException(
                    "Expected " + PLAINTEXT_SIZE + " plaintext bytes, got "
                            + (basePlaintext == null ? -1 : basePlaintext.length)
            );
        }
        String plainInSha = sha256Hex(basePlaintext);
        if (!BASE_PLAINTEXT_SHA256.equalsIgnoreCase(plainInSha)) {
            throw new IllegalArgumentException(
                    "Base F90M plaintext SHA-256 mismatch: " + plainInSha
            );
        }

        byte[] buf = basePlaintext.clone();
        int statusLit = readIntLE(buf, STATUS_LITERAL_ADDR - FLASH_BASE);
        if (statusLit != STATUS_STRUCT_ADDR) {
            throw new IllegalStateException(
                    "Literal [0x08010634] mismatch: 0x" + Integer.toHexString(statusLit)
            );
        }

        // Region A (64 B): nitro_hook + literals
        writeChecked(
                buf,
                REGION_A_ADDR,
                new byte[REGION_A_LEN],
                buildRegionA(enterRaw, exitRaw),
                "Region A (nitro_hook)"
        );

        // Region B (34 B): clear_rx_and_be + gear_check
        writeChecked(
                buf,
                REGION_B_ADDR,
                hexToBytes("80213a8a3b8a49005b000b4081390a401343264a1100bc310b803b8abe321b0a1380"),
                buildRegionB(),
                "Region B (clear_rx_and_be + gear_check)"
        );

        // Region C (4 B): unconditional bl nitro_hook in 200Hz telemetry/power path
        writeChecked(
                buf,
                HOOK_CALL_ADDR,
                hexToBytes("d888bd23"),
                encodeThumbBl(HOOK_CALL_ADDR, REGION_A_ADDR),
                "Region C (hook call)"
        );

        // Region D (16 B): 4 ESC timeout memset sites -> bl clear_rx_and_be
        writeChecked(
                buf,
                0x0800F01A,
                hexToBytes("0bf054fc"),
                encodeThumbBl(0x0800F01A, CLEAR_RX_AND_BE_ADDR),
                "Region D1 (timeout 1)"
        );
        writeChecked(
                buf,
                0x0800F062,
                hexToBytes("0bf030fc"),
                encodeThumbBl(0x0800F062, CLEAR_RX_AND_BE_ADDR),
                "Region D2 (timeout 2)"
        );
        writeChecked(
                buf,
                0x0800F2FC,
                hexToBytes("0bf0e3fa"),
                encodeThumbBl(0x0800F2FC, CLEAR_RX_AND_BE_ADDR),
                "Region D3 (timeout 3)"
        );
        writeChecked(
                buf,
                0x0800F33A,
                hexToBytes("0bf0c4fa"),
                encodeThumbBl(0x0800F33A, CLEAR_RX_AND_BE_ADDR),
                "Region D4 (timeout 4)"
        );

        // Region E (8 B span / 6 B flipped): Side RGB purple gate via UI+0x49 != 1 & 16C2 bypass
        writeChecked(buf, 0x0800A4F8, hexToBytes("4430"), hexToBytes("4930"), "Region E1");
        writeChecked(buf, 0x0800A4FE, hexToBytes("00d0"), hexToBytes("00d1"), "Region E2");
        writeChecked(buf, 0x0800A502, hexToBytes("59480078"), hexToBytes("0120c046"), "Region E3");

        if (buf.length != PLAINTEXT_SIZE) {
            throw new IllegalStateException("Unexpected patched plaintext length: " + buf.length);
        }
        String tag = new String(buf, 0x100, 16, StandardCharsets.US_ASCII);
        if (!"Steeldust_DIS_F\0".equals(tag)) {
            throw new IllegalStateException("Firmware tag +0x0100 corrupted");
        }
        int sp = readIntLE(buf, 0);
        if ((sp & 0x2FFE0000) != 0x20000000) {
            throw new IllegalStateException("Initial SP out of SRAM range: 0x" + Integer.toHexString(sp));
        }
        return buf;
    }

    private static void validateThresholds(int enterRaw, int exitRaw) {
        if (exitRaw < MIN_THRESHOLD_RAW
                || enterRaw < exitRaw
                || enterRaw > MAX_THRESHOLD_RAW) {
            throw new IllegalArgumentException(
                    "Thresholds must satisfy 1 <= exit (" + exitRaw + ") <= enter ("
                            + enterRaw + ") <= " + MAX_THRESHOLD_RAW
            );
        }
    }

    private static byte[] buildRegionA(int enterRaw, int exitRaw) {
        ByteBuffer buf = ByteBuffer.allocate(REGION_A_LEN).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 0xB526);  // +0x00 (30c0): push {r1, r2, r5, lr}
        buf.putShort((short) 0x88D8);  // +0x02 (30c2): ldrh r0, [r3, #6] (keep stock power W)
        buf.putShort((short) 0x891D);  // +0x04 (30c4): ldrh r5, [r3, #8] (bus current 0.01 A/LSB)
        buf.putShort((short) 0xB22D);  // +0x06 (30c6): sxth r5, r5
        buf.putShort((short) 0x4A0B);  // +0x08 (30c8): ldr  r2, [pc, #0x2c] -> 0x080030F8
        buf.putShort((short) 0x7812);  // +0x0A (30ca): ldrb r2, [r2]        -> [0x200016C2]
        buf.put(encodeThumbBl(REGION_A_ADDR + 0x0C, GEAR_CHECK_ADDR));  // +0x0C: bl gear_check
        buf.putShort((short) 0x21BE);  // +0x10 (30d0): movs r1, #0xbe
        buf.putShort((short) 0x3B01);  // +0x12 (30d2): subs r3, #1
        buf.putShort((short) 0x2B01);  // +0x14 (30d4): cmp  r3, #1
        buf.putShort(encodeThumbBcc(0x8, REGION_A_ADDR + 0x16, REGION_A_ADDR + 0x30));  // bhi clear_be
        buf.putShort((short) 0x4A08);  // +0x18 (30d8): ldr  r2, [pc, #0x20] -> 0x080030FC
        buf.putShort((short) 0x5A63);  // +0x1A (30da): ldrh r3, [r4, r1]    -> [STATUS + 0xBE]
        buf.putShort((short) 0x2B00);  // +0x1C (30dc): cmp  r3, #0
        buf.putShort(encodeThumbBcc(0x1, REGION_A_ADDR + 0x1E, REGION_A_ADDR + 0x2A));  // bne active
        buf.putShort((short) 0xB292);  // +0x20 (30e0): uxth r2, r2          -> enterRaw
        buf.putShort((short) 0x4295);  // +0x22 (30e2): cmp  r5, r2
        buf.putShort(encodeThumbBcc(0xD, REGION_A_ADDR + 0x24, REGION_A_ADDR + 0x34));  // ble done
        buf.putShort((short) 0x23FF);  // +0x26 (30e6): movs r3, #0xff
        buf.putShort(encodeThumbB(REGION_A_ADDR + 0x28, REGION_A_ADDR + 0x32));         // b   store
        buf.putShort((short) 0x0C12);  // +0x2A (30ea): lsrs r2, r2, #16     -> exitRaw
        buf.putShort((short) 0x4295);  // +0x2C (30ec): cmp  r5, r2
        buf.putShort(encodeThumbBcc(0xA, REGION_A_ADDR + 0x2E, REGION_A_ADDR + 0x34));  // bge done
        buf.putShort((short) 0x2300);  // +0x30 (30f0): movs r3, #0          (clear_be)
        buf.putShort((short) 0x5263);  // +0x32 (30f2): strh r3, [r4, r1]    (store)
        buf.putShort((short) 0x23BD);  // +0x34 (30f4): movs r3, #0xbd       (done)
        buf.putShort((short) 0xBD26);  // +0x36 (30f6): pop  {r1, r2, r5, pc}
        buf.putInt(ESC_COMM_FLAG_ADDR); // +0x38 (30f8): .word 0x200016C2
        buf.putShort((short) enterRaw); // +0x3C (30fc): .hword enterRaw
        buf.putShort((short) exitRaw);  // +0x3E (30fe): .hword exitRaw
        byte[] out = buf.array();
        if (buf.position() != REGION_A_LEN) {
            throw new IllegalStateException("Region A size mismatch: " + buf.position());
        }
        return out;
    }

    private static byte[] buildRegionB() {
        ByteBuffer buf = ByteBuffer.allocate(REGION_B_LEN).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(encodeThumbB(REGION_B_ADDR, 0x080105AA));
        // clear_rx_and_be @ 0x0801058A
        buf.putShort((short) 0xB508);  // push {r3, lr}
        buf.putShort((short) 0x4B29);  // ldr  r3, [pc, #0xa4] -> [0x08010634] = 0x20000B88
        buf.putShort((short) 0x33BE);  // adds r3, #0xbe -> 0x20000C46
        buf.putShort((short) 0x8019);  // strh r1, [r3]
        buf.put(encodeThumbBl(0x08010592, MEMSET_ADDR));
        buf.putShort((short) 0xBD08);  // pop  {r3, pc}
        // gear_check @ 0x08010598
        buf.putShort((short) 0x2A01);  // cmp  r2, #1
        buf.putShort(encodeThumbBcc(0x0, 0x0801059A, 0x080105A2));  // beq stock
        buf.putShort((short) 0x7CA3);  // ldrb r3, [r4, #0x12]
        buf.putShort((short) 0x3B01);  // subs r3, #1
        buf.putShort((short) 0x4770);  // bx   lr
        // stock @ 0x080105A2
        buf.putShort((short) 0x89DB);  // ldrh r3, [r3, #0xe]
        buf.putShort((short) 0x079B);  // lsls r3, r3, #30
        buf.putShort((short) 0x0F9B);  // lsrs r3, r3, #30
        buf.putShort((short) 0x4770);  // bx   lr
        byte[] out = buf.array();
        if (buf.position() != REGION_B_LEN) {
            throw new IllegalStateException("Region B size mismatch: " + buf.position());
        }
        return out;
    }

    private static byte[] encodeThumbBl(int srcAddr, int dstAddr) {
        int delta = dstAddr - (srcAddr + 4);
        if ((delta & 1) != 0 || delta < -0x400000 || delta > 0x3FFFFE) {
            throw new IllegalArgumentException("BL out of range: 0x" + Integer.toHexString(srcAddr));
        }
        int imm22 = (delta >> 1) & 0x3FFFFF;
        int hi = 0xF000 | ((imm22 >> 11) & 0x7FF);
        int lo = 0xF800 | (imm22 & 0x7FF);
        byte[] out = new byte[4];
        out[0] = (byte) hi;
        out[1] = (byte) (hi >>> 8);
        out[2] = (byte) lo;
        out[3] = (byte) (lo >>> 8);
        return out;
    }

    private static short encodeThumbB(int srcAddr, int dstAddr) {
        int delta = dstAddr - (srcAddr + 4);
        if ((delta & 1) != 0 || delta < -2048 || delta > 2046) {
            throw new IllegalArgumentException("B out of range: 0x" + Integer.toHexString(srcAddr));
        }
        int imm11 = (delta >> 1) & 0x7FF;
        return (short) (0xE000 | imm11);
    }

    private static short encodeThumbBcc(int cond, int srcAddr, int dstAddr) {
        int delta = dstAddr - (srcAddr + 4);
        if ((delta & 1) != 0 || delta < -256 || delta > 254) {
            throw new IllegalArgumentException("Bcc out of range: 0x" + Integer.toHexString(srcAddr));
        }
        int imm8 = (delta >> 1) & 0xFF;
        return (short) (0xD000 | ((cond & 0xF) << 8) | imm8);
    }

    private static void writeChecked(
            byte[] buf,
            int addr,
            byte[] expected,
            byte[] replacement,
            String label
    ) {
        if (expected.length != replacement.length) {
            throw new IllegalStateException(label + " length mismatch");
        }
        int off = addr - FLASH_BASE;
        for (int i = 0; i < expected.length; i++) {
            if (buf[off + i] != expected[i]) {
                throw new IllegalStateException(
                        label + " @ 0x" + Integer.toHexString(addr) + " baseline byte mismatch at +" + i
                );
            }
        }
        System.arraycopy(replacement, 0, buf, off, replacement.length);
    }

    private static int readIntLE(byte[] data, int offset) {
        return ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static byte[] hexToBytes(String hex) {
        if ((hex.length() & 1) != 0) {
            throw new IllegalArgumentException("Odd hex length");
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("Invalid hex char");
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder b = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                b.append(String.format(Locale.US, "%02x", value & 0xFF));
            }
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
