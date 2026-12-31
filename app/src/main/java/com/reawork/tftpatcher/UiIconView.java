package com.reawork.tftpatcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Resolution-independent line icons drawn in the app's visual language. */
final class UiIconView extends View {
    private final Paint paint = new Paint(3);
    private final String name;
    private int color;

    UiIconView(Context context, String name, int color) {
        super(context); this.name = name; this.color = color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void setColor(int color) { this.color = color; invalidate(); }
    @Override public void setOnClickListener(OnClickListener listener) {
        super.setOnClickListener(listener);
        setImportantForAccessibility(listener == null
                ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_YES);
        setFocusable(listener != null);
        if (listener != null) AppMotion.pressFeedback(this);
    }
    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(resolveSize(AppUi.dp(getContext(), 24), width), resolveSize(AppUi.dp(getContext(), 24), height));
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        float availableWidth = Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight());
        float availableHeight = Math.max(0, getHeight() - getPaddingTop() - getPaddingBottom());
        float edge = Math.min(availableWidth, availableHeight);
        canvas.translate(getPaddingLeft() + (availableWidth - edge) / 2,
                getPaddingTop() + (availableHeight - edge) / 2);
        canvas.scale(edge / 24f, edge / 24f);
        paint.setStyle(Paint.Style.STROKE); paint.setColor(color);
        paint.setStrokeWidth(1.65f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
        switch (name) {
            case "back": path(canvas, 14.5f, 5, 7.5f, 12, 14.5f, 19); break;
            case "chevron": case "next": case "arrow-right": path(canvas, 9, 5.5f, 15.5f, 12, 9, 18.5f); break;
            case "chevron-down": path(canvas, 5.5f, 9, 12, 15.5f, 18.5f, 9); break;
            case "close": line(canvas, 6, 6, 18, 18); line(canvas, 18, 6, 6, 18); break;
            case "check": path(canvas, 5, 12, 10, 17, 19, 7); break;
            case "search": canvas.drawCircle(10.5f, 10.5f, 6, paint); line(canvas, 15, 15, 20, 20); break;
            case "bluetooth": path(canvas, 8, 7, 17, 16, 12, 21, 12, 3, 17, 8, 8, 17); break;
            case "display":
                canvas.drawRoundRect(new RectF(3, 5, 21, 17), 2.5f, 2.5f, paint);
                line(canvas, 12, 17, 12, 20);
                line(canvas, 8, 20, 16, 20);
                break;
            case "vehicle": case "scooter": case "home":
                canvas.drawCircle(5.5f, 17.5f, 3, paint); canvas.drawCircle(18.5f, 17.5f, 3, paint);
                path(canvas, 5.5f, 17.5f, 12, 17.5f, 15.5f, 6, 18.5f, 17.5f);
                line(canvas, 13, 6, 18, 6); break;
            case "firmware": case "chip": case "board":
                canvas.drawRoundRect(new RectF(6, 6, 18, 18), 3, 3, paint);
                canvas.drawRoundRect(new RectF(9, 9, 15, 15), 1, 1, paint);
                for (int a = 9; a < 17; a += 6) { line(canvas, a, 3, a, 6); line(canvas, a, 18, a, 21); line(canvas, 3, a, 6, a); line(canvas, 18, a, 21, a); } break;
            case "light":
                canvas.drawArc(new RectF(6, 3, 18, 15), 0, 180, false, paint);
                canvas.drawArc(new RectF(6, 3, 18, 15), 180, 180, false, paint);
                path(canvas, 7.5f, 13, 9, 17, 15, 17, 16.5f, 13); line(canvas, 10, 20, 14, 20); break;
            case "info":
                canvas.drawCircle(12, 12, 9, paint); line(canvas, 12, 10.5f, 12, 17); line(canvas, 12, 7, 12, 7.2f); break;
            case "people": case "users":
                canvas.drawCircle(9, 8, 3, paint); canvas.drawArc(new RectF(2, 12, 16, 23), 180, 180, false, paint);
                canvas.drawArc(new RectF(13, 5, 20, 11), -80, 160, false, paint); canvas.drawArc(new RectF(13, 13, 23, 22), 210, 145, false, paint); break;
            case "link":
                canvas.drawRoundRect(new RectF(3, 8, 14, 15), 3.5f, 3.5f, paint);
                canvas.drawRoundRect(new RectF(10, 8, 21, 15), 3.5f, 3.5f, paint); break;
            case "download":
                path(canvas, 7, 10, 12, 15, 17, 10); line(canvas, 12, 3, 12, 15); path(canvas, 4, 16, 4, 21, 20, 21, 20, 16); break;
            case "upload":
                path(canvas, 7, 8, 12, 3, 17, 8); line(canvas, 12, 3, 12, 15); path(canvas, 4, 16, 4, 21, 20, 21, 20, 16); break;
            case "shield":
                path(canvas, 12, 2.5f, 20, 6, 19, 14, 16, 18.5f, 12, 21.5f, 8, 18.5f, 5, 14, 4, 6, 12, 2.5f);
                path(canvas, 8, 12, 11, 15, 16, 9); break;
            case "settings":
                canvas.drawCircle(12, 12, 7, paint); canvas.drawCircle(12, 12, 2.5f, paint);
                for (int a = 0; a < 8; a++) { double angle = a * Math.PI / 4; line(canvas, 12 + (float)Math.cos(angle)*7, 12 + (float)Math.sin(angle)*7, 12 + (float)Math.cos(angle)*10, 12 + (float)Math.sin(angle)*10); } break;
            default: canvas.drawCircle(12, 12, 8, paint);
        }
        canvas.restore();
    }
    private void line(Canvas c, float x, float y, float x2, float y2) { c.drawLine(x, y, x2, y2, paint); }
    private void path(Canvas c, float... points) { Path path = new Path(); path.moveTo(points[0], points[1]); for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]); c.drawPath(path, paint); }
}
