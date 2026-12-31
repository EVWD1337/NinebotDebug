package com.reawork.tftpatcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.Adler32;

/** NBG1 wallpaper format and stock TFT resource-transfer sequence. */
final class TftWallpaperProtocol {
    static final int WIDTH = 120;
    static final int HEIGHT = 145;
    static final int SIZE = 22_184;
    static final int F7_INDEX = 0xF7;
    private static final int CHUNK_SIZE = 128;
    private static final int PALETTE_OFFSET = 12;
    private static final int PIXEL_OFFSET = PALETTE_OFFSET + 512;
    private static final int IMAGE_END = PIXEL_OFFSET + WIDTH * HEIGHT;
    private static final int CONTROL = 0x8A;
    private static final int BEGIN = 0x76;
    private static final int DATA = 0x77;
    private static final int FINISH = 0x78;
    private static final int WALLPAPER_SLOT = 5;
    private static final byte[] MAGIC = {'N', 'B', 'G', '1'};
    private static final byte[] OK = ascii("NBG1OK");
    private static final byte[] WAIT = ascii("NBG1WT");
    private static final int[] DITHER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    interface Transport {
        void progress(String stage, int percent);
        byte[] request(int command, int index, byte[] data, int responseLength) throws Exception;
        void pause(int milliseconds) throws Exception;
    }

    private TftWallpaperProtocol() { }

    static byte[] pack(int[] pixels) {
        if (pixels.length != WIDTH * HEIGHT) {
            throw new IllegalArgumentException("首页背景尺寸无效");
        }
        byte[] image = new byte[SIZE];
        System.arraycopy(MAGIC, 0, image, 0, MAGIC.length);
        put16(image, 4, WIDTH);
        put16(image, 6, HEIGHT);
        for (int index = 0; index < 256; index++) {
            int r = (index >>> 5) * 31 / 7;
            int g = ((index >>> 2) & 7) * 63 / 7;
            int b = (index & 3) * 31 / 3;
            put16(image, PALETTE_OFFSET + index * 2, (r << 11) | (g << 5) | b);
        }
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int offset = y * WIDTH + x;
                int pixel = pixels[offset];
                int dither = DITHER[(y & 3) * 4 + (x & 3)];
                int r = quantize((pixel >>> 16) & 255, 7, dither);
                int g = quantize((pixel >>> 8) & 255, 7, dither);
                int b = quantize(pixel & 255, 3, dither);
                image[PIXEL_OFFSET + offset] = (byte) ((r << 5) | (g << 2) | b);
            }
        }
        Adler32 checksum = new Adler32();
        checksum.update(image, PALETTE_OFFSET, IMAGE_END - PALETTE_OFFSET);
        int value = (int) checksum.getValue();
        put16(image, 8, value);
        put16(image, 10, value >>> 16);
        byte[] footer = ascii("NBG!");
        System.arraycopy(footer, 0, image, SIZE - footer.length, footer.length);
        return image;
    }

    private static int quantize(int channel, int steps, int dither) {
        return (channel * steps * 16 + dither * 255) / (255 * 16);
    }

    static void upload(Transport transport, byte[] image) throws Exception {
        require(image.length == SIZE, "首页背景文件长度无效。");
        transport.progress("检查 TFT 固件", 0);
        try {
            require(Arrays.equals(control(transport, "NBG1?!"), OK), "TFT 版本不匹配。");
        } catch (Exception error) {
            throw new IOException("请先写入配套的 MZMIX2024 背景版 TFT 固件。", error);
        }
        boolean complete = false;
        try {
            waitForReady(transport);
            byte[] begin = new byte[27];
            put16(begin, 0, SIZE);
            begin[4] = 1;
            System.arraycopy(MAGIC, 0, begin, 5, MAGIC.length);
            begin[9] = 1;
            byte[] digest = MessageDigest.getInstance("MD5").digest(image);
            System.arraycopy(digest, 0, begin, 11, digest.length);
            byte[] ready = transport.request(BEGIN, WALLPAPER_SLOT, begin, 11);
            int window = (ready[1] & 255) | ((ready[2] & 255) << 8);
            require(ready[0] == 1 && window >= 1 && window <= 64 && read32(ready, 3) == -1,
                    "TFT 暂未准备好接收背景图。");
            for (int offset = 0, sequence = 0; offset < SIZE; offset += CHUNK_SIZE, sequence++) {
                int end = Math.min(offset + CHUNK_SIZE, SIZE);
                int index = sequence % window;
                byte[] chunk = Arrays.copyOfRange(image, offset, end);
                if (index == window - 1 || end == SIZE) {
                    int received = read32(transport.request(DATA, index, chunk, 4), 0);
                    require(received == sequence, "背景图传输不完整，已停止。");
                    transport.progress("正在发送背景图", 4 + end * 90 / SIZE);
                } else {
                    transport.request(DATA, index, chunk, -1);
                }
                transport.pause(25);
            }
            transport.progress("正在校验背景图", 97);
            transport.request(FINISH, 0, new byte[0], 0);
            require(Arrays.equals(control(transport, "NBG1ON"), OK), "TFT 校验背景图失败。");
            complete = true;
        } finally {
            if (!complete) {
                try {
                    control(transport, "NBG1AB");
                } catch (Exception ignored) {
                    // TFT times out incomplete transfers if the link has already closed.
                }
            }
        }
    }

    private static void waitForReady(Transport transport) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        byte[] reply = control(transport, "NBG1ST");
        while (Arrays.equals(reply, WAIT) && System.nanoTime() < deadline) {
            transport.pause(100);
            reply = control(transport, "NBG1ST");
        }
        require(Arrays.equals(reply, OK), "TFT 暂未准备好换图，请稍后再试。");
    }

    private static byte[] control(Transport transport, String value) throws Exception {
        return transport.request(CONTROL, WALLPAPER_SLOT, ascii(value), 6);
    }

    static byte[] tunnelRequest(int command, int index, byte[] data) {
        if (data == null || data.length > 255 || command < 0 || command > 255 || index < 0 || index > 255) {
            throw new IllegalArgumentException("壁纸隧道请求字段无效");
        }
        byte[] wrapped = new byte[data.length + 4];
        wrapped[0] = 0x57;
        wrapped[1] = (byte) command;
        wrapped[2] = (byte) index;
        wrapped[3] = (byte) data.length;
        System.arraycopy(data, 0, wrapped, 4, data.length);
        return wrapped;
    }

    static byte[] tunnelFrame(int command, int index, byte[] data) {
        byte[] wrapped = tunnelRequest(command, index, data);
        byte[] frame = new byte[wrapped.length + 7];
        frame[0] = 0x5A;
        frame[1] = (byte) 0xA5;
        frame[2] = (byte) wrapped.length;
        frame[3] = 0x3E;
        frame[4] = 1;
        frame[5] = 0x70;
        frame[6] = (byte) F7_INDEX;
        System.arraycopy(wrapped, 0, frame, 7, wrapped.length);
        return frame;
    }

    static boolean isTunnelReply(byte[] frame, int command, int length) {
        if (length < 0 || length > 255) return false;
        int wrappedLength = length + 4;
        int responseIndex = command == CONTROL ? WALLPAPER_SLOT : 0;
        return frame != null && frame.length == 7 + wrappedLength && (frame[2] & 255) == wrappedLength
                && frame[0] == 0x5A && (frame[1] & 255) == 0xA5
                && frame[3] == 1 && frame[4] == 0x3E && (frame[5] & 255) == 0x71 && (frame[6] & 255) == F7_INDEX
                && frame[7] == 0x57 && (frame[8] & 255) == command && (frame[9] & 255) == responseIndex
                && (frame[10] & 255) == length;
    }

    static byte[] unwrapTunnelReply(byte[] frame, int command, int length) {
        if (!isTunnelReply(frame, command, length)) {
            throw new IllegalArgumentException("DIS 壁纸隧道回执无效");
        }
        return Arrays.copyOfRange(frame, 11, frame.length);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    private static void put16(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
    }

    private static int read32(byte[] data, int offset) {
        return (data[offset] & 255) | ((data[offset + 1] & 255) << 8) | ((data[offset + 2] & 255) << 16)
                | (data[offset + 3] << 24);
    }

    private static void require(boolean condition, String message) throws IOException {
        if (!condition) {
            throw new IOException(message);
        }
    }
}
