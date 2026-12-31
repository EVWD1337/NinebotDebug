package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;

public final class MzMixPowerPanelFirmwareSelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        Path assets = args.length > 0
                ? Path.of(args[0])
                : Path.of("app/src/main/assets");
        byte[] encrypted = Files.readAllBytes(assets.resolve(MzMixPowerPanelFirmware.ASSET));
        require(encrypted.length == MzMixPowerPanelFirmware.SIZE, "encrypted asset size");
        require(MzMixPowerPanelFirmware.SHA256.equals(hex(
                MessageDigest.getInstance("SHA-256").digest(encrypted))),
                "encrypted asset SHA-256");

        byte[] plain = new NinebotTea().decrypt(encrypted);
        require(plain.length == MzMixPowerPanelFirmware.PLAIN_SIZE, "decrypted asset size");
        require(MzMixPowerPanelFirmware.PLAIN_SHA256.equals(hex(
                MessageDigest.getInstance("SHA-256").digest(plain))),
                "decrypted image SHA-256");
        require("RAW4TFT\0".equals(new String(plain, 0, 8, StandardCharsets.US_ASCII)),
                "TFT container header");

        int imageSize = readIntLE(plain, 0x0c);
        int headerSize = readIntLE(plain, 0x18);
        require(headerSize == 1024, "TFT header size");
        require(imageSize == MzMixPowerPanelFirmware.PLAIN_SIZE - 1024, "TFT image size");
        require(headerSize + imageSize == plain.length, "TFT payload length");
        System.out.println("MzMixPowerPanelFirmwareSelfTest PASS (" + assertions + " assertions)");
    }

    private static int readIntLE(byte[] value, int offset) {
        return ByteBuffer.wrap(value, offset, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static String hex(byte[] value) {
        StringBuilder result = new StringBuilder(value.length * 2);
        for (byte item : value) {
            result.append(String.format(Locale.US, "%02x", item & 0xff));
        }
        return result.toString();
    }

    private static void require(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
