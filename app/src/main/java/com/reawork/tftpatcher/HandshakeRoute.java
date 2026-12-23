package com.reawork.tftpatcher;

/** Selected for one BLE connection only. Does not affect firmware board IDs. */
enum HandshakeRoute {
    STANDARD(0x04), COMPATIBLE(0x09);

    final int board;

    HandshakeRoute(int board) {
        this.board = board;
    }

    static boolean offerChoice(String name) {
        return name != null && name.matches("N9DF[A-Z0-9]{10}");
    }

    byte[] request(int command, byte[] data) {
        byte[] frame = new byte[7 + data.length];
        frame[0] = 0x5A;
        frame[1] = (byte) 0xA5;
        frame[2] = (byte) data.length;
        frame[3] = 0x3E;
        frame[4] = (byte) board;
        frame[5] = (byte) command;
        System.arraycopy(data, 0, frame, 7, data.length);
        return frame;
    }

    boolean matches(byte[] frame, int command) {
        return frame.length >= (command == 0x5B ? 37 : 7)
                && frame[3] == board && frame[5] == command
                && (this == STANDARD || frame[4] == 0x3E);
    }
}
