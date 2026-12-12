package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.CRC32;

public final class Fz3110FirmwareSelfTest {
    private static final int DIS_ENCRYPTED_SIZE = 412_776;
    private static final int DIS_HEADER_LENGTH = 1024;
    private static final int DIS_IMAGE_SIZE = 411_744;
    private static final String STOCK_SHA256 =
            "6517df9504977b51fd071415f57978ce337fef766abdae7f0cdf4d25277c25d4";
    private static final String SPEED_SHA256 =
            "50e9ca9994b63bfc79838fe1b64b61970be5cf5f5dddf9264849f0616ccc720e";
    private static final int TFT_ENCRYPTED_SIZE = 4_019_008;
    private static final String SHARED_TFT_SHA256 =
            "3b5a729d2f7977b278bd0588fa9f93934cd593255ccc00df68ff369f127c4034";
    private static int assertions;

    public static void main(String[] args) throws Exception {
        VehicleModelCatalog.Match match = VehicleModelCatalog.find("36DBB2422J35130");
        require(match != null, "36DB serial matches catalog");
        require("36DB".equals(match.code), "36DB code preserved");
        require("Fz3 110".equals(match.displayName), "Fz3 110 display name");
        require("Fz3 110 (36DB)".equals(VehicleModelCatalog.scanLabel("36DBB2422J35130")), "scan label");
        require(VehicleModelCatalog.isKnownSerial("36DBB2422J35130"), "15-char 36DB serial known");
        require(VehicleModelCatalog.isKnownSerial("36DBB2422J3513"), "14-char 36DB serial known");

        Path assets = assetsDir(args);
        byte[] stockEnc = checkAsset(assets, "FZ3_110_DIS_v14_1_11_stock.bin",
                DIS_ENCRYPTED_SIZE, STOCK_SHA256);
        byte[] speedEnc = checkAsset(assets, "FZ3_110_DIS_v14_1_11_speed.bin",
                DIS_ENCRYPTED_SIZE, SPEED_SHA256);
        checkAsset(assets, "MZ3_30_TFT_v607_stock.bin",
                TFT_ENCRYPTED_SIZE, SHARED_TFT_SHA256);

        NinebotTea tea = new NinebotTea();
        byte[] stockPlain = tea.decrypt(stockEnc);
        byte[] speedPlain = tea.decrypt(speedEnc);
        require(stockPlain.length == speedPlain.length, "decrypted lengths match");
        verifyRawContainer(stockPlain, 0x7b4f1eb2L);
        verifyRawContainer(speedPlain, 0xd3c6bb5bL);

        int diffBytes = 0;
        for (int i = 0; i < stockPlain.length; i++) {
            if (stockPlain[i] != speedPlain[i]) {
                diffBytes++;
                boolean inHeaderCrc = i >= 0x10 && i < 0x14;
                boolean inSite1 = i >= DIS_HEADER_LENGTH + 0x023556
                        && i < DIS_HEADER_LENGTH + 0x02355A;
                boolean inSite2 = i == DIS_HEADER_LENGTH + 0x023649;
                require(inHeaderCrc || inSite1 || inSite2,
                        "unexpected diff at plaintext offset 0x" + Integer.toHexString(i));
            }
        }
        // Header CRC32 differs in 4 bytes; code patch differs in 3 bytes at site1
        // (40 f3 84 80 -> 00 f0 84 b8) and 1 byte at site2 (14 dd -> 14 e0).
        require(diffBytes == 8, "speed image differs by 4 CRC bytes + 4 branch patch bytes");

        System.out.println("Fz3110FirmwareSelfTest PASS (" + assertions + " assertions)");
    }

    private static void verifyRawContainer(byte[] plain, long expectedCrc) {
        require(plain.length >= 0x20, "RAW header length");
        String magicAndTag = new String(plain, 0, 9, StandardCharsets.US_ASCII);
        require("RAW 24X03".equals(magicAndTag), "RAW 24X03 container tag");
        int imageSize = readIntLE(plain, 0x0c);
        long headerCrc = Integer.toUnsignedLong(readIntLE(plain, 0x10));
        int headerLength = readIntLE(plain, 0x18);
        require(headerLength == DIS_HEADER_LENGTH, "RAW header size 1024");
        require(imageSize == DIS_IMAGE_SIZE, "RAW image size 411744");
        require(headerLength + imageSize <= plain.length, "RAW image fits container");
        require(headerCrc == expectedCrc, "expected header CRC32");

        CRC32 crc32 = new CRC32();
        crc32.update(plain, headerLength, imageSize);
        require(crc32.getValue() == headerCrc, "computed image CRC32 matches header");
    }

    private static int readIntLE(byte[] data, int offset) {
        return ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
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
            b.append(String.format(Locale.US, "%02x", x & 255));
        }
        return b.toString();
    }

    private static void require(boolean value, String label) {
        assertions++;
        if (!value) {
            throw new AssertionError(label);
        }
    }
}
