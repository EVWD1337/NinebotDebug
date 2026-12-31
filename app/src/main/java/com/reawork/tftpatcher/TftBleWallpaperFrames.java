package com.reawork.tftpatcher;

import java.util.Arrays;

/** NBW1 requests and NBR1 TFT receipts for the dedicated wallpaper service. */
final class TftBleWallpaperFrames {
    private static final byte[] REQUEST_MAGIC = {'N', 'B', 'W', '1'};
    private static final byte[] REPLY_MAGIC = {'N', 'B', 'R', '1'};
    private static final int TOKEN_OFFSET = 4;
    private static final int COMMAND_OFFSET = 8;
    private static final int INDEX_OFFSET = 9;
    private static final int LENGTH_OFFSET = 10;
    private static final int HEADER_SIZE = 11;
    private static final int MAX_PAYLOAD = 128;
    private static final int CONTROL = 0x8A;
    private static final int WALLPAPER_SLOT = 5;
    static final int MIN_MTU = HEADER_SIZE + MAX_PAYLOAD + 3;

    private TftBleWallpaperFrames() { }

    static byte[] request(byte[] token, int command, int index, byte[] payload) {
        if (token.length != Integer.BYTES || payload.length > MAX_PAYLOAD
                || (command & ~255) != 0 || (index & ~255) != 0) {
            throw new IllegalArgumentException("TFT 壁纸请求字段无效。");
        }
        byte[] frame = Arrays.copyOf(REQUEST_MAGIC, HEADER_SIZE + payload.length);
        System.arraycopy(token, 0, frame, TOKEN_OFFSET, token.length);
        frame[COMMAND_OFFSET] = (byte) command;
        frame[INDEX_OFFSET] = (byte) index;
        frame[LENGTH_OFFSET] = (byte) payload.length;
        System.arraycopy(payload, 0, frame, HEADER_SIZE, payload.length);
        return frame;
    }

    static byte[] reply(byte[] frame, byte[] token, int command, int requestIndex, int responseLength) {
        int expectedIndex = command == CONTROL ? WALLPAPER_SLOT : responseLength < 0 ? requestIndex : 0;
        int expectedLength = Math.max(responseLength, 0);
        if (frame == null || frame.length != HEADER_SIZE + expectedLength
                || (frame[COMMAND_OFFSET] & 255) != command
                || (frame[INDEX_OFFSET] & 255) != expectedIndex
                || (frame[LENGTH_OFFSET] & 255) != expectedLength) {
            return null;
        }
        for (int i = 0; i < REPLY_MAGIC.length; i++) {
            if (frame[i] != REPLY_MAGIC[i] || frame[TOKEN_OFFSET + i] != token[i]) return null;
        }
        return Arrays.copyOfRange(frame, HEADER_SIZE, frame.length);
    }
}
