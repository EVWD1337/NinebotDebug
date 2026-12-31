package com.reawork.tftpatcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;

/** Preview and crop editor for the TFT wallpaper slot. */
public final class TftWallpaperAdjustActivity extends Activity {
    static final String EXTRA_CENTER_X = "wallpaper_center_x";
    static final String EXTRA_CENTER_Y = "wallpaper_center_y";
    static final String EXTRA_ZOOM = "wallpaper_zoom";

    static boolean openAlbum(Activity owner, int requestCode) {
        Intent album = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                .setType("image/*");
        try {
            owner.startActivityForResult(album, requestCode);
            return true;
        } catch (ActivityNotFoundException error) {
            Intent document = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*");
            try {
                owner.startActivityForResult(document, requestCode);
                return true;
            } catch (ActivityNotFoundException unavailable) {
                return false;
            }
        }
    }

    private WallpaperAdjustView preview;
    private TextView status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(AppUi.BG);
        getWindow().setNavigationBarColor(AppUi.BG);
        Uri uri = getIntent().getData();
        if (uri == null) {
            finish();
            return;
        }

        LinearLayout root = AppUi.column(this);
        root.setBackgroundColor(AppUi.BG);
        root.setPadding(AppUi.dp(this, 16), AppUi.dp(this, 14),
                AppUi.dp(this, 16), AppUi.dp(this, 16));

        TextView title = AppUi.text(this, "调整首页背景", 20, AppUi.TEXT);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 34)));
        status = AppUi.text(this, "正在读取图片…", 13, AppUi.MUTED);
        root.addView(status, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 30)));

        preview = new WallpaperAdjustView();
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView help = AppUi.text(this, "单指拖动 · 双指缩放 · 预览区域就是仪表显示区域", 12, AppUi.MUTED);
        help.setGravity(android.view.Gravity.CENTER);
        root.addView(help, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 34)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = AppUi.button(this, "取消", false);
        TextView reset = AppUi.button(this, "重置", false);
        TextView use = AppUi.button(this, "使用此区域", true);
        actions.addView(cancel, new LinearLayout.LayoutParams(0, AppUi.dp(this, 52), 1f));
        actions.addView(reset, new LinearLayout.LayoutParams(0, AppUi.dp(this, 52), 1f));
        actions.addView(use, new LinearLayout.LayoutParams(0, AppUi.dp(this, 52), 1.35f));
        root.addView(actions);
        cancel.setOnClickListener(v -> finish());
        reset.setOnClickListener(v -> preview.resetView());
        use.setOnClickListener(v -> apply(uri));
        setContentView(root);

        new Thread(() -> {
            try {
                Bitmap bitmap = TftWallpaperImage.preview(getContentResolver(), uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        bitmap.recycle();
                        return;
                    }
                    preview.setBitmap(bitmap);
                    status.setText(bitmap.getWidth() + " × " + bitmap.getHeight());
                });
            } catch (IOException error) {
                runOnUiThread(() -> {
                    status.setText(error.getMessage());
                    use.setEnabled(false);
                });
            }
        }, "tft-wallpaper-preview").start();
    }

    private void apply(Uri uri) {
        if (!preview.ready()) return;
        getIntent().setData(uri);
        getIntent().putExtra(EXTRA_CENTER_X, preview.centerX());
        getIntent().putExtra(EXTRA_CENTER_Y, preview.centerY());
        getIntent().putExtra(EXTRA_ZOOM, preview.zoom());
        setResult(RESULT_OK, getIntent());
        finish();
    }

    @Override
    protected void onDestroy() {
        if (preview != null) preview.release();
        super.onDestroy();
    }

    private final class WallpaperAdjustView extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap bitmap;
        private float centerX;
        private float centerY;
        private float zoom = 1f;
        private float lastX;
        private float lastY;
        private float pinchDistance;
        private float pinchMidX;
        private float pinchMidY;

        WallpaperAdjustView() {
            super(TftWallpaperAdjustActivity.this);
            setBackgroundColor(Color.BLACK);
        }

        void setBitmap(Bitmap value) {
            bitmap = value;
            resetView();
        }

        void resetView() {
            if (bitmap != null) {
                centerX = bitmap.getWidth() * 0.5f;
                centerY = bitmap.getHeight() * 0.5f;
                zoom = 1f;
                invalidate();
            }
        }

        boolean ready() { return bitmap != null && !bitmap.isRecycled(); }
        float centerX() { return centerX; }
        float centerY() { return centerY; }
        float zoom() { return zoom; }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!ready() || getWidth() == 0 || getHeight() == 0) return;
            RectF frame = previewFrame();
            float scale = Math.max(frame.width() / bitmap.getWidth(),
                    frame.height() / bitmap.getHeight()) * zoom;
            float left = frame.centerX() - centerX * scale;
            float top = frame.centerY() - centerY * scale;
            canvas.drawBitmap(bitmap, null,
                    new RectF(left, top, left + bitmap.getWidth() * scale,
                            top + bitmap.getHeight() * scale), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(AppUi.dp(TftWallpaperAdjustActivity.this, 1));
            paint.setColor(0x80FFFFFF);
            canvas.drawRect(frame, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!ready()) return true;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                lastX = event.getX();
                lastY = event.getY();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) {
                pinchDistance = distance(event);
                pinchMidX = midpointX(event);
                pinchMidY = midpointY(event);
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                float scale = displayScale();
                if (event.getPointerCount() >= 2 && pinchDistance > 0) {
                    float current = distance(event);
                    float factor = current / pinchDistance;
                    RectF frame = previewFrame();
                    setZoom(zoom * factor, pinchMidX - frame.centerX(),
                            pinchMidY - frame.centerY(), scale,
                            midpointX(event) - pinchMidX, midpointY(event) - pinchMidY);
                    pinchDistance = current;
                    pinchMidX = midpointX(event);
                    pinchMidY = midpointY(event);
                } else {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    RectF frame = previewFrame();
                    if (frame.contains(event.getX(), event.getY()) || frame.contains(lastX, lastY)) {
                        centerX -= dx / scale;
                        centerY -= dy / scale;
                    }
                    clampCenter();
                    lastX = event.getX();
                    lastY = event.getY();
                    invalidate();
                }
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
                pinchDistance = 0;
                int remaining = event.getActionIndex() == 0 ? 1 : 0;
                if (event.getPointerCount() > remaining) {
                    lastX = event.getX(remaining);
                    lastY = event.getY(remaining);
                }
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                pinchDistance = 0;
                return true;
            }
            return true;
        }

        private float displayScale() {
            RectF frame = previewFrame();
            return Math.max(frame.width() / bitmap.getWidth(),
                    frame.height() / bitmap.getHeight()) * zoom;
        }

        private void setZoom(float value, float focusX, float focusY, float oldScale,
                             float panX, float panY) {
            float next = Math.max(1f, Math.min(6f, value));
            float sourceX = centerX + focusX / oldScale;
            float sourceY = centerY + focusY / oldScale;
            zoom = next;
            float nextScale = displayScale();
            centerX = sourceX - (focusX + panX) / nextScale;
            centerY = sourceY - (focusY + panY) / nextScale;
            clampCenter();
            invalidate();
        }

        private void clampCenter() {
            RectF frame = previewFrame();
            float targetScale = Math.max(frame.width() / bitmap.getWidth(),
                    frame.height() / bitmap.getHeight()) * zoom;
            float halfW = frame.width() / (2f * targetScale);
            float halfH = frame.height() / (2f * targetScale);
            centerX = Math.max(halfW, Math.min(bitmap.getWidth() - halfW, centerX));
            centerY = Math.max(halfH, Math.min(bitmap.getHeight() - halfH, centerY));
        }

        private float distance(MotionEvent event) {
            float dx = event.getX(1) - event.getX(0);
            float dy = event.getY(1) - event.getY(0);
            return (float) Math.hypot(dx, dy);
        }

        private float midpointX(MotionEvent event) { return (event.getX(0) + event.getX(1)) * 0.5f; }
        private float midpointY(MotionEvent event) { return (event.getY(0) + event.getY(1)) * 0.5f; }

        private RectF previewFrame() {
            float aspect = (float) TftWallpaperProtocol.WIDTH / TftWallpaperProtocol.HEIGHT;
            float frameWidth = Math.min(getWidth(), getHeight() * aspect);
            float frameHeight = frameWidth / aspect;
            float left = (getWidth() - frameWidth) * 0.5f;
            float top = (getHeight() - frameHeight) * 0.5f;
            return new RectF(left, top, left + frameWidth, top + frameHeight);
        }

        void release() {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            bitmap = null;
        }
    }
}
