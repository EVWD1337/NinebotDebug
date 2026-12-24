package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.CRC32;

public final class Fz160FirmwareSelfTest {
    private static final int DIS_ENCRYPTED_SIZE = 386_120;
    private static final int DIS_HEADER_LENGTH = 1024;
    private static final int DIS_IMAGE_SIZE = 385_092;
    private static final String DIS_STOCK_SHA256 =
            "0119bf56ab65d46d0188e8b554dfb50e27a369e93326cf4f43dd838320483481";
    private static final String DIS_SPEED_SHA256 =
            "28f8547eb0270684c2c4d18653716a18ab739a8355b2d989ef15dac56a7d4ab1";
    private static final int TFT_ENCRYPTED_SIZE = 1_791_280;
    private static final String TFT_SHARED_SHA256 =
            "6610f143cc2c11b0ede7815db923e775f0751aea42653995b7eb063c02583bfa";
    private static final int TFT_PLAINTEXT_SIZE = 1_791_276;
    private static int assertions;

    public static void main(String[] args) throws Exception {
        VehicleModelCatalog.Match match = VehicleModelCatalog.find("26DAB2422J35130");
        require(match != null, "26DA serial matches catalog");
        require("26DA".equals(match.code), "26DA code preserved");
        require("Fz1 60".equals(match.displayName), "Fz1 60 display name");
        require("Fz1 60 (26DA)".equals(VehicleModelCatalog.scanLabel("26DAB2422J35130")),
                "scan label");
        require(VehicleModelCatalog.isKnownSerial("26DAB2422J35130"),
                "15-char 26DA serial known");
        require(VehicleModelCatalog.isKnownSerial("26DAB2422J3513"),
                "14-char 26DA serial known");
        require("Fz1 60 (26DA)".equals(VehicleModelCatalog.scanLabel(" 26dab2422j35130 ")),
                "lowercase serial normalized");

        Path assets = assetsDir(args);
        byte[] stockEnc = checkAsset(assets, "FZ1_60_DIS_0F11_stock.bin",
                DIS_ENCRYPTED_SIZE, DIS_STOCK_SHA256);
        byte[] speedEnc = checkAsset(assets, "FZ1_60_DIS_0F11_speed.bin",
                DIS_ENCRYPTED_SIZE, DIS_SPEED_SHA256);
        byte[] tftStockEnc = checkAsset(assets,
                "TFT_Z019CYX25E8C8297_v341_blueEncrypt.bin",
                TFT_ENCRYPTED_SIZE, TFT_SHARED_SHA256);

        NinebotTea tea = new NinebotTea();
        byte[] stockPlain = tea.decrypt(stockEnc);
        byte[] speedPlain = tea.decrypt(speedEnc);
        verifyRawContainer(stockPlain, 0x0df91823L);
        verifyRawContainer(speedPlain, 0xb8121de2L);
        require(stockPlain.length == speedPlain.length, "stock/speed plaintext lengths match");

        int diffBytes = 0;
        for (int i = 0; i < stockPlain.length; i++) {
            if (stockPlain[i] != speedPlain[i]) {
                diffBytes++;
                boolean inHeaderCrc = i >= 0x10 && i < 0x14;
                boolean inSpeedBranch = i >= DIS_HEADER_LENGTH + 0x94b4
                        && i < DIS_HEADER_LENGTH + 0x94b8;
                boolean inSpeedStore = i >= DIS_HEADER_LENGTH + 0x9580
                        && i < DIS_HEADER_LENGTH + 0x9582;
                boolean inPowerSignal = i >= DIS_HEADER_LENGTH + 0x99a4
                        && i < DIS_HEADER_LENGTH + 0x99a8;
                require(inHeaderCrc || inSpeedBranch || inSpeedStore || inPowerSignal,
                        "unexpected diff at plaintext offset 0x" + Integer.toHexString(i));
            }
        }
        // Header CRC32 4 bytes; speed branch 3; speed store 1; power signal 3.
        require(diffBytes == 11, "speed image differs by 11 bytes");

        requireBytes(stockPlain, DIS_HEADER_LENGTH + 0x94b4,
                new int[]{0x40, 0xf3, 0xe0, 0x80}, "stock speed branch ble.w encoding");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x94b4,
                new int[]{0x00, 0xf0, 0xe0, 0xb8}, "speed branch b.w encoding");
        requireBytes(stockPlain, DIS_HEADER_LENGTH + 0x9580,
                new int[]{0x22, 0x60}, "stock speed clamp store encoding");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x9580,
                new int[]{0x23, 0x60}, "speed actual-speed store encoding");
        requireBytes(stockPlain, DIS_HEADER_LENGTH + 0x99a4,
                new int[]{0x00, 0xf3, 0x60, 0x83},
                "stock signal0 power 400W branch encoding");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x99a4,
                new int[]{0x00, 0xbf, 0x00, 0xbf},
                "speed signal0 power clamp NOP encoding");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x9fdc,
                new int[]{0x69, 0xdd}, "config[4]!=0 site2 preserved");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0xa04c,
                new int[]{0x3f, 0xf7, 0xf4, 0xad}, "config[4]!=0 site3 preserved");
        requireBytes(speedPlain, DIS_HEADER_LENGTH + 0x11c14,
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
        require(payload.contains("Release-24D03VCU_VCU"), "24D03VCU version string");
        require(payload.contains("VCU@NINEBOT@2023"), "IAP submission tag");

        System.out.println("Fz160FirmwareSelfTest PASS (" + assertions + " assertions)");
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
        require("RAW 24D03VCU".equals(magic), "RAW 24D03VCU container tag");
        int imageSize = readIntLE(plain, 0x0c);
        long headerCrc = Integer.toUnsignedLong(readIntLE(plain, 0x10));
        int headerLength = readIntLE(plain, 0x18);
        require(headerLength == DIS_HEADER_LENGTH, "RAW header size 1024");
        require(imageSize == DIS_IMAGE_SIZE, "RAW image size 385092");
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
