package com.reawork.tftpatcher;

public final class PBreathProtocolSelfTest {
    public static void main(String[] args) {
        require(PBreathFirmware.ASSET.equals(
                "DIS_v601_v4_Lighting_BLE_v14_Settings_blueEncrypt.bin"),
                "embedded DIS asset name");
        require(PBreathFirmware.SHA256.equals(
                "17aa57aea3f6c1460d5287d249ea969ec3fc9bc8e2cbdb861e5659959077669a"),
                "embedded DIS asset checksum");
        require(PBreathFirmware.SIZE == 392968, "embedded DIS asset size");
        equal("5AA5043E0170F0FF69B4A5", PBreathProtocol.setRequest(255, 105, 180));
        equal("5AA5043E0170F000000000", PBreathProtocol.resetRequest());
        equal("5AA5003E0170F0", PBreathProtocol.readRequest());
        byte[] ack = hex("5AA504013E71F0FF69B4A5");
        require(PBreathProtocol.isReply(ack), "valid response");
        int[] color = PBreathProtocol.readColor(ack);
        require(color[0] == 255 && color[1] == 105 && color[2] == 180, "readback RGB");
        require(PBreathProtocol.replyMatches(ack, 255, 105, 180), "matching ACK");
        require(!PBreathProtocol.replyMatches(ack, 0, 0, 0), "mismatching ACK");
        require(!PBreathProtocol.isReply(hex("5AA5043E0171F0FF69B4A5")), "wrong direction");
        require(!PBreathProtocol.isReply(hex("5AA504013E71F0FF69B400")), "wrong marker");
        require(!PBreathProtocol.isReply(hex("5AA503013E71F0FF69B4")), "wrong length");
        expectRangeError(-1, 0, 0);
        expectRangeError(0, 256, 0);
        System.out.println("PBreathProtocolSelfTest PASS (15 assertions)");
    }

    private static void expectRangeError(int red, int green, int blue) {
        try {
            PBreathProtocol.setRequest(red, green, blue);
            throw new AssertionError("expected channel range rejection");
        } catch (IllegalArgumentException expected) {
            require(expected.getMessage().contains("0 到 255"), "range error message");
        }
    }

    private static void equal(String expected, byte[] actual) {
        StringBuilder value = new StringBuilder();
        for (byte b : actual) {
            value.append(String.format("%02X", b & 0xFF));
        }
        require(expected.equals(value.toString()), expected + " != " + value);
    }

    private static byte[] hex(String text) {
        byte[] result = new byte[text.length() / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(text.substring(i * 2, i * 2 + 2), 16);
        }
        return result;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
