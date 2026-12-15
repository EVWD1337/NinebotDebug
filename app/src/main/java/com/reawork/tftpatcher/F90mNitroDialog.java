package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Configures the next bundled F90M DIS write. No live command or saved controller state. */
final class F90mNitroDialog extends Dialog {
    interface Listener {
        void onConfirm(F90mNitroPatcher.Options options);
    }

    private final Switch forceBlink;
    private final LinearLayout thresholds;
    private final UiSlider slider;
    private final TextView enterValue;
    private final TextView exitValue;
    private final TextView minus;
    private final TextView plus;
    private final TextView next;
    private int enterAmps = F90mNitroPatcher.DEFAULT_ENTER_AMPS;

    F90mNitroDialog(Context context, Listener listener) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = AppUi.column(context);
        root.setBackgroundColor(AppUi.BG);
        root.setPadding(dp(20), dp(10), dp(20), dp(18));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        UiIconView back = new UiIconView(context, "back", AppUi.TEXT);
        back.setContentDescription("返回固件页");
        back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        back.setOnClickListener(v -> dismiss());
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(52)));
        TextView title = AppUi.text(context, "F90M 表显解锁", 21, AppUi.TEXT);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header);

        ScrollView scroll = new ScrollView(context);
        LinearLayout body = AppUi.column(context);
        body.setPadding(0, dp(12), 0, dp(16));

        LinearLayout card = AppUi.card(context);
        forceBlink = new Switch(context);
        forceBlink.setText("氮气补丁 · 强制紫闪");
        forceBlink.setTextColor(AppUi.TEXT);
        forceBlink.setTextSize(17);
        forceBlink.setTypeface(null, Typeface.BOLD);
        forceBlink.setSwitchPadding(dp(12));
        forceBlink.setMinHeight(dp(48));
        forceBlink.setChecked(false);
        card.addView(forceBlink, new LinearLayout.LayoutParams(-1, -2));
        card.addView(note(context, "原厂控制器建议保持关闭，沿用基础包的灯效逻辑。"));
        card.addView(note(context, "开启后，仪表按控制器上报的母线电流强制触发两侧紫闪。第三方控制器即使没有氮气功能，只要上报兼容的电流和挡位数据，也能触发灯效。补丁不改变动力。"));

        thresholds = AppUi.column(context);
        thresholds.addView(AppUi.space(context, 18));
        thresholds.addView(AppUi.divider(context));
        thresholds.addView(AppUi.space(context, 16));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(AppUi.text(context, "强制触发阈值", 15, AppUi.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        enterValue = AppUi.text(context, "", 26, AppUi.ACCENT);
        enterValue.setTypeface(null, Typeface.BOLD);
        row.addView(enterValue);
        thresholds.addView(row);
        thresholds.addView(AppUi.space(context, 10));

        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        minus = stepButton(context, "−", "降低 1 安培", -1);
        plus = stepButton(context, "+", "提高 1 安培", 1);
        controls.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        slider = new UiSlider(context);
        slider.setRange(F90mNitroPatcher.UI_MIN_ENTER_AMPS, F90mNitroPatcher.UI_MAX_ENTER_AMPS);
        slider.setOnValueChangedListener(value -> setEnterAmps(Math.round(value)));
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(0, dp(48), 1);
        sliderLp.setMargins(dp(8), 0, dp(8), 0);
        controls.addView(slider, sliderLp);
        controls.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        thresholds.addView(controls);
        exitValue = AppUi.text(context, "", 14, AppUi.TEXT);
        exitValue.setLineSpacing(dp(4), 1);
        exitValue.setPadding(0, dp(14), 0, 0);
        thresholds.addView(exitValue);
        thresholds.addView(note(context, "可调范围 " + F90mNitroPatcher.UI_MIN_ENTER_AMPS + "–"
                + F90mNitroPatcher.UI_MAX_ENTER_AMPS + " A。退出阈值自动取触发值的 " + F90mNitroPatcher.EXIT_PERCENT
                + "%。等于阈值时保持原状态。沿用原灯带闪烁周期。"));
        card.addView(thresholds);
        body.addView(card);

        body.addView(AppUi.space(context, 16));
        body.addView(AppUi.text(context, "本次写入 · DIS v2.5.11", 15, AppUi.TEXT));
        body.addView(note(context, "开关仅决定本次固件内容，写入成功后生效。关闭后重新写入可移除强制紫闪，仍保留表显解锁。"));
        body.addView(note(context, "基于内置第三方解速固件；内置 V2.5.11 原厂恢复固件尚未实车验证。老款 FZMix 和原厂控制器尚未实测。不同控制器的电流上报倍率可能不同。"));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        next = AppUi.button(context, "", true);
        root.addView(next, new LinearLayout.LayoutParams(-1, -2));
        forceBlink.setOnCheckedChangeListener((button, enabled) -> refresh());
        next.setOnClickListener(v -> {
            next.setEnabled(false);
            F90mNitroPatcher.Options options = new F90mNitroPatcher.Options(forceBlink.isChecked(), enterAmps);
            dismiss();
            listener.onConfirm(options);
        });
        setContentView(root);
        setCanceledOnTouchOutside(false);
        refresh();
    }

    private TextView note(Context context, String message) {
        TextView text = AppUi.text(context, message, 13, AppUi.MUTED);
        text.setLineSpacing(dp(4), 1);
        text.setPadding(0, dp(8), 0, 0);
        return text;
    }

    private TextView stepButton(Context context, String label, String description, int step) {
        TextView button = AppUi.button(context, label, false);
        button.setPadding(0, 0, 0, 0);
        button.setTextSize(20);
        button.setContentDescription(description);
        button.setOnClickListener(v -> setEnterAmps(enterAmps + step));
        return button;
    }

    private void setEnterAmps(int value) {
        enterAmps = Math.max(F90mNitroPatcher.UI_MIN_ENTER_AMPS,
                Math.min(F90mNitroPatcher.UI_MAX_ENTER_AMPS, value));
        refresh();
    }

    private void refresh() {
        boolean enabled = forceBlink.isChecked();
        thresholds.setVisibility(enabled ? View.VISIBLE : View.GONE);
        next.setText(enabled ? "下一步 · 表显解锁 + 强制紫闪" : "下一步 · 仅表显解锁");
        if (!enabled) return;
        F90mNitroPatcher.Options options = new F90mNitroPatcher.Options(true, enterAmps);
        slider.setValue(enterAmps);
        slider.setContentDescription("强制触发阈值 " + options.enterLabel());
        minus.setEnabled(enterAmps > F90mNitroPatcher.UI_MIN_ENTER_AMPS);
        plus.setEnabled(enterAmps < F90mNitroPatcher.UI_MAX_ENTER_AMPS);
        enterValue.setText(options.enterLabel());
        exitValue.setText("2/3 挡高于 " + options.enterLabel() + " 触发，低于 " + options.exitLabel() + " 退出。");
    }

    @Override
    public void show() {
        Window window = getWindow();
        if (window != null) window.setWindowAnimations(R.style.AppPageDialogAnimation);
        super.show();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(AppUi.BG);
            window.setNavigationBarColor(AppUi.BG);
        }
    }

    private int dp(float value) {
        return AppUi.dp(getContext(), value);
    }
}
