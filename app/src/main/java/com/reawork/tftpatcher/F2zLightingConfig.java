package com.reawork.tftpatcher;

import java.util.Locale;

/**
 * Full configuration model for F2Z 110/90 DIS v865 (3.5.5, RAW F2ZVCU) ambient RGB lighting
 * and optional 25 km/h dashboard speedometer display-cap unlock (matching F2Z_DIS_v865_25.bin).
 * Pure static Flash configuration (zero BLE RX hook).
 */
final class F2zLightingConfig {
    static final int MODE_SOLID = 0;
    static final int MODE_STROBE = 1;
    static final int MODE_BREATH = 2;
    static final int MODE_DUAL_ALT = 3;
    static final int MODE_RAINBOW = 4;
    static final int MODE_DUAL_BREATH = 5;

    static final String[] MODE_LABELS = {"常亮", "爆闪", "呼吸", "双色交替", "彩虹", "双色呼吸"};
    static final String[] RIDE_MODE_LABELS = {"原厂功率变色", "爆闪", "呼吸", "双色交替", "彩虹", "双色呼吸"};

    static final int[] BREATH_SHIFTS = {1, 2, 3, 4, 5};
    static final String[] BREATH_LABELS = {"约 0.5 秒", "约 1 秒", "约 2 秒", "约 4 秒", "约 8 秒"};

    static final int SOURCE_OFF = 0;
    static final int SOURCE_STOCK_RECOLOR = 1;
    static final int SOURCE_STOCK_PLUS_CUSTOM = 2;
    static final int SOURCE_CUSTOM_ONLY = 3;
    static final int SOURCE_STOCK_ORIG_PRIORITY = 4;
    static final String[] SOURCE_LABELS = {
            "关闭氮气自定义",
            "原厂触发仅换色",
            "原厂优先＋自定义兜底",
            "仅自定义触发",
            "原厂氮气原样优先（默认）"
    };

    static final int TRIGGER_FIXED_KW = 0;
    static final int TRIGGER_PEAK_PCT = 1;
    static final int TRIGGER_THROTTLE_PCT = 2;
    static final String[] TRIGGER_LABELS = {
            "固定千瓦触发 (kW)",
            "24MZ 峰值百分比 (%)",
            "油门开度触发 (%)"
    };

    static final int[] CONFIRM_DELAY_OPTIONS = {0, 50, 100, 200, 300, 500};
    static final int[] EXIT_DELAY_OPTIONS = {0, 100, 250, 500, 1000};

    static final class Zone {
        int mode;        // 0..5
        int freqHz;      // 1..10 (for Strobe & Dual Alternating)
        int breathShift; // 1..5  (0.5s, 1s, 2s, 4s, 8s)
        int primaryRgb;  // 0xFFRRGGBB
        int secondRgb;   // 0xFFRRGGBB

        Zone(int mode, int freqHz, int breathShift, int primaryRgb, int secondRgb) {
            this.mode = clamp(mode, 0, 5);
            this.freqHz = clamp(freqHz, 1, 10);
            this.breathShift = clamp(breathShift, 1, 5);
            this.primaryRgb = 0xFF000000 | (primaryRgb & 0x00FFFFFF);
            this.secondRgb = 0xFF000000 | (secondRgb & 0x00FFFFFF);
        }

        Zone copy() {
            return new Zone(mode, freqHz, breathShift, primaryRgb, secondRgb);
        }

        int packWord0() {
            int m = clamp(mode, 0, 5);
            int f = clamp(freqHz, 1, 10) - 1;
            return (f << 27) | (m << 24) | (primaryRgb & 0x00FFFFFF);
        }

        int packWord1() {
            int s = clamp(breathShift, 1, 5);
            return (s << 24) | (secondRgb & 0x00FFFFFF);
        }

        static Zone fromWords(int word0, int word1) {
            int m = (word0 >>> 24) & 7;
            int f = ((word0 >>> 27) & 0x1F) + 1;
            int s = (word1 >>> 24) & 0xFF;
            return new Zone(m, f, s, word0 & 0x00FFFFFF, word1 & 0x00FFFFFF);
        }

        int red1()   { return (primaryRgb >>> 16) & 0xFF; }
        int green1() { return (primaryRgb >>> 8) & 0xFF; }
        int blue1()  { return primaryRgb & 0xFF; }
        int red2()   { return (secondRgb >>> 16) & 0xFF; }
        int green2() { return (secondRgb >>> 8) & 0xFF; }
        int blue2()  { return secondRgb & 0xFF; }
    }

    Zone park;
    Zone ride;
    Zone nitro;
    int nitroSource;        // 0..4
    int customTriggerType;  // 0..2
    int powerKwWatts;       // 100..30000 (0.1..30.0 kW)
    int peakPercent;        // 0..100
    int throttlePercent;    // 1..100
    int minSpeedMkmh;       // 0..99900 (0 = unlimited, 100 = 0.1 km/h)
    int confirmDelayMs;     // 0..500
    int exitDelayMs;        // 0..1000
    boolean followHeadlightDim; // true = follow stock 50% night dim ([0x20000ACC])
    boolean unlockSpeedDisplay25; // true = NOP 0x275A4 (remove 25 km/h speedometer display clamp)
    int bootDelayMs;        // default 5000

    static F2zLightingConfig defaults() {
        F2zLightingConfig cfg = new F2zLightingConfig();
        cfg.park = new Zone(MODE_BREATH, 4, 3, 0xFFFF69B4, 0xFF00D7FF);
        cfg.ride = new Zone(MODE_DUAL_BREATH, 4, 3, 0xFF87CEFA, 0xFFFF4FD8);
        cfg.nitro = new Zone(MODE_STROBE, 4, 3, 0xFFFF69B4, 0xFF00D7FF);
        cfg.nitroSource = SOURCE_STOCK_ORIG_PRIORITY;
        cfg.customTriggerType = TRIGGER_FIXED_KW;
        cfg.powerKwWatts = 2000;
        cfg.peakPercent = 50;
        cfg.throttlePercent = 60;
        cfg.minSpeedMkmh = 0;
        cfg.confirmDelayMs = 100;
        cfg.exitDelayMs = 250;
        cfg.followHeadlightDim = true;
        cfg.unlockSpeedDisplay25 = true;
        cfg.bootDelayMs = 5000;
        return cfg;
    }

    F2zLightingConfig copy() {
        F2zLightingConfig c = new F2zLightingConfig();
        c.park = park.copy();
        c.ride = ride.copy();
        c.nitro = nitro.copy();
        c.nitroSource = nitroSource;
        c.customTriggerType = customTriggerType;
        c.powerKwWatts = powerKwWatts;
        c.peakPercent = peakPercent;
        c.throttlePercent = throttlePercent;
        c.minSpeedMkmh = minSpeedMkmh;
        c.confirmDelayMs = confirmDelayMs;
        c.exitDelayMs = exitDelayMs;
        c.followHeadlightDim = followHeadlightDim;
        c.unlockSpeedDisplay25 = unlockSpeedDisplay25;
        c.bootDelayMs = bootDelayMs;
        return c;
    }

    void sanitize() {
        park = new Zone(park.mode, park.freqHz, park.breathShift, park.primaryRgb, park.secondRgb);
        ride = new Zone(ride.mode, ride.freqHz, ride.breathShift, ride.primaryRgb, ride.secondRgb);
        nitro = new Zone(nitro.mode, nitro.freqHz, nitro.breathShift, nitro.primaryRgb, nitro.secondRgb);
        nitroSource = clamp(nitroSource, 0, 4);
        customTriggerType = clamp(customTriggerType, 0, 2);
        powerKwWatts = clamp(powerKwWatts, 100, 30000);
        peakPercent = clamp(peakPercent, 0, 100);
        throttlePercent = clamp(throttlePercent, 1, 100);
        minSpeedMkmh = clamp(minSpeedMkmh, 0, 99900);
        confirmDelayMs = clamp(confirmDelayMs, 0, 5000);
        exitDelayMs = clamp(exitDelayMs, 0, 5000);
        bootDelayMs = clamp(bootDelayMs, 0, 15000);
    }

    String summaryText() {
        return summaryText(F2zLightingFirmwareBuilder.SPEC_F2Z_110);
    }

    String summaryText(F2zLightingFirmwareBuilder.ModelSpec spec) {
        sanitize();
        String trigDesc;
        if (nitroSource == SOURCE_OFF || nitroSource == SOURCE_STOCK_ORIG_PRIORITY
                || nitroSource == SOURCE_STOCK_RECOLOR) {
            trigDesc = SOURCE_LABELS[nitroSource];
        } else {
            String method = customTriggerType == TRIGGER_FIXED_KW
                    ? String.format(Locale.US, "固定 %.1f kW", powerKwWatts / 1000.0)
                    : customTriggerType == TRIGGER_PEAK_PCT
                    ? ("峰值 " + peakPercent + "%")
                    : ("油门 " + throttlePercent + "%");
            trigDesc = SOURCE_LABELS[nitroSource] + " · " + method;
        }
        String minSpd = minSpeedMkmh == 0
                ? "不限速" : String.format(Locale.US, "≥%.1f km/h", minSpeedMkmh / 1000.0);
        String spdDesc = !spec.hasSpeedPatch()
                ? "沿用原厂（本机型无单独解 25 显补丁）"
                : (unlockSpeedDisplay25 ? "已解除 25 km/h 表显上限（不改电机限速）" : "保留原厂 25 km/h 表显上限");
        String warnLine = spec.verifiedOnVehicle
                ? ""
                : "⚠ 【未经实车测试 · 请慎用】仅通过离线仿真，请确认车型一致！\n";
        return warnLine + String.format(
                Locale.US,
                "车型：%s (%s)  |  P档：%s #%06X  |  行车：%s #%06X\n氮气：%s (%dHz)  |  %s\n起速：%s · 确认 %dms / 退出 %dms · 夜间降亮：%s\n速度显示：%s\n通信安全：零蓝牙 Hook（100%% 原厂通信/OTA）",
                spec.displayName, spec.containerLabel,
                MODE_LABELS[park.mode], park.primaryRgb & 0xFFFFFF,
                RIDE_MODE_LABELS[ride.mode], ride.primaryRgb & 0xFFFFFF,
                MODE_LABELS[nitro.mode], nitro.freqHz, trigDesc,
                minSpd, confirmDelayMs, exitDelayMs,
                followHeadlightDim ? "跟随大灯50%" : "始终100%",
                spdDesc
        );
    }

    String suggestedFileName() {
        return suggestedFileName(F2zLightingFirmwareBuilder.SPEC_F2Z_110);
    }

    String suggestedFileName(F2zLightingFirmwareBuilder.ModelSpec spec) {
        sanitize();
        String srcShort = new String[]{"关闭氮气", "原厂换色", "原厂加自定义", "仅自定义", "原厂优先"}[nitroSource];
        String trigPart = (nitroSource == SOURCE_CUSTOM_ONLY || nitroSource == SOURCE_STOCK_PLUS_CUSTOM)
                ? (customTriggerType == TRIGGER_FIXED_KW
                ? String.format(Locale.US, "_%.1fkW", powerKwWatts / 1000.0)
                : customTriggerType == TRIGGER_PEAK_PCT
                ? ("_峰值" + peakPercent + "pct")
                : ("_油门" + throttlePercent + "pct"))
                : "";
        String testTag = spec.verifiedOnVehicle ? "" : "_未测试慎用";
        String spdPart = (spec.hasSpeedPatch() && unlockSpeedDisplay25) ? "_解25显" : "";
        return spec.shortFileTag + testTag + spdPart + "_" + srcShort + trigPart + "_" + MODE_LABELS[nitro.mode] + "_" + nitro.freqHz + "Hz.bin";
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
