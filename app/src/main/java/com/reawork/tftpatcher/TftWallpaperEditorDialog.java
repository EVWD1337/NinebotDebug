package com.reawork.tftpatcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Crop editor for the 120x145 TFT wallpaper slot. */
final class TftWallpaperEditorDialog extends Dialog {
    interface Listener {
        void onConfirm(byte[] image);
        void onCancel();
    }

    private final Bitmap source;
    private final EditorView editor;
    private final Listener listener;
    private boolean completed;

    TftWallpaperEditorDialog(Context context, Bitmap source, Listener listener) {
        super(context);
        this.source = source;
        this.listener = listener;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = AppUi.column(context);
        root.setPadding(AppUi.dp(context, 20), AppUi.dp(context, 14),
                AppUi.dp(context, 20), AppUi.dp(context, 20));
        root.setBackground(AppUi.shape(context, AppUi.SURFACE, 0, 26));

        TextView title = AppUi.text(context, "调整首页背景", 21, AppUi.TEXT);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView hint = AppUi.text(context, "拖动图片，双指缩放 · 预览框外的内容不会上传", 13, AppUi.MUTED);
        hint.setPadding(0, AppUi.dp(context, 8), 0, AppUi.dp(context, 14));
        root.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        editor = new EditorView(context, source);
        root.addView(editor, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, AppUi.dp(context, 14), 0, 0);
        TextView reset = AppUi.button(context, "重置", false);
        reset.setOnClickListener(view -> editor.reset());
        actions.addView(reset, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancel = AppUi.button(context, "取消", false);
        cancel.setOnClickListener(view -> {
            completed = true;
            listener.onCancel();
            dismiss();
        });
        actions.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
        TextView confirm = AppUi.button(context, "使用图片", true);
        confirm.setOnClickListener(view -> {
            completed = true;
            listener.onConfirm(editor.pack());
            dismiss();
        });
        actions.addView(confirm, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        setCancelable(true);
        setCanceledOnTouchOutside(true);
        setOnCancelListener(dialog -> {
            if (!completed) listener.onCancel();
        });
    }

    @Override public void show() {
        super.show();
        Window window = getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int width = Math.min(getContext().getResources().getDisplayMetrics().widthPixels
                - AppUi.dp(getContext(), 20), AppUi.dp(getContext(), 520));
        window.setLayout(width, Math.round(getContext().getResources().getDisplayMetrics().heightPixels * .84f));
        WindowManager.LayoutParams params = window.getAttributes();
        params.dimAmount = .65f;
        window.setAttributes(params);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    @Override protected void onStop() {
        super.onStop();
        if (!completed && isShowing()) return;
    }

    private final class EditorView extends View {
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float baseScale;
        private float zoom = 1f;
        private float offsetX;
        private float offsetY;
        private float downX;
        private float downY;
        private float startOffsetX;
        private float startOffsetY;
        private float startZoom;
        private float startDistance;
        private float startMidX;
        private float startMidY;
        private boolean pinch;

        EditorView(Context context, Bitmap bitmap) {
            super(context);
            setBackgroundColor(Color.BLACK);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(AppUi.dp(context, 1));
            borderPaint.setColor(0x99FFFFFF);
            setFocusable(true);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            baseScale = Math.max((float) width / source.getWidth(), (float) height / source.getHeight());
            clampOffset();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (baseScale <= 0) return;
            canvas.save();
            canvas.translate(getWidth() * .5f + offsetX, getHeight() * .5f + offsetY);
            canvas.scale(baseScale * zoom, baseScale * zoom);
            canvas.drawBitmap(source, -source.getWidth() * .5f, -source.getHeight() * .5f, bitmapPaint);
            canvas.restore();
            canvas.drawRect(.5f, .5f, getWidth() - .5f, getHeight() - .5f, borderPaint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pinch = false;
                    downX = event.getX(); downY = event.getY();
                    startOffsetX = offsetX; startOffsetY = offsetY;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() >= 2) {
                        pinch = true;
                        startDistance = distance(event);
                        startMidX = midpointX(event); startMidY = midpointY(event);
                        startZoom = zoom; startOffsetX = offsetX; startOffsetY = offsetY;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (pinch && event.getPointerCount() >= 2 && startDistance > 1f) {
                        float ratio = distance(event) / startDistance;
                        zoom = Math.max(1f, Math.min(4f, startZoom * ratio));
                        offsetX = startOffsetX + (midpointX(event) - startMidX);
                        offsetY = startOffsetY + (midpointY(event) - startMidY);
                    } else if (!pinch) {
                        offsetX = startOffsetX + event.getX() - downX;
                        offsetY = startOffsetY + event.getY() - downY;
                    }
                    clampOffset(); invalidate(); return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if (event.getPointerCount() <= 2) pinch = false;
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    pinch = false; return true;
                default: return true;
            }
        }

        void reset() { zoom = 1f; offsetX = 0; offsetY = 0; clampOffset(); invalidate(); }

        byte[] pack() {
            float scale = baseScale * zoom;
            float centerX = source.getWidth() * .5f - offsetX / scale;
            float centerY = source.getHeight() * .5f - offsetY / scale;
            return TftWallpaperImage.read(source, centerX, centerY, zoom);
        }

        private void clampOffset() {
            if (baseScale <= 0) return;
            float halfW = source.getWidth() * baseScale * zoom * .5f;
            float halfH = source.getHeight() * baseScale * zoom * .5f;
            offsetX = Math.max(getWidth() * .5f - halfW, Math.min(getWidth() * .5f - halfW + Math.max(0, halfW * 2 - getWidth()), offsetX));
            offsetY = Math.max(getHeight() * .5f - halfH, Math.min(getHeight() * .5f - halfH + Math.max(0, halfH * 2 - getHeight()), offsetY));
        }

        private float distance(MotionEvent event) {
            float dx = event.getX(0) - event.getX(1), dy = event.getY(0) - event.getY(1);
            return (float) Math.sqrt(dx * dx + dy * dy);
        }
        private float midpointX(MotionEvent event) { return (event.getX(0) + event.getX(1)) * .5f; }
        private float midpointY(MotionEvent event) { return (event.getY(0) + event.getY(1)) * .5f; }
    }
}
