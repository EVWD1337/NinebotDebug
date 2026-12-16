package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Full-screen ambient RGB lighting studio for F2z 110 DIS v865 (3.5.5, RAW F2ZVCU).
 * Provides all 3-zone lighting & trigger options, live 30fps preview, BLE live tuning (F1/F5/F8),
 * on-device custom firmware generation + DIS OTA flashing, and .bin export.
 */
final class F2zLightingStudioDialog extends Dialog {
    interface Actions {
        boolean isVehicleReady();
        CompletableFuture<LiveState> readLiveState();
        CompletableFuture<LiveState> applyLive(F2zLightingConfig config);
        CompletableFuture<LiveState> resetLiveDefaults();
        CompletableFuture<LiveState> clearPeak();
        void flashCustomFirmware(F2zLightingConfig config);
        void exportCustomFirmware(F2zLightingConfig config);
    }

    static final class LiveState {
        final F2zLightingBleProtocol.F1Snapshot f1;
        final F2zLightingBleProtocol.F5Snapshot f5;
        final F2zLightingBleProtocol.F8Snapshot f8;

        LiveState(F2zLightingBleProtocol.F1Snapshot f1,
                  F2zLightingBleProtocol.F5Snapshot f5,
                  F2zLightingBleProtocol.F8Snapshot f8) {
            this.f1 = f1;
            this.f5 = f5;
            this.f8 = f8;
        }
    }

    private static final int[][] RAINBOW_32 = {
            {0xFF, 0x00, 0x00}, {0xFF, 0x30, 0x00}, {0xFF, 0x60, 0x00}, {0xFF, 0x8F, 0x00},
            {0xFF, 0xBF, 0x00}, {0xFF, 0xEF, 0x00}, {0xDF, 0xFF, 0x00}, {0xAF, 0xFF, 0x00},
            {0x7F, 0xFF, 0x00}, {0x4F, 0xFF, 0x00}, {0x20, 0xFF, 0x00}, {0x00, 0xFF, 0x10},
            {0x00, 0xFF, 0x40}, {0x00, 0xFF, 0x70}, {0x00, 0xFF, 0x9F}, {0x00, 0xFF, 0xCF},
            {0x00, 0xFF, 0xFF}, {0x00, 0xCF, 0xFF}, {0x00, 0x9F, 0xFF}, {0x00, 0x70, 0xFF},
            {0x00, 0x40, 0xFF}, {0x00, 0x10, 0xFF}, {0x20, 0x00, 0xFF}, {0x4F, 0x00, 0xFF},
            {0x7F, 0x00, 0xFF}, {0xAF, 0x00, 0xFF}, {0xDF, 0x00, 0xFF}, {0xFF, 0x00, 0xEF},
            {0xFF, 0x00, 0xBF}, {0xFF, 0x00, 0x8F}, {0xFF, 0x00, 0x60}, {0xFF, 0x00, 0x30}
    };

    private final F2zLightingConfig config;
    private final Actions actions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean dismissed;
    private boolean busy;
    private int activeTab = 0; // 0=P-gear, 1=Ride, 2=Nitro+Triggers

    // Preview views
    private final View previewParkBar, previewRideBar, previewNitroBar;
    private final TextView[] tabButtons = new TextView[3];
    private final LinearLayout[] tabPanels = new LinearLayout[3];

    // Zone editors
    private ZoneEditor parkEditor, rideEditor, nitroEditor;

    // Trigger & global controls
    private final TextView[] sourceButtons = new TextView[5];
    private LinearLayout customTriggerBox;
    private final TextView[] triggerTypeButtons = new TextView[3];
    private LinearLayout fixedKwBox, peakPctBox, throttlePctBox;
    private TextView fixedKwValue, peakPctValue, throttlePctValue, minSpeedValue, dimToggleBtn, speed25ToggleBtn, safeModeToggleBtn;
    private UiSlider fixedKwSlider, peakPctSlider, throttlePctSlider, minSpeedSlider;
    private final TextView[] confirmDelayButtons = new TextView[F2zLightingConfig.CONFIRM_DELAY_OPTIONS.length];
    private final TextView[] exitDelayButtons = new TextView[F2zLightingConfig.EXIT_DELAY_OPTIONS.length];

    // Telemetry & action views
    private TextView summaryView, telemetryView, statusView;
    private TextView readLiveBtn, applyLiveBtn, resetLiveBtn, clearPeakBtn, flashBtn, exportBtn;

    private final Runnable previewTick = new Runnable() {
        @Override public void run() {
            if (dismissed) return;
            syncZonesFromUi();
            long now = SystemClock.uptimeMillis();
            previewParkBar.setBackground(AppUi.shape(getContext(),
                    evalPreviewColor(config.park, now, false), AppUi.BORDER, 10));
            previewRideBar.setBackground(AppUi.shape(getContext(),
                    evalPreviewColor(config.ride, now, true), AppUi.BORDER, 10));
            previewNitroBar.setBackground(AppUi.shape(getContext(),
                    evalPreviewColor(config.nitro, now, false), AppUi.BORDER, 10));
            handler.postDelayed(this, 33);
        }
    };

    F2zLightingStudioDialog(Context context, F2zLightingConfig initial, Actions actions) {
        super(context);
        this.config = initial == null ? F2zLightingConfig.defaults() : initial.copy();
        this.actions = actions;
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = AppUi.column(context);
        root.setBackgroundColor(AppUi.BG);
        root.setPadding(dp(18), dp(10), dp(18), dp(12));

        // Header
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        UiIconView back = new UiIconView(context, "back", AppUi.TEXT);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> { if (!busy) dismiss(); });
        header.addView(back, new LinearLayout.LayoutParams(dp(42), dp(48)));
        LinearLayout titleCol = AppUi.column(context);
        TextView title = AppUi.text(context, "F2z 110 全彩氛围灯", 19, AppUi.TEXT);
        title.setTypeface(null, Typeface.BOLD);
        TextView subtitle = AppUi.text(context, "洁净底包 RAW F2ZVCU · 3.5.5 · 仅改氛围灯", 11, AppUi.MUTED);
        titleCol.addView(title);
        titleCol.addView(subtitle);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);

        // Live 3-channel preview bar
        LinearLayout previewCard = AppUi.card(context);
        previewCard.setPadding(dp(14), dp(10), dp(14), dp(12));
        previewCard.addView(AppUi.text(context, "三路灯效实时模拟预览（全彩 24-bit RGB）", 11, AppUi.MUTED));
        LinearLayout previewRow = new LinearLayout(context);
        previewRow.setPadding(0, dp(8), 0, 0);
        previewParkBar = new View(context);
        previewRideBar = new View(context);
        previewNitroBar = new View(context);
        previewRow.addView(makePreviewColumn(context, "P 档 / 低速", previewParkBar), new LinearLayout.LayoutParams(0, -2, 1));
        previewRow.addView(AppUi.space(context, 8), new LinearLayout.LayoutParams(dp(8), 1));
        previewRow.addView(makePreviewColumn(context, "正常行车", previewRideBar), new LinearLayout.LayoutParams(0, -2, 1));
        previewRow.addView(AppUi.space(context, 8), new LinearLayout.LayoutParams(dp(8), 1));
        previewRow.addView(makePreviewColumn(context, "高功率 / 氮气", previewNitroBar), new LinearLayout.LayoutParams(0, -2, 1));
        previewCard.addView(previewRow);
        LinearLayout.LayoutParams prevLp = full(-2);
        prevLp.topMargin = dp(8);
        root.addView(previewCard, prevLp);

        // Zone Tabs
        LinearLayout tabs = new LinearLayout(context);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.setBackground(AppUi.shape(context, AppUi.SURFACE, 0, 16));
        String[] tabNames = {"1. P档/低速", "2. 正常行车", "3. 氮气与触发"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            tabButtons[i] = AppUi.button(context, tabNames[i], false);
            tabButtons[i].setTextSize(12);
            tabButtons[i].setPadding(dp(4), dp(8), dp(4), dp(8));
            tabButtons[i].setOnClickListener(v -> { activeTab = idx; refreshTabs(); });
            tabs.addView(tabButtons[i], new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        LinearLayout.LayoutParams tabsLp = full(48);
        tabsLp.topMargin = dp(10);
        root.addView(tabs, tabsLp);

        // Scrollable Body
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = AppUi.column(context);
        body.setPadding(0, dp(12), 0, dp(16));

        // Tab 0: P-gear / low-speed
        tabPanels[0] = AppUi.column(context);
        parkEditor = new ZoneEditor(context, config.park, false, true);
        tabPanels[0].addView(parkEditor.view);
        body.addView(tabPanels[0]);

        // Tab 1: Normal riding
        tabPanels[1] = AppUi.column(context);
        rideEditor = new ZoneEditor(context, config.ride, true, false);
        tabPanels[1].addView(rideEditor.view);
        body.addView(tabPanels[1]);

        // Tab 2: Nitro + Triggers + Global Dimming
        tabPanels[2] = AppUi.column(context);
        tabPanels[2].addView(buildTriggerSection(context));
        View gap = AppUi.space(context, 12);
        tabPanels[2].addView(gap);
        nitroEditor = new ZoneEditor(context, config.nitro, false, false);
        tabPanels[2].addView(nitroEditor.view);
        body.addView(tabPanels[2]);

        // Summary + Live BLE + Firmware Generation Section
        body.addView(buildActionsSection(context));

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        statusView = AppUi.text(context, "硬件已验证为 24-bit WS2811/WS2812 全彩灯珠，可选任意 RGB", 11, AppUi.MUTED);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, dp(6), 0, dp(6));
        root.addView(statusView);

        setContentView(root);
        setCanceledOnTouchOutside(false);
        refreshTabs();
        refreshTriggerUi();
        refreshSummary();
        refreshActionButtons();
    }

    private LinearLayout makePreviewColumn(Context context, String label, View bar) {
        LinearLayout col = AppUi.column(context);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(bar, new LinearLayout.LayoutParams(-1, dp(22)));
        TextView tv = AppUi.text(context, label, 10, AppUi.MUTED);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(4), 0, 0);
        col.addView(tv);
        return col;
    }

    private LinearLayout buildTriggerSection(Context context) {
        LinearLayout card = AppUi.card(context);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView h = AppUi.text(context, "高功率 / 氮气触发来源", 14, AppUi.TEXT);
        h.setTypeface(null, Typeface.BOLD);
        card.addView(h);
        TextView hSub = AppUi.text(context, "原厂动态候选色阶为 4 / 7 / 8 / 9 / 10；故障红/充电绿始终受保护不被覆盖。", 11, AppUi.MUTED);
        hSub.setPadding(0, dp(4), 0, dp(10));
        card.addView(hSub);

        for (int i = 0; i < 5; i++) {
            final int src = i;
            sourceButtons[i] = AppUi.button(context, F2zLightingConfig.SOURCE_LABELS[i], false);
            sourceButtons[i].setTextSize(13);
            sourceButtons[i].setOnClickListener(v -> {
                if (busy) return;
                config.nitroSource = src;
                refreshTriggerUi();
                refreshSummary();
            });
            LinearLayout.LayoutParams lp = full(42);
            lp.topMargin = dp(6);
            card.addView(sourceButtons[i], lp);
        }

        // Custom Trigger Box (shown for Source 2 or 3)
        customTriggerBox = AppUi.column(context);
        TextView ctTitle = AppUi.text(context, "自定义触发方式（三选一互斥）", 13, AppUi.TEXT);
        ctTitle.setTypeface(null, Typeface.BOLD);
        ctTitle.setPadding(0, dp(14), 0, dp(6));
        customTriggerBox.addView(ctTitle);

        for (int i = 0; i < 3; i++) {
            final int tt = i;
            triggerTypeButtons[i] = AppUi.button(context, F2zLightingConfig.TRIGGER_LABELS[i], false);
            triggerTypeButtons[i].setTextSize(12);
            triggerTypeButtons[i].setOnClickListener(v -> {
                if (busy) return;
                config.customTriggerType = tt;
                refreshTriggerUi();
                refreshSummary();
            });
            LinearLayout.LayoutParams lp = full(40);
            lp.topMargin = dp(6);
            customTriggerBox.addView(triggerTypeButtons[i], lp);
        }

        // Fixed kW sub-box
        fixedKwBox = AppUi.column(context);
        fixedKwBox.setPadding(0, dp(10), 0, 0);
        LinearLayout kwHeader = row(context);
        kwHeader.addView(AppUi.text(context, "固定千瓦阈值 (0.1–30.0 kW)", 12, AppUi.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        fixedKwValue = AppUi.text(context, "", 16, AppUi.ACCENT);
        fixedKwValue.setTypeface(null, Typeface.BOLD);
        kwHeader.addView(fixedKwValue);
        fixedKwBox.addView(kwHeader);
        fixedKwSlider = new UiSlider(context);
        fixedKwSlider.setRange(1, 300); // 0.1 kW steps
        fixedKwSlider.setOnValueChangedListener(v -> {
            config.powerKwWatts = Math.round(v) * 100;
            refreshTriggerUi();
            refreshSummary();
        });
        fixedKwBox.addView(fixedKwSlider, full(44));
        LinearLayout kwPresets = row(context);
        int[] presetWatts = {100, 1000, 1800, 2000, 5000, 10000};
        String[] presetNames = {"0.1k", "1k", "1.8k", "2k", "5k", "10k"};
        for (int i = 0; i < presetWatts.length; i++) {
            final int w = presetWatts[i];
            TextView b = AppUi.button(context, presetNames[i], false);
            b.setTextSize(11);
            b.setPadding(dp(2), dp(4), dp(2), dp(4));
            b.setOnClickListener(v -> {
                config.powerKwWatts = w;
                refreshTriggerUi();
                refreshSummary();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1);
            if (i > 0) lp.leftMargin = dp(4);
            kwPresets.addView(b, lp);
        }
        fixedKwBox.addView(kwPresets);
        customTriggerBox.addView(fixedKwBox);

        // Peak % sub-box
        peakPctBox = AppUi.column(context);
        peakPctBox.setPadding(0, dp(10), 0, 0);
        LinearLayout pkHeader = row(context);
        pkHeader.addView(AppUi.text(context, "24MZ 峰值百分比阈值 (0–100%)", 12, AppUi.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        peakPctValue = AppUi.text(context, "", 16, AppUi.ACCENT);
        peakPctValue.setTypeface(null, Typeface.BOLD);
        pkHeader.addView(peakPctValue);
        peakPctBox.addView(pkHeader);
        peakPctSlider = new UiSlider(context);
        peakPctSlider.setRange(0, 100);
        peakPctSlider.setOnValueChangedListener(v -> {
            config.peakPercent = Math.round(v);
            refreshTriggerUi();
            refreshSummary();
        });
        peakPctBox.addView(peakPctSlider, full(44));
        customTriggerBox.addView(peakPctBox);

        // Throttle % sub-box
        throttlePctBox = AppUi.column(context);
        throttlePctBox.setPadding(0, dp(10), 0, 0);
        LinearLayout thHeader = row(context);
        thHeader.addView(AppUi.text(context, "油门开度阈值 (参数 0x44，1–100%)", 12, AppUi.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        throttlePctValue = AppUi.text(context, "", 16, AppUi.ACCENT);
        throttlePctValue.setTypeface(null, Typeface.BOLD);
        thHeader.addView(throttlePctValue);
        throttlePctBox.addView(thHeader);
        throttlePctSlider = new UiSlider(context);
        throttlePctSlider.setRange(1, 100);
        throttlePctSlider.setOnValueChangedListener(v -> {
            config.throttlePercent = Math.round(v);
            refreshTriggerUi();
            refreshSummary();
        });
        throttlePctBox.addView(throttlePctSlider, full(44));
        customTriggerBox.addView(throttlePctBox);

        // Min trigger speed
        LinearLayout spdHeader = row(context);
        spdHeader.setPadding(0, dp(10), 0, 0);
        spdHeader.addView(AppUi.text(context, "最低触发速度（0 = 不限制）", 12, AppUi.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        minSpeedValue = AppUi.text(context, "", 15, AppUi.TEXT);
        minSpeedValue.setTypeface(null, Typeface.BOLD);
        spdHeader.addView(minSpeedValue);
        customTriggerBox.addView(spdHeader);
        minSpeedSlider = new UiSlider(context);
        minSpeedSlider.setRange(0, 100); // 0.5 km/h steps -> 0..50 km/h
        minSpeedSlider.setOnValueChangedListener(v -> {
            config.minSpeedMkmh = Math.round(v) * 500;
            refreshTriggerUi();
            refreshSummary();
        });
        customTriggerBox.addView(minSpeedSlider, full(44));
        card.addView(customTriggerBox);

        // Confirm & Exit delays
        TextView cdLbl = AppUi.text(context, "触发确认延时（需刷入固件生效）", 12, AppUi.MUTED);
        cdLbl.setPadding(0, dp(12), 0, dp(6));
        card.addView(cdLbl);
        LinearLayout cdRow = row(context);
        for (int i = 0; i < F2zLightingConfig.CONFIRM_DELAY_OPTIONS.length; i++) {
            final int ms = F2zLightingConfig.CONFIRM_DELAY_OPTIONS[i];
            confirmDelayButtons[i] = AppUi.button(context, ms + "ms", false);
            confirmDelayButtons[i].setTextSize(11);
            confirmDelayButtons[i].setPadding(dp(2), dp(4), dp(2), dp(4));
            confirmDelayButtons[i].setOnClickListener(v -> {
                config.confirmDelayMs = ms;
                refreshTriggerUi();
                refreshSummary();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1);
            if (i > 0) lp.leftMargin = dp(4);
            cdRow.addView(confirmDelayButtons[i], lp);
        }
        card.addView(cdRow);

        TextView edLbl = AppUi.text(context, "退出恢复延时（需刷入固件生效）", 12, AppUi.MUTED);
        edLbl.setPadding(0, dp(10), 0, dp(6));
        card.addView(edLbl);
        LinearLayout edRow = row(context);
        for (int i = 0; i < F2zLightingConfig.EXIT_DELAY_OPTIONS.length; i++) {
            final int ms = F2zLightingConfig.EXIT_DELAY_OPTIONS[i];
            exitDelayButtons[i] = AppUi.button(context, ms + "ms", false);
            exitDelayButtons[i].setTextSize(11);
            exitDelayButtons[i].setPadding(dp(2), dp(4), dp(2), dp(4));
            exitDelayButtons[i].setOnClickListener(v -> {
                config.exitDelayMs = ms;
                refreshTriggerUi();
                refreshSummary();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1);
            if (i > 0) lp.leftMargin = dp(4);
            edRow.addView(exitDelayButtons[i], lp);
        }
        card.addView(edRow);

        // Headlight auto-dimming toggle
        LinearLayout dimRow = row(context);
        dimRow.setPadding(0, dp(14), 0, 0);
        LinearLayout dimText = AppUi.column(context);
        dimText.addView(AppUi.text(context, "夜间开大灯自动降亮 50%", 13, AppUi.TEXT));
        dimText.addView(AppUi.text(context, "联动原厂 [0x20000ACC]，防止夜间过亮刺眼", 10, AppUi.MUTED));
        dimRow.addView(dimText, new LinearLayout.LayoutParams(0, -2, 1));
        dimToggleBtn = AppUi.button(context, "", false);
        dimToggleBtn.setOnClickListener(v -> {
            config.followHeadlightDim = !config.followHeadlightDim;
            refreshTriggerUi();
            refreshSummary();
        });
        dimRow.addView(dimToggleBtn, new LinearLayout.LayoutParams(dp(82), dp(38)));
        card.addView(dimRow);

        return card;
    }

    private LinearLayout buildActionsSection(Context context) {
        LinearLayout wrap = AppUi.column(context);
        wrap.setPadding(0, dp(14), 0, 0);

        // Summary + Live BLE Card
        LinearLayout bleCard = AppUi.card(context);
        bleCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView stTitle = AppUi.text(context, "蓝牙实时调灯与诊断（已刷本灯效固件后可用）", 13, AppUi.TEXT);
        stTitle.setTypeface(null, Typeface.BOLD);
        bleCard.addView(stTitle);
        telemetryView = AppUi.text(context, "连接并认证 F2z 110 后可点击“读取实时状态”查看功率/油门/原厂色阶。", 11, AppUi.MUTED);
        telemetryView.setPadding(0, dp(6), 0, dp(10));
        bleCard.addView(telemetryView);

        LinearLayout bleRow1 = row(context);
        readLiveBtn = AppUi.button(context, "读取实时状态", false);
        readLiveBtn.setTextSize(12);
        readLiveBtn.setOnClickListener(v -> runLiveAction("正在读取车辆灯效与诊断…", actions::readLiveState, true));
        applyLiveBtn = AppUi.button(context, "即时蓝牙应用", true);
        applyLiveBtn.setTextSize(12);
        applyLiveBtn.setOnClickListener(v -> {
            syncZonesFromUi();
            runLiveAction("正在通过蓝牙下发三路灯效与触发规则…", () -> actions.applyLive(config.copy()), false);
        });
        bleRow1.addView(readLiveBtn, new LinearLayout.LayoutParams(0, dp(42), 1));
        bleRow1.addView(AppUi.space(context, 8), new LinearLayout.LayoutParams(dp(8), 1));
        bleRow1.addView(applyLiveBtn, new LinearLayout.LayoutParams(0, dp(42), 1));
        bleCard.addView(bleRow1);

        LinearLayout bleRow2 = row(context);
        bleRow2.setPadding(0, dp(8), 0, 0);
        resetLiveBtn = AppUi.button(context, "恢复默认灯效", false);
        resetLiveBtn.setTextSize(12);
        resetLiveBtn.setOnClickListener(v -> runLiveAction("正在恢复默认灯效…", actions::resetLiveDefaults, true));
        clearPeakBtn = AppUi.button(context, "重新学习峰值", false);
        clearPeakBtn.setTextSize(12);
        clearPeakBtn.setOnClickListener(v -> runLiveAction("正在清空本次功率峰值…", actions::clearPeak, false));
        bleRow2.addView(resetLiveBtn, new LinearLayout.LayoutParams(0, dp(40), 1));
        bleRow2.addView(AppUi.space(context, 8), new LinearLayout.LayoutParams(dp(8), 1));
        bleRow2.addView(clearPeakBtn, new LinearLayout.LayoutParams(0, dp(40), 1));
        bleCard.addView(bleRow2);
        wrap.addView(bleCard);

        // Firmware generation & flash card
        LinearLayout fwCard = AppUi.card(context);
        fwCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView fwTitle = AppUi.text(context, "本地生成 F2z 110 定制灯效固件", 14, AppUi.TEXT);
        fwTitle.setTypeface(null, Typeface.BOLD);
        fwCard.addView(fwTitle);

        // Speedometer 25 km/h display-cap unlock toggle (F2Z_DIS_v865_25 patch)
        LinearLayout spdRow = row(context);
        spdRow.setPadding(0, dp(10), 0, dp(6));
        LinearLayout spdText = AppUi.column(context);
        spdText.addView(AppUi.text(context, "同时解除 25 km/h 速度显示上限", 13, AppUi.TEXT));
        spdText.addView(AppUi.text(context, "合入原库 F2Z_DIS_v865_25 补丁（仅解除表显封顶，不改电机限速）", 10, AppUi.MUTED));
        spdRow.addView(spdText, new LinearLayout.LayoutParams(0, -2, 1));
        speed25ToggleBtn = AppUi.button(context, "", false);
        speed25ToggleBtn.setOnClickListener(v -> {
            config.unlockSpeedDisplay25 = !config.unlockSpeedDisplay25;
            refreshTriggerUi();
            refreshSummary();
        });
        spdRow.addView(speed25ToggleBtn, new LinearLayout.LayoutParams(dp(82), dp(38)));
        fwCard.addView(spdRow);

        // Safe-mode (zero BLE/OTA RX hook) toggle
        LinearLayout safeRow = row(context);
        safeRow.setPadding(0, dp(8), 0, dp(6));
        LinearLayout safeText = AppUi.column(context);
        safeText.addView(AppUi.text(context, "极简安全模式（禁用蓝牙实时调灯 Hook）", 13, AppUi.TEXT));
        safeText.addView(AppUi.text(context, "推荐开启：100% 保留原厂通信与 OTA 入口；改色需重新刷入（关闭支持免刷调色）", 10, AppUi.MUTED));
        safeRow.addView(safeText, new LinearLayout.LayoutParams(0, -2, 1));
        safeModeToggleBtn = AppUi.button(context, "", false);
        safeModeToggleBtn.setOnClickListener(v -> {
            config.safeModeNoBleHook = !config.safeModeNoBleHook;
            refreshTriggerUi();
            refreshSummary();
        });
        safeRow.addView(safeModeToggleBtn, new LinearLayout.LayoutParams(dp(82), dp(38)));
        fwCard.addView(safeRow);

        summaryView = AppUi.text(context, "", 11, AppUi.MUTED);
        summaryView.setPadding(0, dp(6), 0, dp(12));
        fwCard.addView(summaryView);

        flashBtn = AppUi.button(context, "生成并刷入 F2z 110 DIS（保留配置）", true);
        flashBtn.setOnClickListener(v -> {
            if (busy) return;
            syncZonesFromUi();
            F2zLightingConfig snapshot = config.copy();
            dismiss();
            actions.flashCustomFirmware(snapshot);
        });
        fwCard.addView(flashBtn, full(48));

        exportBtn = AppUi.button(context, "仅导出定制 .bin 固件文件", false);
        exportBtn.setOnClickListener(v -> {
            if (busy) return;
            syncZonesFromUi();
            actions.exportCustomFirmware(config.copy());
        });
        LinearLayout.LayoutParams expLp = full(44);
        expLp.topMargin = dp(8);
        fwCard.addView(exportBtn, expLp);

        LinearLayout.LayoutParams fwLp = full(-2);
        fwLp.topMargin = dp(12);
        wrap.addView(fwCard, fwLp);
        return wrap;
    }

    private void runLiveAction(String loadingMsg, java.util.function.Supplier<CompletableFuture<LiveState>> call,
                               boolean applyReplyToUi) {
        if (busy) return;
        if (!actions.isVehicleReady()) {
            statusView.setText("请先连接并完成 F2z 110 蓝牙认证");
            return;
        }
        busy = true;
        refreshActionButtons();
        statusView.setText(loadingMsg);
        call.get().whenComplete((state, error) -> handler.post(() -> {
            busy = false;
            refreshActionButtons();
            if (error != null) {
                Throwable cause = error;
                while (cause.getCause() != null) cause = cause.getCause();
                statusView.setText("操作失败：" + (cause.getMessage() == null ? "请确认已刷入 F2z 110 灯效固件" : cause.getMessage()));
                return;
            }
            if (state != null) {
                if (applyReplyToUi) {
                    applyLiveStateToConfig(state);
                }
                if (state.f8 != null) {
                    telemetryView.setText(state.f8.telemetrySummary()
                            + (state.f5 != null ? String.format(Locale.US, "\nF5 Raw=%d · Peak=%d (%d%%)",
                            state.f5.raw, state.f5.peak, state.f5.livePercent) : ""));
                }
            }
            statusView.setText("已收到 F2z 110 车辆回执（即时生效，重启后恢复固件内配置）");
        }));
    }

    private void applyLiveStateToConfig(LiveState state) {
        if (state.f1 != null) {
            config.park = state.f1.park.copy();
            config.ride = state.f1.ride.copy();
        }
        if (state.f5 != null) {
            config.nitro = state.f5.nitro.copy();
            config.peakPercent = state.f5.peakPercent;
        }
        if (state.f8 != null) {
            config.nitroSource = state.f8.nitroSource;
            config.customTriggerType = state.f8.customTriggerType;
            config.powerKwWatts = state.f8.powerKwWatts;
            config.throttlePercent = state.f8.throttlePercent;
            config.followHeadlightDim = state.f8.followHeadlightDim;
            config.park.breathShift = state.f8.parkBreathShift;
            config.ride.breathShift = state.f8.rideBreathShift;
            config.nitro.breathShift = state.f8.nitroBreathShift;
        }
        parkEditor.load(config.park);
        rideEditor.load(config.ride);
        nitroEditor.load(config.nitro);
        refreshTriggerUi();
        refreshSummary();
    }

    private void syncZonesFromUi() {
        parkEditor.writeTo(config.park);
        rideEditor.writeTo(config.ride);
        nitroEditor.writeTo(config.nitro);
        config.sanitize();
    }

    private void refreshTabs() {
        for (int i = 0; i < 3; i++) {
            boolean sel = (i == activeTab);
            tabButtons[i].setTextColor(sel ? AppUi.INK : AppUi.MUTED);
            tabButtons[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
            tabPanels[i].setVisibility(sel ? View.VISIBLE : View.GONE);
        }
    }

    private void refreshTriggerUi() {
        for (int i = 0; i < sourceButtons.length; i++) {
            boolean sel = (config.nitroSource == i);
            sourceButtons[i].setTextColor(sel ? AppUi.INK : AppUi.TEXT);
            sourceButtons[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
        }
        boolean needsCustom = (config.nitroSource == F2zLightingConfig.SOURCE_CUSTOM_ONLY
                || config.nitroSource == F2zLightingConfig.SOURCE_STOCK_PLUS_CUSTOM);
        customTriggerBox.setVisibility(needsCustom ? View.VISIBLE : View.GONE);
        for (int i = 0; i < triggerTypeButtons.length; i++) {
            boolean sel = (config.customTriggerType == i);
            triggerTypeButtons[i].setTextColor(sel ? AppUi.INK : AppUi.TEXT);
            triggerTypeButtons[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
        }
        fixedKwBox.setVisibility(config.customTriggerType == F2zLightingConfig.TRIGGER_FIXED_KW ? View.VISIBLE : View.GONE);
        peakPctBox.setVisibility(config.customTriggerType == F2zLightingConfig.TRIGGER_PEAK_PCT ? View.VISIBLE : View.GONE);
        throttlePctBox.setVisibility(config.customTriggerType == F2zLightingConfig.TRIGGER_THROTTLE_PCT ? View.VISIBLE : View.GONE);

        fixedKwValue.setText(String.format(Locale.US, "%.1f kW", config.powerKwWatts / 1000.0));
        fixedKwSlider.setValue(config.powerKwWatts / 100f);
        peakPctValue.setText(config.peakPercent + "%");
        peakPctSlider.setValue(config.peakPercent);
        throttlePctValue.setText(config.throttlePercent + "%");
        throttlePctSlider.setValue(config.throttlePercent);
        minSpeedValue.setText(config.minSpeedMkmh == 0
                ? "0 (不限制)" : String.format(Locale.US, "%.1f km/h", config.minSpeedMkmh / 1000.0));
        minSpeedSlider.setValue(config.minSpeedMkmh / 500f);

        for (int i = 0; i < confirmDelayButtons.length; i++) {
            boolean sel = (config.confirmDelayMs == F2zLightingConfig.CONFIRM_DELAY_OPTIONS[i]);
            confirmDelayButtons[i].setTextColor(sel ? AppUi.INK : AppUi.MUTED);
            confirmDelayButtons[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 10));
        }
        for (int i = 0; i < exitDelayButtons.length; i++) {
            boolean sel = (config.exitDelayMs == F2zLightingConfig.EXIT_DELAY_OPTIONS[i]);
            exitDelayButtons[i].setTextColor(sel ? AppUi.INK : AppUi.MUTED);
            exitDelayButtons[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 10));
        }
        dimToggleBtn.setText(config.followHeadlightDim ? "已开启" : "已关闭");
        dimToggleBtn.setTextColor(config.followHeadlightDim ? AppUi.INK : AppUi.MUTED);
        dimToggleBtn.setBackground(AppUi.shape(getContext(), config.followHeadlightDim ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
        if (speed25ToggleBtn != null) {
            speed25ToggleBtn.setText(config.unlockSpeedDisplay25 ? "已开启" : "已关闭");
            speed25ToggleBtn.setTextColor(config.unlockSpeedDisplay25 ? AppUi.INK : AppUi.MUTED);
            speed25ToggleBtn.setBackground(AppUi.shape(getContext(), config.unlockSpeedDisplay25 ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
        }
        if (safeModeToggleBtn != null) {
            safeModeToggleBtn.setText(config.safeModeNoBleHook ? "已开启" : "已关闭");
            safeModeToggleBtn.setTextColor(config.safeModeNoBleHook ? AppUi.INK : AppUi.MUTED);
            safeModeToggleBtn.setBackground(AppUi.shape(getContext(), config.safeModeNoBleHook ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
        }
    }

    private void refreshSummary() {
        if (summaryView != null) {
            syncZonesFromUi();
            summaryView.setText(config.summaryText());
        }
    }

    private void refreshActionButtons() {
        boolean ready = actions.isVehicleReady() && !busy;
        readLiveBtn.setEnabled(ready);
        applyLiveBtn.setEnabled(ready);
        resetLiveBtn.setEnabled(ready);
        clearPeakBtn.setEnabled(ready);
        flashBtn.setEnabled(ready);
        flashBtn.setAlpha(ready ? 1f : 0.45f);
        exportBtn.setEnabled(!busy);
    }

    @Override public void show() {
        Window window = getWindow();
        if (window != null) window.setWindowAnimations(R.style.AppPageDialogAnimation);
        super.show();
        window = getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(AppUi.BG);
            window.setNavigationBarColor(AppUi.BG);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dismissed = false;
        handler.post(previewTick);
    }

    @Override public void dismiss() {
        dismissed = true;
        handler.removeCallbacks(previewTick);
        super.dismiss();
    }

    private static int evalPreviewColor(F2zLightingConfig.Zone z, long tickMs, boolean rideStockSolid) {
        if (z.mode == F2zLightingConfig.MODE_SOLID) {
            if (rideStockSolid) return 0xFF4169FF; // Stock blue visual cue
            return z.primaryRgb;
        }
        if (z.mode == F2zLightingConfig.MODE_STROBE) {
            long half = Math.max(50L, 500L / Math.max(1, z.freqHz));
            return ((tickMs / half) & 1L) == 0 ? z.primaryRgb : 0xFF101318;
        }
        if (z.mode == F2zLightingConfig.MODE_DUAL_ALT) {
            long half = Math.max(50L, 500L / Math.max(1, z.freqHz));
            return ((tickMs / half) & 1L) == 0 ? z.primaryRgb : z.secondRgb;
        }
        if (z.mode == F2zLightingConfig.MODE_BREATH) {
            int p = (int) ((tickMs >>> z.breathShift) & 0xFFL);
            int tri = p < 128 ? (p << 1) : ((255 - p) << 1);
            return scaleRgb(z.primaryRgb, tri);
        }
        if (z.mode == F2zLightingConfig.MODE_RAINBOW) {
            long phase = tickMs >>> 2;
            int idx = (int) ((phase >>> 5) & 31L);
            int next = (idx + 1) & 31;
            int frac = (int) (phase & 31L);
            int inv = 32 - frac;
            int r = (RAINBOW_32[idx][0] * inv + RAINBOW_32[next][0] * frac) >>> 5;
            int g = (RAINBOW_32[idx][1] * inv + RAINBOW_32[next][1] * frac) >>> 5;
            int b = (RAINBOW_32[idx][2] * inv + RAINBOW_32[next][2] * frac) >>> 5;
            return Color.rgb(r, g, b);
        }
        // MODE_DUAL_BREATH
        int p9 = (int) ((tickMs >>> z.breathShift) & 0x1FFL);
        int col = p9 < 256 ? z.primaryRgb : z.secondRgb;
        int p = p9 & 0xFF;
        int tri = p < 128 ? (p << 1) : ((255 - p) << 1);
        return scaleRgb(col, tri);
    }

    private static int scaleRgb(int rgb, int scale255) {
        int r = (((rgb >>> 16) & 0xFF) * scale255) >>> 8;
        int g = (((rgb >>> 8) & 0xFF) * scale255) >>> 8;
        int b = ((rgb & 0xFF) * scale255) >>> 8;
        return Color.rgb(r, g, b);
    }

    /* ---------------- Reusable 6-Mode Zone Editor ---------------- */
    private final class ZoneEditor {
        final LinearLayout view;
        private final boolean rideMode;
        private final TextView[] modeBtns = new TextView[6];
        private final LinearLayout freqBox;
        private final TextView freqValue;
        private final UiSlider freqSlider;
        private final LinearLayout breathBox;
        private final TextView[] breathBtns = new TextView[5];
        private final LightingColorPanel primaryPanel;
        private final LightingColorPanel secondPanel;
        private final TextView blackOffBtn;
        private int mode;
        private int freqHz;
        private int breathShift;

        ZoneEditor(Context context, F2zLightingConfig.Zone initial, boolean rideMode, boolean allowBlackOff) {
            this.rideMode = rideMode;
            this.mode = initial.mode;
            this.freqHz = initial.freqHz;
            this.breathShift = initial.breathShift;

            view = AppUi.card(context);
            view.setPadding(dp(14), dp(14), dp(14), dp(14));
            TextView lbl = AppUi.text(context, "灯效模式（6 种）", 13, AppUi.MUTED);
            view.addView(lbl);

            String[] labels = rideMode ? F2zLightingConfig.RIDE_MODE_LABELS : F2zLightingConfig.MODE_LABELS;
            LinearLayout row1 = row(context);
            row1.setPadding(0, dp(8), 0, 0);
            LinearLayout row2 = row(context);
            row2.setPadding(0, dp(6), 0, 0);
            for (int i = 0; i < 6; i++) {
                final int m = i;
                modeBtns[i] = AppUi.button(context, labels[i], false);
                modeBtns[i].setTextSize(12);
                modeBtns[i].setPadding(dp(4), dp(6), dp(4), dp(6));
                modeBtns[i].setOnClickListener(v -> {
                    mode = m;
                    refresh();
                    refreshSummary();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1);
                if (i % 3 != 0) lp.leftMargin = dp(6);
                (i < 3 ? row1 : row2).addView(modeBtns[i], lp);
            }
            view.addView(row1);
            view.addView(row2);

            // Strobe / Alternating frequency 1..10 Hz
            freqBox = AppUi.column(context);
            freqBox.setPadding(0, dp(10), 0, 0);
            LinearLayout fh = row(context);
            fh.addView(AppUi.text(context, "爆闪 / 交替频率", 12, AppUi.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
            freqValue = AppUi.text(context, freqHz + " Hz", 16, AppUi.TEXT);
            freqValue.setTypeface(null, Typeface.BOLD);
            fh.addView(freqValue);
            freqBox.addView(fh);
            freqSlider = new UiSlider(context);
            freqSlider.setRange(1, 10);
            freqSlider.setOnValueChangedListener(v -> {
                freqHz = Math.round(v);
                freqSlider.setValue(freqHz);
                freqValue.setText(freqHz + " Hz");
                refreshSummary();
            });
            freqBox.addView(freqSlider, full(44));
            view.addView(freqBox);

            // Breathing cycle 0.5s..8s
            breathBox = AppUi.column(context);
            breathBox.setPadding(0, dp(10), 0, 0);
            breathBox.addView(AppUi.text(context, "呼吸周期", 12, AppUi.MUTED));
            LinearLayout br = row(context);
            br.setPadding(0, dp(6), 0, 0);
            for (int i = 0; i < 5; i++) {
                final int sh = F2zLightingConfig.BREATH_SHIFTS[i];
                breathBtns[i] = AppUi.button(context, F2zLightingConfig.BREATH_LABELS[i].replace("约 ", ""), false);
                breathBtns[i].setTextSize(11);
                breathBtns[i].setPadding(dp(2), dp(4), dp(2), dp(4));
                breathBtns[i].setOnClickListener(v -> {
                    breathShift = sh;
                    refresh();
                    refreshSummary();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1);
                if (i > 0) lp.leftMargin = dp(4);
                br.addView(breathBtns[i], lp);
            }
            breathBox.addView(br);
            view.addView(breathBox);

            // Color panels (full color wheel + hex RGB)
            primaryPanel = new LightingColorPanel(context, initial.primaryRgb, "主色（全彩取色器）");
            LinearLayout.LayoutParams p1Lp = full(-2);
            p1Lp.topMargin = dp(14);
            view.addView(primaryPanel, p1Lp);

            if (allowBlackOff) {
                blackOffBtn = AppUi.button(context, "将 P 档主色设为黑色（关闭氛围灯）", false);
                blackOffBtn.setTextSize(12);
                blackOffBtn.setOnClickListener(v -> {
                    primaryPanel.setColor(0xFF000000);
                    refreshSummary();
                });
                LinearLayout.LayoutParams bLp = full(38);
                bLp.topMargin = dp(8);
                view.addView(blackOffBtn, bLp);
            } else {
                blackOffBtn = null;
            }

            secondPanel = new LightingColorPanel(context, initial.secondRgb, "第二色（交替 / 双色呼吸）");
            LinearLayout.LayoutParams p2Lp = full(-2);
            p2Lp.topMargin = dp(14);
            view.addView(secondPanel, p2Lp);

            refresh();
        }

        void load(F2zLightingConfig.Zone z) {
            mode = z.mode;
            freqHz = z.freqHz;
            breathShift = z.breathShift;
            primaryPanel.setColor(z.primaryRgb);
            secondPanel.setColor(z.secondRgb);
            refresh();
        }

        void writeTo(F2zLightingConfig.Zone target) {
            target.mode = mode;
            target.freqHz = freqHz;
            target.breathShift = breathShift;
            try { target.primaryRgb = primaryPanel.selectedColor(); } catch (IllegalArgumentException ignored) { }
            try { target.secondRgb = secondPanel.selectedColor(); } catch (IllegalArgumentException ignored) { }
        }

        void refresh() {
            for (int i = 0; i < 6; i++) {
                boolean sel = (mode == i);
                modeBtns[i].setTextColor(sel ? AppUi.INK : AppUi.MUTED);
                modeBtns[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 12));
            }
            boolean showFreq = (mode == F2zLightingConfig.MODE_STROBE || mode == F2zLightingConfig.MODE_DUAL_ALT);
            boolean showBreath = (mode == F2zLightingConfig.MODE_BREATH || mode == F2zLightingConfig.MODE_DUAL_BREATH);
            boolean showPrimary = (mode != F2zLightingConfig.MODE_RAINBOW) && !(rideMode && mode == F2zLightingConfig.MODE_SOLID);
            boolean showSecond = (mode == F2zLightingConfig.MODE_DUAL_ALT || mode == F2zLightingConfig.MODE_DUAL_BREATH);

            freqBox.setVisibility(showFreq ? View.VISIBLE : View.GONE);
            freqValue.setText(freqHz + " Hz");
            freqSlider.setValue(freqHz);

            breathBox.setVisibility(showBreath ? View.VISIBLE : View.GONE);
            for (int i = 0; i < 5; i++) {
                boolean sel = (breathShift == F2zLightingConfig.BREATH_SHIFTS[i]);
                breathBtns[i].setTextColor(sel ? AppUi.INK : AppUi.MUTED);
                breathBtns[i].setBackground(AppUi.shape(getContext(), sel ? AppUi.ACCENT : AppUi.SURFACE, 0, 10));
            }
            primaryPanel.setVisibility(showPrimary ? View.VISIBLE : View.GONE);
            if (blackOffBtn != null) blackOffBtn.setVisibility(showPrimary ? View.VISIBLE : View.GONE);
            secondPanel.setVisibility(showSecond ? View.VISIBLE : View.GONE);
        }
    }

    private static LinearLayout row(Context context) {
        LinearLayout r = new LinearLayout(context);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout.LayoutParams full(int height) {
        return new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
    }

    private int dp(float v) { return AppUi.dp(getContext(), v); }
}
