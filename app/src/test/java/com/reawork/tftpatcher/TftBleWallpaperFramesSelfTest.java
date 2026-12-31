package com.reawork.tftpatcher;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class TftBleWallpaperFramesSelfTest {
    private static final byte[] TOKEN = {(byte) 0xA4, 0x12, 0, (byte) 0xF2};

    public static void main(String[] args) {
        byte[] data = new byte[128];
        data[0] = 0x31;
        data[127] = 0x23;
        byte[] request = TftBleWallpaperFrames.request(TOKEN, 0x77, 12, data);
        check(request.length + 3 == TftBleWallpaperFrames.MIN_MTU);
        check(Arrays.equals(Arrays.copyOf(request, 11), new byte[]{
                'N', 'B', 'W', '1', TOKEN[0], TOKEN[1], TOKEN[2], TOKEN[3], 0x77, 12, (byte) 128
        }));
        check(Arrays.equals(Arrays.copyOfRange(request, 11, request.length), data));
        check(TftBleWallpaperFrames.reply(request, TOKEN, 0x77, 12, -1) == null);

        byte[] receipt = reply(0x77, 12, new byte[0]);
        check(TftBleWallpaperFrames.reply(receipt, TOKEN, 0x77, 12, -1).length == 0);
        check(TftBleWallpaperFrames.reply(receipt, TOKEN, 0x77, 11, -1) == null);
        check(TftBleWallpaperFrames.reply(receipt, TOKEN, 0x77, 12, 4) == null);
        receipt[6] = 8;
        check(TftBleWallpaperFrames.reply(receipt, TOKEN, 0x77, 12, -1) == null);

        byte[] sequence = {0x12, 0, 0, 0};
        byte[] windowAck = reply(0x77, 0, sequence);
        check(Arrays.equals(TftBleWallpaperFrames.reply(windowAck, TOKEN, 0x77, 12, 4), sequence));
        check(TftBleWallpaperFrames.reply(windowAck, TOKEN, 0x76, 5, 4) == null);
        windowAck[10] = 3;
        check(TftBleWallpaperFrames.reply(windowAck, TOKEN, 0x77, 12, 4) == null);

        byte[] begin = new byte[11];
        check(Arrays.equals(TftBleWallpaperFrames.reply(reply(0x76, 0, begin), TOKEN, 0x76, 5, 11), begin));
        check(TftBleWallpaperFrames.reply(reply(0x78, 0, new byte[0]), TOKEN, 0x78, 0, 0).length == 0);
        byte[] capability = "NBG1NO".getBytes(StandardCharsets.US_ASCII);
        check(Arrays.equals(TftBleWallpaperFrames.reply(reply(0x8A, 5, capability), TOKEN, 0x8A, 5, 6), capability));
        check(TftBleWallpaperFrames.reply(reply(0x8A, 0, capability), TOKEN, 0x8A, 5, 6) == null);
        System.out.println("TFT BLE wallpaper frame tests passed.");
    }

    private static byte[] reply(int command, int index, byte[] bytes) {
        byte[] frame = TftBleWallpaperFrames.request(TOKEN, command, index, bytes);
        frame[2] = 'R';
        return frame;
    }

    private static void check(boolean result) {
        if (!result) throw new AssertionError("TFT BLE wallpaper wire format mismatch");
    }
}
