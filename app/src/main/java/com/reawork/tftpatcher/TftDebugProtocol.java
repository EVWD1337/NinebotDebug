package com.reawork.tftpatcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

final class TftDebugProtocol {
    static final int COMMAND = 0x90;
    static final int SNAPSHOT_BYTES = 44;
    private static final byte[] REQUEST_MAGIC = {'N', 'B', 'W', '1'};
    private static final byte[] REPLY_MAGIC = {'N', 'B', 'R', '1'};
    private static final byte[] SNAPSHOT_MAGIC = {'D', 'B', 'G', '1', 1};

    private TftDebugProtocol() { }

    static byte[] request(int token, int index, byte[] payload) {
        if ((index & ~255) != 0 || payload.length > 128) throw new IllegalArgumentException("TFT 调试请求字段无效");
        ByteBuffer frame = ByteBuffer.allocate(11 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        frame.put(REQUEST_MAGIC).putInt(token).put((byte) COMMAND).put((byte) index).put((byte) payload.length).put(payload);
        return frame.array();
    }

    static byte[] enable(int token) { return request(token, 0, new byte[]{'D', 'B', 'G', '1', 'O', 'N'}); }
    static byte[] disable(int token) { return request(token, 0, new byte[]{'D', 'B', 'G', '1', 'O', 'F'}); }
    static byte[] snapshot(int token) { return request(token, 1, new byte[0]); }

    static Snapshot parse(byte[] frame, int expectedToken) {
        if (frame == null || frame.length != 11 + SNAPSHOT_BYTES) return null;
        ByteBuffer data = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN);
        for (byte value : REPLY_MAGIC) if (data.get() != value) return null;
        if (data.getInt() != expectedToken || (data.get() & 255) != COMMAND || (data.get() & 255) != 1
                || (data.get() & 255) != SNAPSHOT_BYTES) return null;
        byte[] body = new byte[SNAPSHOT_BYTES];
        data.get(body);
        for (int i = 0; i < SNAPSHOT_MAGIC.length; i++) if (body[i] != SNAPSHOT_MAGIC[i]) return null;
        ByteBuffer values = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
        Snapshot snapshot = new Snapshot();
        snapshot.active = body[5] != 0;
        snapshot.page = body[6] & 255;
        snapshot.nativePage = body[7] & 255;
        snapshot.selection = body[8] & 255;
        snapshot.queueDepth = body[9] & 255;
        snapshot.speed = values.getShort(10) & 0xffff;
        snapshot.power = values.getShort(12);
        snapshot.voltage = values.getShort(14) & 0xffff;
        snapshot.current = values.getShort(16) & 0xffff;
        snapshot.tick = values.getInt(18) & 0xffffffffL;
        snapshot.sequence = values.getInt(22) & 0xffffffffL;
        int count = Math.min(body[26] & 255, 8);
        snapshot.events = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int event = values.getShort(28 + i * 2) & 0xffff;
            if (event != 0xffff) snapshot.events.add(event);
        }
        return snapshot;
    }

    static final class Snapshot {
        boolean active;
        int page, nativePage, selection, queueDepth;
        int speed, power, voltage, current;
        long tick, sequence;
        List<Integer> events;
    }
}
