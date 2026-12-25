package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.CRC32;

public final class FzMix2025FirmwareSelfTest {
    private static final int DIS_ENCRYPTED_SIZE = 426_264;
    private static final int DIS_HEADER_LENGTH = 1024;
    private static final int DIS_IMAGE_SIZE = 425_236;
    private static final String DIS_STOCK_SHA256 =
            "d278d3487dace91d2aafc3767dc2a85c7462a5fcb78cbe2235c585945c223960";
    private static final String DIS_SPEED_SHA256 =
            "fa936fa68c8c5959765648d5ef75e9f3145c75e9a6dfba2b9dd63fa8aaf0b2af";
    private static final int TFT_ENCRYPTED_SIZE = 1_791_280;
    private static final String TFT_SHARED_SHA256 =
            "6610f143cc2c11b0ede7815db923e775f0751aea42653995b7eb063c02583bfa";
    private static final int TFT_PLAINTEXT_SIZE = 1_791_276;
    private static int assertions;

    public static void main(String[] args) throws Exception {
        VehicleModelCatalog.Match match = VehicleModelCatalog.find("2TDAB2522J35130");
        require(match != null, "2TDA serial matches catalog");
        require("2TDA".equals(match.code), "2TDA code preserved");
        require("FzMIX 2025".equals(match.displayName), "FzMIX 2025 display name");
        require("FzMIX 2025 (2TDA)".equals(VehicleModelCatalog.scanLabel("2TDAB2522J35130")),
                "scan label");
        require(VehicleModelCatalog.isKnownSerial("2TDAB2522J35130"),
                "15-char 2TDA serial known");
        require(VehicleModelCatalog.isKnownSerial("2TDAB2522J3513"),
                "14-char 2TDA serial known");
        require("FzMIX 2025 (2TDA)".equals(VehicleModelCatalog.scanLabel(" 2tdab2522j35130 ")),
                "lowercase serial normalized");
        require(!VehicleModelCatalog.isF90mSerial("2TDAB2522J35130"),
                "2TDA does not lock F90M 128B OTA framing");

        Path assets = assetsDir(args);
        byte[] stockEnc = checkAsset(assets, "FZMIX_2025_DIS_0D07_stock.bin",
                DIS_ENCRYPTED_SIZE, DIS_STOCK_SHA256);
        byte[] speedEnc = checkAsset(assets, "FZMIX_2025_DIS_0D07_speed.bin",
                DIS_ENCRYPTED_SIZE, DIS_SPEED_SHA256);
        byte[] tftStockEnc = checkAsset(assets,
                "TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin",
                TFT_ENCRYPTED_SIZE, TFT_SHARED_SHA256);

        NinebotTea tea = new NinebotTea();
        byte[] stockPlain = tea.decrypt(stockEnc);
        byte[] speedPlain = tea.decrypt(speedEnc);
        verifyRawContainer(stockPlain, 0x84650051L);
        verifyRawContainer(speedPlain, 0x913a7f4bL);
        require(stockPlain.length == speedPlain.length, "stock/speed plaintext lengths match");

        int diffBytes = 0;
        for (int i = 0; i < stockPlain.length; i++) {
            if (stockPlain[i] != speedPlain[i]) {
                diffBytes++;
                boolean inHeaderCrc = i >= 0x10 && i < 0x14;
                boolean inSpeedBranch = i >= DIS_HEADER_LENGTH + 0x4714
                        && i < DIS_HEADER_LENGTH + 0x4718;
                boolean inSpeedStore = i == DIS_HEADER_LENGTH + 0x47e6;
                require(inHeaderCrc || inSpeedBranch || inSpeedStore,
                        "unexpected diff at plaintext offset 0x" + Integer.toHexString(i));
            }
        }
        // Header CRC32 4 bytes; speed branch 3 bytes (40 f3 df 80 -> 00 f0 df b8);
        // speed store 1 byte (22 60 -> 23 60).
        require(diffBytes == 8, "speed image differs by strictly 8 plaintext bytes");

        requireBytes(stockPlain, DIS_HEADER_LENGTH + 0x470e,
                new int[]{0x46, 0xf2, 0x8f, 0x53, 0x98, 0x42, 0x40, 0xf3, 0xdf, 0x80},
                "stock 25.999 km/h compare and ble.w encoding");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x470e,
                new int[]{0x46, 0xf2, 0x8f, 0x53, 0x98, 0x42, 0x00, 0xf0, 0xdf, 0xb8},
                "speed 25.999 km/h compare and b.w encoding");
        requireBytes(stockPlain, DIS_HEADER_LENGTH + 0x47e6,
                new int[]{0x22, 0x60}, "stock config[4]!=0 speed clamp store");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x47e6,
                new int[]{0x23, 0x60}, "speed config[4]!=0 actual-speed store");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x4eee,
                new int[]{0x46, 0xf2, 0x0b, 0x23, 0x98, 0x42, 0x40, 0xf3, 0x37, 0x81},
                "25.099 km/h external signal path preserved");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x4bd6,
                new int[]{0x24, 0xea, 0xe4, 0x74},
                "signal 0x00 power path preserved (no 400W clamp)");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0xc734,
                new int[]{0xb2, 0xf5, 0xc8, 0x7f, 0x02, 0xdd,
                        0x4f, 0xf4, 0xc8, 0x73, 0x01, 0x93},
                "register 0xbd power clamp preserved");

        byte[] tftStockPlain = tea.decrypt(tftStockEnc);
        require(tftStockPlain.length == TFT_PLAINTEXT_SIZE, "TFT stock plaintext size");
        require("RAW4TFT\0".equals(new String(tftStockPlain, 0, 8,
                StandardCharsets.US_ASCII)), "TFT stock magic");
        require(tftStockPlain[0x0c] == 0x2c && tftStockPlain[0x0d] == 0x51
                && tftStockPlain[0x0e] == 0x1b && tftStockPlain[0x0f] == 0x00,
                "TFT image size 1790252");

        String payload = new String(stockPlain, DIS_HEADER_LENGTH,
                stockPlain.length - DIS_HEADER_LENGTH, StandardCharsets.ISO_8859_1);
        require(payload.contains("Release-FzMix_VCU"), "FzMix_VCU version string");
        require(payload.contains("VCU@NINEBOT@2023"), "IAP submission tag");
        require(payload.contains("2TDA\0\0"), "2TDA car_type entry");

        System.out.println("FzMix2025FirmwareSelfTest PASS (" + assertions + " assertions)");
    }

    private static void requireBytes(byte[] data, int offset, int[] expected, String label) {
        for (int i = 0; i < expected.length; i++) {
            require((data[offset + i] & 0xFF) == expected[i],
                    label + " byte " + i + " at 0x" + Integer.toHexString(offset + i));
        }
    }

    private static void verifyRawContainer(byte[] plain, long expectedCrc) {
        require(plain.length >= 0x20, "RAW header length");
        String magic = new String(plain, 0, 12, StandardCharsets.US_ASCII);
        require("RAW FZMIXVCU".equals(magic), "RAW FZMIXVCU container tag");
        int imageSize = readIntLE(plain, 0x0c);
        long headerCrc = Integer.toUnsignedLong(readIntLE(plain, 0x10));
        int headerLength = readIntLE(plain, 0x18);
        require(headerLength == DIS_HEADER_LENGTH, "RAW header size 1024");
        require(imageSize == DIS_IMAGE_SIZE, "RAW image size 425236");
        require(headerLength + imageSize == plain.length, "RAW image fills container");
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
        throw new IllegalStateException(
                "assets directory not found; run from repo root or app/, or pass its path as args[0]");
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
