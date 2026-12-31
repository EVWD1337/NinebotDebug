package com.reawork.tftpatcher;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;

import java.io.IOException;
import java.io.InputStream;

final class TftWallpaperImage {
    private TftWallpaperImage() { }

    static byte[] read(ContentResolver resolver, Uri uri) throws IOException {
        Bitmap source = decode(resolver, uri);
        if (source == null) throw new IOException("无法读取这张图片。");
        try {
            return read(source, 0.5f * source.getWidth(), 0.5f * source.getHeight(), 1f);
        } finally {
            source.recycle();
        }
    }

    static byte[] read(ContentResolver resolver, Uri uri, float centerX, float centerY,
                       float zoom) throws IOException {
        Bitmap source = decode(resolver, uri);
        if (source == null) throw new IOException("无法读取这张图片。");
        try {
            return read(source, centerX, centerY, zoom);
        } finally {
            source.recycle();
        }
    }

    static byte[] read(Bitmap source, float centerX, float centerY, float zoom) {
        int width = TftWallpaperProtocol.WIDTH;
        int height = TftWallpaperProtocol.HEIGHT;
        Bitmap scaled = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(scaled);
            canvas.drawColor(Color.BLACK);
            float scale = Math.max((float) width / source.getWidth(), (float) height / source.getHeight())
                    * Math.max(1f, zoom);
            float left = width * 0.5f - centerX * scale;
            float top = height * 0.5f - centerY * scale;
            canvas.drawBitmap(source, null,
                    new RectF(left, top, left + source.getWidth() * scale, top + source.getHeight() * scale),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            int[] pixels = new int[width * height];
            scaled.getPixels(pixels, 0, width, 0, 0, width, height);
            return TftWallpaperProtocol.pack(pixels);
        } finally {
            scaled.recycle();
        }
    }

    static Bitmap preview(ContentResolver resolver, Uri uri) throws IOException {
        Bitmap bitmap = decode(resolver, uri);
        if (bitmap == null) throw new IOException("无法读取这张图片。");
        return bitmap;
    }

    private static Bitmap decode(ContentResolver resolver, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetSampleSize(sampleSize(info.getSize().getWidth(), info.getSize().getHeight()));
            });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
        options.inJustDecodeBounds = false;
        Bitmap bitmap;
        try (InputStream stream = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(stream, null, options);
        }
        if (bitmap == null) return null;
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream stream = resolver.openInputStream(uri)) {
            if (stream != null) {
                orientation = new ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, orientation);
            }
        } catch (IOException ignored) {
            // Some bitmap formats do not store EXIF metadata.
        }
        Matrix transform = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: transform.setScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_180: transform.setRotate(180); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL: transform.setScale(1, -1); break;
            case ExifInterface.ORIENTATION_TRANSPOSE: transform.setRotate(90); transform.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_90: transform.setRotate(90); break;
            case ExifInterface.ORIENTATION_TRANSVERSE: transform.setRotate(-90); transform.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_270: transform.setRotate(-90); break;
            default: return bitmap;
        }
        Bitmap corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, false);
        if (corrected != bitmap) bitmap.recycle();
        return corrected;
    }

    private static int sampleSize(int width, int height) {
        int sample = 1;
        while (Math.max(width, height) / sample > 2048
                || (width / (sample * 2) >= TftWallpaperProtocol.WIDTH * 2
                && height / (sample * 2) >= TftWallpaperProtocol.HEIGHT * 2)) {
            sample *= 2;
        }
        return sample;
    }
}
