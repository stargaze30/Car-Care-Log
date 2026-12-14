package com.carcare.nativeapp.ui.attach;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 사진 파일 다루기: 작게 읽기(미리보기·PDF), 앨범 사진을 앱 폴더로 복사.
 * 휴대폰 사진은 "돌려서 보라"는 표시(EXIF)만 있고 실제로는 누워 있는 경우가 많아, 읽을 때 그 방향대로 돌립니다.
 */
public final class Photos {
    private Photos() {}

    /** 앨범에서 고른 사진을 긴 변 1600px JPG로 줄여서 저장. 큰 원본을 그대로 복사하지 않습니다. */
    public static void copyScaled(ContentResolver resolver, Uri source, File out) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(source)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, 1600);
        Bitmap bitmap;
        try (InputStream in = resolver.openInputStream(source)) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) throw new IOException("사진을 읽지 못했어요.");
        int rotation;
        try (InputStream in = resolver.openInputStream(source)) {
            rotation = in == null ? 0 : new ExifInterface(in).getRotationDegrees();
        }
        Bitmap result = onWhite(fit(rotate(bitmap, rotation), 1600));
        try (FileOutputStream fos = new FileOutputStream(out)) {
            result.compress(Bitmap.CompressFormat.JPEG, 85, fos);
        }
    }

    /** 긴 변이 maxPx 정도가 되도록 작게 읽고, 방향(EXIF)대로 돌린 Bitmap. 못 읽으면 null. */
    @Nullable
    public static Bitmap load(File file, int maxPx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        if (bounds.outWidth <= 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxPx);
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(), options);
        if (bitmap == null) return null;
        int rotation = 0;
        try {
            rotation = new ExifInterface(file).getRotationDegrees();
        } catch (IOException ignored) {
            // 방향 정보가 없으면 그대로
        }
        return rotate(bitmap, rotation);
    }

    /**
     * 투명한 부분이 있는 그림(PNG 캡처 등)은 흰 바탕 위에 올립니다.
     * JPG에는 투명이 없어 그대로 저장하면 투명 부분이 검게 변해, 검은 글씨가 안 보이게 됩니다.
     */
    private static Bitmap onWhite(Bitmap bitmap) {
        if (!bitmap.hasAlpha()) return bitmap;
        Bitmap white = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        white.eraseColor(Color.WHITE);
        new Canvas(white).drawBitmap(bitmap, 0, 0, null);
        return white;
    }

    /** 2의 거듭제곱으로 줄이는 비율 (BitmapFactory 규칙). */
    static int sampleSize(int width, int height, int maxPx) {
        int sample = 1;
        while (Math.max(width, height) / (sample * 2) >= maxPx) sample *= 2;
        return sample;
    }

    private static Bitmap rotate(Bitmap bitmap, int degrees) {
        if (degrees == 0) return bitmap;
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
    }

    private static Bitmap fit(Bitmap bitmap, int maxPx) {
        int longSide = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (longSide <= maxPx) return bitmap;
        float scale = (float) maxPx / longSide;
        return Bitmap.createScaledBitmap(bitmap, Math.round(bitmap.getWidth() * scale),
                Math.round(bitmap.getHeight() * scale), true);
    }
}
