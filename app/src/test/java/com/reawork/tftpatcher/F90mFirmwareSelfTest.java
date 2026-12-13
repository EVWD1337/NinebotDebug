package com.reawork.tftpatcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

public final class F90mFirmwareSelfTest {
    private static final String GOLDEN_30A_PLAIN_SHA256 =
            "65e95515de8e2b0342dbb520d3f109f0c1b9d8dafd694caf559b296b98604917";
    private static final String GOLDEN_30A_ENC_SHA256 =
            "b08805a82e4755aa7a863b3f97f934334a6689d01009e1dc63733a07dcd08ad5";
    private static final int GOLDEN_30A_IAP_CRC = 0xFF35D4BB;

    private static final String GOLDEN_35A_PLAIN_SHA256 =
            "5c11573798cbc2e64f62b34d9fffae29f7b7ccaa8d9a3c20ff4db5b55369e87a";
    private static final String GOLDEN_35A_ENC_SHA256 =
            "2bd5232392114b46057738cfa70e7f4ac66fc8fd5b07112af5fa902fce3fd6cb";
    private static final int GOLDEN_35A_IAP_CRC = 0xFF35D197;

    private static final String GOLDEN_28A_PLAIN_SHA256 =
            "22889d35312e08795a5725601ee0252fc62edd3c6ee04ead5b792084c4784d8d";
    private static final String GOLDEN_28A_ENC_SHA256 =
            "39a7b232ce181a389bc358e2f36010c7e879620a5d24a9a84005e6740225cd48";
    private static final int GOLDEN_28A_IAP_CRC = 0xFF367FAE;

    private static final int[][] ALLOWED_SPANS = {
            {0x080030C0 - F90mNitroPatcher.FLASH_BASE, 64},
            {0x08010588 - F90mNitroPatcher.FLASH_BASE, 34},
            {0x080138B2 - F90mNitroPatcher.FLASH_BASE, 4},
            {0x0800F01A - F90mNitroPatcher.FLASH_BASE, 4},
            {0x0800F062 - F90mNitroPatcher.FLASH_BASE, 4},
            {0x0800F2FC - F90mNitroPatcher.FLASH_BASE, 4},
            {0x0800F33A - F90mNitroPatcher.FLASH_BASE, 4},
            {0x0800A4F8 - F90mNitroPatcher.FLASH_BASE, 2},
            {0x0800A4FE - F90mNitroPatcher.FLASH_BASE, 2},
            {0x0800A502 - F90mNitroPatcher.FLASH_BASE, 4},
    };

    private static int assertions;

    public static void main(String[] args) throws Exception {
        String serial14 = "N9DF0000001234";
        String serial15 = "N9DF00000001234";
        VehicleModelCatalog.Match match = VehicleModelCatalog.find(serial14);
        require(match != null, "N9DF serial matches catalog");
        require("N9DF".equals(match.code), "N9DF code preserved");
        require("F90M".equals(match.displayName), "F90M display name");
        require("F90M".equals(VehicleModelCatalog.scanLabel(serial14)), "scan label omits prefix");
        require(VehicleModelCatalog.isKnownSerial(serial14), "14-char N9DF serial known");
        require(VehicleModelCatalog.isKnownSerial(serial15), "15-char N9DF serial known");
        require("****1234".equals(VehicleModelCatalog.visibleDeviceName(serial14)), "mask 14-char serial");
        require("****1234".equals(VehicleModelCatalog.visibleDeviceName(serial15)), "mask 15-char serial");
        require("****".equals(VehicleModelCatalog.visibleDeviceName(" n9df ")), "hide short prefix");
        require(!VehicleModelCatalog.isF90mSerial("N9DX0000000000"), "do not guess unverified prefixes");
        require("Fz3 110 (36DB)".equals(VehicleModelCatalog.scanLabel("36DB0000000000")), "other scan label");
        require("36DB0000000000".equals(VehicleModelCatalog.visibleDeviceName("36DB0000000000")),
                "other device name unchanged");

        Path assets = assetsDir(args);
        byte[] baseEnc = checkAsset(
                assets,
                F90mNitroPatcher.BASE_ASSET,
                F90mNitroPatcher.ENCRYPTED_SIZE,
                F90mNitroPatcher.BASE_ENCRYPTED_SHA256
        );
        NinebotTea tea = new NinebotTea();
        byte[] basePlain = tea.decrypt(baseEnc);
        require(basePlain.length == F90mNitroPatcher.PLAINTEXT_SIZE, "base plaintext length 103684");
        require(
                F90mNitroPatcher.BASE_PLAINTEXT_SHA256.equals(hex(MessageDigest.getInstance("SHA-256").digest(basePlain))),
                "base plaintext SHA-256 matches"
        );

        byte[] original = baseEnc.clone();
        F90mNitroPatcher.Options off = new F90mNitroPatcher.Options(false, 79);
        require(!off.enabled && off.enterRaw == 0 && off.exitRaw == 0, "off ignores slider value");
        require(Arrays.equals(original, F90mNitroPatcher.prepareFirmware(baseEnc, off)), "off is byte-exact");
        require(F90mNitroPatcher.calculateIapCrc(baseEnc) == 0xFF35F855, "speed-only CRC");
        requireThrows(() -> new F90mNitroPatcher.Options(true, 9), "below UI range");
        requireThrows(() -> new F90mNitroPatcher.Options(true, 81), "above UI range");
        require("22.4 A".equals(new F90mNitroPatcher.Options(true, 28).exitLabel()), "no rounding to whole A");

        // Golden V4 30A / 24A
        F90mNitroPatcher.Result res30 = F90mNitroPatcher.patchEncrypted(baseEnc, 3000, 2400);
        require(GOLDEN_30A_PLAIN_SHA256.equals(res30.plaintextSha256), "30A plaintext SHA-256");
        require(GOLDEN_30A_ENC_SHA256.equals(res30.encryptedSha256), "30A encrypted SHA-256");
        require(res30.iapCrc == GOLDEN_30A_IAP_CRC, "30A IAP CRC");
        int flips30 = countDiffsAndAssertSpans(basePlain, res30.plaintext);
        require(flips30 == 117, "30A exact 117 distinct plaintext byte flips across 126B spans");

        // Historical manual 28A / 22A reference. The 80% UI now produces 28A / 22.4A.
        F90mNitroPatcher.Result res28 = F90mNitroPatcher.patchEncrypted(baseEnc, 2800, 2200);
        require(GOLDEN_28A_PLAIN_SHA256.equals(res28.plaintextSha256), "28A plaintext SHA-256");
        require(GOLDEN_28A_ENC_SHA256.equals(res28.encryptedSha256), "28A encrypted SHA-256");
        require(res28.iapCrc == GOLDEN_28A_IAP_CRC, "28A IAP CRC");

        // 35A / 28A must differ from 30A / 24A ONLY at the 4-byte threshold literal (0x080030FC)
        F90mNitroPatcher.Result res35 = F90mNitroPatcher.patchEncrypted(baseEnc, 3500, 2800);
        require(GOLDEN_35A_PLAIN_SHA256.equals(res35.plaintextSha256), "35A plaintext SHA-256");
        require(GOLDEN_35A_ENC_SHA256.equals(res35.encryptedSha256), "35A encrypted SHA-256");
        require(res35.iapCrc == GOLDEN_35A_IAP_CRC, "35A IAP CRC");
        F90mNitroPatcher.Options on = new F90mNitroPatcher.Options(true, F90mNitroPatcher.DEFAULT_ENTER_AMPS);
        require(Arrays.equals(res35.encrypted, F90mNitroPatcher.prepareFirmware(baseEnc, on)), "default on = 35/28");
        require("35 A".equals(on.enterLabel()) && "28 A".equals(on.exitLabel()), "default labels");
        verifyFraming(res35.encrypted);
        require(Arrays.equals(tea.decrypt(res35.encrypted), res35.plaintext), "35A TEA round-trip");
        int delta35vs30 = 0;
        for (int i = 0; i < res30.plaintext.length; i++) {
            if (res30.plaintext[i] != res35.plaintext[i]) {
                delta35vs30++;
                require(i >= 0xFC && i < 0x100, "35A vs 30A diff only at 0x080030FC");
            }
        }
        require(delta35vs30 == 4, "35A vs 30A exact 4-byte threshold diff");
        require(
                Arrays.equals(
                        Arrays.copyOfRange(res35.plaintext, 0xFC, 0x100),
                        new byte[]{(byte) 0xAC, 0x0D, (byte) 0xF0, 0x0A}
                ),
                "3500/2800 LE literal bytes"
        );

        // Every UI option must change only the two threshold literals, with exact 80% exit.
        for (int amps = 10; amps <= 80; amps++) {
            F90mNitroPatcher.Options options = new F90mNitroPatcher.Options(true, amps);
            byte[] actual = tea.decrypt(F90mNitroPatcher.prepareFirmware(baseEnc, options));
            byte[] expected = res35.plaintext.clone();
            java.nio.ByteBuffer.wrap(expected).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .putShort(0xfc, (short) (amps * 100)).putShort(0xfe, (short) (amps * 80));
            require(Arrays.equals(actual, expected), "exact image for " + amps + " A");
        }
        require(Arrays.equals(original, F90mNitroPatcher.prepareFirmware(baseEnc, off)), "on then off restores base");
        requireThrows(() -> F90mNitroPatcher.prepareFirmware(res35.encrypted, off), "reject patched input when off");
        requireThrows(() -> F90mNitroPatcher.prepareFirmware(res35.encrypted, on), "reject double patch");

        // Edge thresholds (including 256 -> contains 0x00 bytes)
        for (int[] pair : new int[][]{{1, 1}, {256, 256}, {8000, 6400}, {32767, 32767}}) {
            F90mNitroPatcher.Result edge = F90mNitroPatcher.patchEncrypted(baseEnc, pair[0], pair[1]);
            require(Arrays.equals(tea.decrypt(edge.encrypted), edge.plaintext), "edge round-trip " + pair[0]);
            countDiffsAndAssertSpans(basePlain, edge.plaintext);
        }

        // Negative input validation
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(baseEnc, 0, 1), "reject enter=0");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(baseEnc, 3000, 0), "reject exit=0");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(baseEnc, 2400, 3000), "reject exit > enter");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(baseEnc, 32768, 2400), "reject enter > 32767");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(baseEnc, -100, -200), "reject negative thresholds");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(new byte[16], 3500, 2800), "reject wrong length");
        byte[] tampered = baseEnc.clone();
        tampered[100] ^= 1;
        requireThrows(() -> F90mNitroPatcher.prepareFirmware(tampered, off), "off verifies base");
        requireThrows(() -> F90mNitroPatcher.prepareFirmware(tampered, on), "on verifies base");
        requireThrows(() -> F90mNitroPatcher.patchEncrypted(tampered, 3500, 2800), "reject tampered baseline");

        System.out.println("F90mFirmwareSelfTest PASS (" + assertions + " assertions)");
    }

    private static void verifyFraming(byte[] firmware) throws Exception {
        // SHA-256 over [one-byte payload length, payload] for each packet, including padding.
        String standard = "1ea2bd98268070f307d8b0fcfefa644213b38a35ef09c616fc238bbcdcd3b21d";
        String fast = "59b873579b0071b66ac9fec011cafa75de9d661b9c3f8cec447a32fff3e18674";
        for (int mtu : new int[]{185, 239, 240, 517}) {
            DisOtaPlan profile = new DisOtaPlan(firmware, mtu, true, null);
            DisOtaPlan serial = new DisOtaPlan(firmware, mtu, false, " n9df0000000000 ");
            DisOtaPlan other = new DisOtaPlan(firmware, mtu, false, "36DB0000000000");
            require(profile.locked && serial.locked && !other.locked, "profile/serial lock");
            require(profile.packetCount() == 811 && serial.packetCount() == 811, "811 packets");
            require(standard.equals(packetDigest(profile)) && standard.equals(packetDigest(serial)),
                    "128B framing, final 8 bytes + 120 zeros, MTU " + mtu);
            require(other.fast == (mtu >= 240), "other profiles keep MTU policy");
            require(other.packetCount() == (mtu >= 240 ? 481 : 811), "other packet count");
            require((mtu >= 240 ? fast : standard).equals(packetDigest(other)), "non-F90M framing");
        }
    }

    private static String packetDigest(DisOtaPlan plan) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (int i = 0; i < plan.packetCount(); i++) {
            byte[] payload = plan.packet(i);
            digest.update((byte) payload.length);
            digest.update(payload);
        }
        return hex(digest.digest());
    }

    private static int countDiffsAndAssertSpans(byte[] basePlain, byte[] patchedPlain) {
        require(basePlain.length == patchedPlain.length, "plaintext length preserved");
        int diffs = 0;
        for (int i = 0; i < basePlain.length; i++) {
            if (basePlain[i] != patchedPlain[i]) {
                diffs++;
                boolean allowed = false;
                for (int[] span : ALLOWED_SPANS) {
                    if (i >= span[0] && i < span[0] + span[1]) {
                        allowed = true;
                        break;
                    }
                }
                require(allowed, "unexpected plaintext diff at 0x" + Integer.toHexString(F90mNitroPatcher.FLASH_BASE + i));
            }
        }
        return diffs;
    }

    private static byte[] checkAsset(Path assets, String name, int expectedSize, String expectedSha256)
            throws Exception {
        Path file = assets.resolve(name);
        require(Files.isRegularFile(file), "asset exists: " + name);
        byte[] firmware = Files.readAllBytes(file);
        require(firmware.length == expectedSize, "asset size " + expectedSize + ": " + name);
        String sha256 = hex(MessageDigest.getInstance("SHA-256").digest(firmware));
        require(expectedSha256.equals(sha256), "asset sha256: " + name);
        return firmware;
    }

    private static Path assetsDir(String[] args) {
        if (args.length > 0) {
            return Path.of(args[0]);
        }
        Path root = Path.of(System.getProperty("user.dir"));
        Path candidate = root.resolve("app/src/main/assets");
        if (Files.isDirectory(candidate)) {
            return candidate;
        }
        candidate = root.resolve("src/main/assets");
        if (Files.isDirectory(candidate)) {
            return candidate;
        }
        throw new IllegalStateException("assets directory not found; run from repo root or app/, or pass its path as args[0]");
    }

    private static String hex(byte[] value) {
        StringBuilder b = new StringBuilder(value.length * 2);
        for (byte x : value) {
            b.append(String.format(Locale.US, "%02x", x & 0xFF));
        }
        return b.toString();
    }

    private static void require(boolean value, String label) {
        assertions++;
        if (!value) {
            throw new AssertionError(label);
        }
    }

    private static void requireThrows(Runnable action, String label) {
        try {
            action.run();
            throw new AssertionError(label);
        } catch (IllegalArgumentException expected) {
            assertions++;
        }
    }
}
