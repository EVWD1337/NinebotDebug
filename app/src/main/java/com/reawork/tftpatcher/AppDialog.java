package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/** Application-owned sheet for confirmations, options and messages. */
final class AppDialog extends Dialog {
    static final int BUTTON_POSITIVE = DialogInterface.BUTTON_POSITIVE;
    static final int BUTTON_NEGATIVE = DialogInterface.BUTTON_NEGATIVE;
    static final int BUTTON_NEUTRAL = DialogInterface.BUTTON_NEUTRAL;
    private final Map<Integer, TextView> buttons = new HashMap<>();
    private final TextView messageView;
    private final ScrollView contentScroll;
    private boolean selectionCommitted;

    private AppDialog(Builder builder) {
        super(builder.context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Context context = getContext();
        LinearLayout root = AppUi.column(context);
        root.setPadding(dp(24), dp(12), dp(24), dp(24));
        root.setBackground(AppUi.shape(context, AppUi.SURFACE, 0, 28));
        android.view.View grip = new android.view.View(context);
        grip.setBackground(AppUi.shape(context, 0xFF4A515D, 0, 4));
        LinearLayout.LayoutParams gripLp = new LinearLayout.LayoutParams(dp(34), dp(4));
        gripLp.gravity = Gravity.CENTER_HORIZONTAL;
        gripLp.bottomMargin = dp(22);
        root.addView(grip, gripLp);
        LinearLayout content = AppUi.column(context);
        if (builder.title != null) {
            TextView title = AppUi.text(context, builder.title, 22, AppUi.TEXT);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            content.addView(title, new LinearLayout.LayoutParams(-1, -2));
            content.addView(AppUi.space(context, 12));
        }
        LinearLayout body = AppUi.column(context);
        messageView = AppUi.text(context, builder.message, 14, AppUi.MUTED);
        messageView.setLineSpacing(dp(5), 1);
        messageView.setVisibility(builder.message == null ? View.GONE : View.VISIBLE);
        body.addView(messageView, new LinearLayout.LayoutParams(-1, -2));
        if (builder.items != null) {
            for (int i = 0; i < builder.items.length; i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(context);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(58));
                row.setPadding(dp(14), dp(12), dp(14), dp(12));
                boolean selected = builder.singleChoice && i == builder.checked;
                row.setBackground(AppUi.shape(context, selected ? AppUi.SURFACE_ALT : AppUi.SURFACE, 0, 14));
                TextView label = AppUi.text(context, builder.items[i], 15, selected ? AppUi.ACCENT : AppUi.TEXT);
                row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
                UiIconView icon = new UiIconView(context, selected ? "check" : "chevron", selected ? AppUi.ACCENT : AppUi.MUTED);
                row.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
                row.setClickable(true);
                row.setFocusable(true);
                AppMotion.pressFeedback(row);
                row.setOnClickListener(view -> {
                    if (selectionCommitted) return;
                    selectionCommitted = true;
                    row.setBackground(AppUi.shape(context, AppUi.SURFACE_ALT, 0, 14));
                    label.setTextColor(AppUi.ACCENT);
                    icon.setColor(AppUi.ACCENT);
                    AppMotion.selectionFeedback(row);
                    if (builder.itemListener != null) builder.itemListener.onClick(this, index);
                    dismiss();
                });
                body.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        if (builder.contentView != null) {
            body.addView(builder.contentView, new LinearLayout.LayoutParams(-1, -2));
        }
        content.addView(body);
        LinearLayout actions = AppUi.column(context);
        boolean hasButtons = builder.positive != null || builder.negative != null || builder.neutral != null;
        if (hasButtons) {
            content.addView(AppUi.space(context, 24));
            addButton(actions, BUTTON_POSITIVE, builder.positive, builder.positiveListener, true);
            addButton(actions, BUTTON_NEGATIVE, builder.negative, builder.negativeListener, false);
            addButton(actions, BUTTON_NEUTRAL, builder.neutral, builder.neutralListener, false);
            content.addView(actions);
        }
        contentScroll = new CappedScrollView(context);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setFillViewport(false);
        contentScroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(contentScroll, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        setCancelable(builder.cancelable);
        setCanceledOnTouchOutside(builder.cancelable);
        if (builder.cancelListener != null) setOnCancelListener(builder.cancelListener);
    }

    private void addButton(LinearLayout actions, int id, CharSequence label, DialogInterface.OnClickListener listener, boolean accent) {
        if (label == null) return;
        TextView button = AppUi.button(getContext(), label, accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (actions.getChildCount() > 0) lp.topMargin = dp(8);
        actions.addView(button, lp);
        buttons.put(id, button);
        button.setOnClickListener(view -> {
            if (listener != null) listener.onClick(this, id);
            dismiss();
        });
    }

    TextView getButton(int which) { return buttons.get(which); }

    void setMessage(CharSequence value) {
        messageView.setText(value);
        messageView.setVisibility(value == null ? View.GONE : View.VISIBLE);
        contentScroll.post(() -> contentScroll.smoothScrollTo(0, 0));
    }

    private static final class CappedScrollView extends ScrollView {
        private final Rect frame = new Rect();
        CappedScrollView(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            getWindowVisibleDisplayFrame(frame);
            int displayHeight = frame.height() > 0 ? frame.height()
                    : getResources().getDisplayMetrics().heightPixels;
            int limit = Math.max(AppUi.dp(getContext(), 80), displayHeight - AppUi.dp(getContext(), 112));
            if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
                limit = Math.min(limit, MeasureSpec.getSize(heightSpec));
            }
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        }
    }

    @Override public void show() {
        Window window = getWindow();
        if (window != null) window.setWindowAnimations(R.style.AppSheetAnimation);
        super.show();
        window = getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        window.setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels - dp(20), dp(520)), -2);
        WindowManager.LayoutParams params = window.getAttributes();
        params.dimAmount = .6f;
        params.y = dp(10);
        window.setAttributes(params);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    private int dp(float value) { return AppUi.dp(getContext(), value); }

    static final class Builder {
        private final Context context;
        private CharSequence title, message, positive, negative, neutral;
        private View contentView;
        private CharSequence[] items;
        private DialogInterface.OnClickListener positiveListener, negativeListener, neutralListener, itemListener;
        private DialogInterface.OnCancelListener cancelListener;
        private boolean cancelable = true, singleChoice;
        private int checked = -1;
        Builder(Context context) { this.context = context; }
        Builder(Context context, int ignoredTheme) { this(context); }
        Builder setTitle(CharSequence value) { title = value; return this; }
        Builder setMessage(CharSequence value) { message = value; return this; }
        Builder setView(View value) { contentView = value; return this; }
        Builder setPositiveButton(CharSequence text, DialogInterface.OnClickListener listener) { positive = text; positiveListener = listener; return this; }
        Builder setNegativeButton(CharSequence text, DialogInterface.OnClickListener listener) { negative = text; negativeListener = listener; return this; }
        Builder setNeutralButton(CharSequence text, DialogInterface.OnClickListener listener) { neutral = text; neutralListener = listener; return this; }
        Builder setItems(CharSequence[] values, DialogInterface.OnClickListener listener) { items = values; itemListener = listener; singleChoice = false; return this; }
        Builder setSingleChoiceItems(CharSequence[] values, int selected, DialogInterface.OnClickListener listener) { items = values; itemListener = listener; checked = selected; singleChoice = true; return this; }
        Builder setCancelable(boolean value) { cancelable = value; return this; }
        Builder setOnCancelListener(DialogInterface.OnCancelListener value) { cancelListener = value; return this; }
        AppDialog create() { return new AppDialog(this); }
        AppDialog show() { AppDialog dialog = create(); dialog.show(); return dialog; }
    }
}
