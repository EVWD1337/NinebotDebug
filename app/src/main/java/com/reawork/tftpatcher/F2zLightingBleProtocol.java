package com.reawork.tftpatcher;

import java.util.Locale;

/**
 * BLE cmd=0x70 / ack=0x71 protocol for F2z 110 lighting firmware (supports all 6 modes 0..5,
 * F1 P+Ride live colors, F5 Nitro live colors & peak clear, and F8 extended status & triggers).
 */
final class F2zLightingBleProtocol {
    static final int BOARD_ID = 0x01;
    static final int BT_ID = 0x3E;
    static final int CMD_REQ = 0x70;
    static final int CMD_ACK = 0x71;
    static final int IDX_F1 = 0xF1;
    static final int IDX_F5 = 0xF5;
    static final int IDX_F8 = 0xF8;
    static final int MARKER = 0xA5;

    private F2zLightingBleProtocol() { }

    static final class F1Snapshot {
        final F2zLightingConfig.Zone park;
        final F2zLightingConfig.Zone ride;

        F1Snapshot(F2zLightingConfig.Zone park, F2zLightingConfig.Zone ride) {
            this.park = park;
            this.ride = ride;
        }
    }

    static final class F5Snapshot {
        final boolean enabled;
        final int peakPercent;
        final F2zLightingConfig.Zone nitro;
        final int flags;
        final int raw;
        final int peak;
        final int livePercent;
        final long tick;

        F5Snapshot(boolean enabled, int peakPercent, F2zLightingConfig.Zone nitro,
                   int flags, int raw, int peak, int livePercent, long tick) {
            this.enabled = enabled;
            this.peakPercent = peakPercent;
            this.nitro = nitro;
            this.flags = flags;
            this.raw = raw;
            this.peak = peak;
            this.livePercent = livePercent;
            this.tick = tick;
        }
    }

    static final class F8Snapshot {
        final int nitroSource;
        final int customTriggerType;
        final int powerKwWatts;
        final int throttlePercent;
        final boolean followHeadlightDim;
        final int parkBreathShift;
        final int rideBreathShift;
        final int nitroBreathShift;
        final int stockColorId;
        final int stockMode;
        final int activeZone;
        final int statusFlags;
        final int liveThrottlePct;
        final int headlightDim;
        final int liveWatts;
        final int liveSpeedTenthKmh;
        final boolean nitroActive;

        F8Snapshot(int nitroSource, int customTriggerType, int powerKwWatts, int throttlePercent,
                   boolean followHeadlightDim, int parkBreathShift, int rideBreathShift, int nitroBreathShift,
                   int stockColorId, int stockMode, int activeZone, int statusFlags,
                   int liveThrottlePct, int headlightDim, int liveWatts, int liveSpeedTenthKmh,
                   boolean nitroActive) {
            this.nitroSource = nitroSource;
            this.customTriggerType = customTriggerType;
            this.powerKwWatts = powerKwWatts;
            this.throttlePercent = throttlePercent;
            this.followHeadlightDim = followHeadlightDim;
            this.parkBreathShift = parkBreathShift;
            this.rideBreathShift = rideBreathShift;
            this.nitroBreathShift = nitroBreathShift;
            this.stockColorId = stockColorId;
            this.stockMode = stockMode;
            this.activeZone = activeZone;
            this.statusFlags = statusFlags;
            this.liveThrottlePct = liveThrottlePct;
            this.headlightDim = headlightDim;
            this.liveWatts = liveWatts;
            this.liveSpeedTenthKmh = liveSpeedTenthKmh;
            this.nitroActive = nitroActive;
        }

        String telemetrySummary() {
            String[] zoneNames = {"原厂直通", "P档/低速", "正常行车", "高功率/氮气", "原厂安全色保护"};
            String zn = (activeZone >= 0 && activeZone < zoneNames.length) ? zoneNames[activeZone] : ("#" + activeZone);
            return String.format(
                    Locale.US,
                    "当前生效：%s%s\n实时功率：%d W · 车速：%.1f km/h · 油门：%d%%\n原厂色阶：%d (mode=%d) · 夜间亮度倍率：%d%%",
                    zn, nitroActive ? " [氮气触发中]" : "",
                    liveWatts, liveSpeedTenthKmh / 10.0, liveThrottlePct,
                    stockColorId, stockMode, headlightDim
            );
        }
    }

    /* ---------------- F1 (6-mode P-gear + Riding) ---------------- */
    static byte[] f1ReadRequest() { return frame(IDX_F1, new byte[0]); }
    static byte[] f1ResetRequest() { return frame(IDX_F1, new byte[16]); }
    static byte[] f1SetRequest(F2zLightingConfig.Zone park, F2zLightingConfig.Zone ride) {
        return frame(IDX_F1, new byte[]{
                4, (byte) park.packModeHz(),
                (byte) park.red1(), (byte) park.green1(), (byte) park.blue1(),
                (byte) park.red2(), (byte) park.green2(), (byte) park.blue2(),
                (byte) ride.packModeHz(),
                (byte) ride.red1(), (byte) ride.green1(), (byte) ride.blue1(),
                (byte) ride.red2(), (byte) ride.green2(), (byte) ride.blue2(),
                (byte) MARKER
        });
    }

    static boolean isF1Reply(byte[] f) {
        return f != null && f.length == 23
                && isAckHeader(f, 16, IDX_F1)
                && (f[7] & 255) == 4
                && isPackedValid6(f[8] & 255) && isPackedValid6(f[15] & 255)
                && (f[22] & 255) == MARKER;
    }

    static F1Snapshot parseF1Reply(byte[] f, int parkShift, int rideShift) {
        if (!isF1Reply(f)) throw new IllegalArgumentException("F1 灯效应答格式无效");
        F2zLightingConfig.Zone park = new F2zLightingConfig.Zone(
                (f[8] & 7), ((f[8] & 0x78) >>> 3) + 1, parkShift,
                rgb(f[9], f[10], f[11]), rgb(f[12], f[13], f[14]));
        F2zLightingConfig.Zone ride = new F2zLightingConfig.Zone(
                (f[15] & 7), ((f[15] & 0x78) >>> 3) + 1, rideShift,
                rgb(f[16], f[17], f[18]), rgb(f[19], f[20], f[21]));
        return new F1Snapshot(park, ride);
    }

    /* ---------------- F5 (6-mode Nitro + Peak %) ---------------- */
    static byte[] f5ReadRequest() { return frame(IDX_F5, new byte[0]); }
    static byte[] f5ClearPeakRequest() { return frame(IDX_F5, new byte[8]); }
    static byte[] f5SetRequest(boolean enabled, int peakPercent, F2zLightingConfig.Zone nitro) {
        return frame(IDX_F5, new byte[]{
                3, (byte) (enabled ? 1 : 0), (byte) F2zLightingConfig.clamp(peakPercent, 0, 100),
                (byte) nitro.packModeHz(),
                (byte) nitro.red1(), (byte) nitro.green1(), (byte) nitro.blue1(),
                (byte) nitro.red2(), (byte) nitro.green2(), (byte) nitro.blue2(),
                (byte) MARKER
        });
    }

    static boolean isF5Reply(byte[] f) {
        return f != null && f.length == 28
                && isAckHeader(f, 21, IDX_F5)
                && (f[7] & 255) == 3
                && (f[8] & 255) <= 1 && (f[9] & 255) <= 100
                && isPackedValid6(f[10] & 255)
                && (f[27] & 255) == MARKER;
    }

    static F5Snapshot parseF5Reply(byte[] f, int nitroShift) {
        if (!isF5Reply(f)) throw new IllegalArgumentException("F5 功率峰值应答格式无效");
        F2zLightingConfig.Zone nitro = new F2zLightingConfig.Zone(
                (f[10] & 7), ((f[10] & 0x78) >>> 3) + 1, nitroShift,
                rgb(f[11], f[12], f[13]), rgb(f[14], f[15], f[16]));
        int flags = f[17] & 255;
        int raw = signed16(f, 18);
        int peak = unsigned16(f, 20);
        int pct = f[22] & 255;
        long tick = uint32(f, 23);
        return new F5Snapshot((f[8] & 255) == 1, f[9] & 255, nitro, flags, raw, peak, pct, tick);
    }

    /* ---------------- F8 (Extended F2z triggers + breath shifts + live status) ---------------- */
    static byte[] f8ReadRequest() { return frame(IDX_F8, new byte[0]); }
    static byte[] f8SetRequest(F2zLightingConfig cfg) {
        cfg.sanitize();
        return frame(IDX_F8, new byte[]{
                1,
                (byte) cfg.nitroSource,
                (byte) cfg.customTriggerType,
                (byte) (cfg.powerKwWatts & 0xFF),
                (byte) ((cfg.powerKwWatts >>> 8) & 0xFF),
                (byte) cfg.throttlePercent,
                (byte) (cfg.followHeadlightDim ? 1 : 0),
                (byte) cfg.park.breathShift,
                (byte) cfg.ride.breathShift,
                (byte) cfg.nitro.breathShift,
                (byte) MARKER
        });
    }

    static boolean isF8Reply(byte[] f) {
        return f != null && f.length == 29
                && isAckHeader(f, 22, IDX_F8)
                && (f[7] & 255) == 1
                && (f[8] & 255) <= 4
                && (f[9] & 255) <= 2
                && (f[28] & 255) == MARKER;
    }

    static F8Snapshot parseF8Reply(byte[] f) {
        if (!isF8Reply(f)) throw new IllegalArgumentException("F8 扩展灯效应答格式无效");
        return new F8Snapshot(
                f[8] & 255,
                f[9] & 255,
                unsigned16(f, 10),
                f[12] & 255,
                (f[13] & 255) != 0,
                F2zLightingConfig.clamp(f[14] & 255, 1, 5),
                F2zLightingConfig.clamp(f[15] & 255, 1, 5),
                F2zLightingConfig.clamp(f[16] & 255, 1, 5),
                f[17] & 255,
                f[18] & 255,
                f[19] & 255,
                f[20] & 255,
                f[21] & 255,
                f[22] & 255,
                signed16(f, 23),
                unsigned16(f, 25),
                (f[27] & 255) != 0
        );
    }

    private static boolean isAckHeader(byte[] f, int expectedLen, int index) {
        return (f[0] & 255) == 0x5A && (f[1] & 255) == 0xA5
                && (f[2] & 255) == expectedLen
                && (f[3] & 255) == BOARD_ID && (f[4] & 255) == BT_ID
                && (f[5] & 255) == CMD_ACK && (f[6] & 255) == index;
    }

    private static boolean isPackedValid6(int packed) {
        int mode = packed & 7;
        int hz = ((packed >>> 3) & 15) + 1;
        return (packed & 0x80) == 0 && mode <= 5 && hz >= 1 && hz <= 10;
    }

    private static byte[] frame(int index, byte[] payload) {
        byte[] out = new byte[7 + payload.length];
        out[0] = 0x5A;
        out[1] = (byte) 0xA5;
        out[2] = (byte) payload.length;
        out[3] = (byte) BT_ID;
        out[4] = (byte) BOARD_ID;
        out[5] = (byte) CMD_REQ;
        out[6] = (byte) index;
        System.arraycopy(payload, 0, out, 7, payload.length);
        return out;
    }

    private static int rgb(byte r, byte g, byte b) {
        return 0xFF000000 | ((r & 255) << 16) | ((g & 255) << 8) | (b & 255);
    }

    private static int unsigned16(byte[] v, int o) {
        return (v[o] & 255) | ((v[o + 1] & 255) << 8);
    }

    private static int signed16(byte[] v, int o) {
        return (short) unsigned16(v, o);
    }

    private static long uint32(byte[] v, int o) {
        return (v[o] & 255L) | ((v[o + 1] & 255L) << 8)
                | ((v[o + 2] & 255L) << 16) | ((v[o + 3] & 255L) << 24);
    }
}
