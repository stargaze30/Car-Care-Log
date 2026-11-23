package com.carcare.nativeapp.data.backup;

import android.content.ContentResolver;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** 시스템 파일 선택기로 고른 파일(Uri)을 읽고 씁니다. 백그라운드 스레드에서 호출하세요. */
public final class BackupFiles {
    private BackupFiles() {}

    public static void writeText(ContentResolver resolver, Uri uri, String text) throws IOException {
        try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException("파일을 열 수 없습니다.");
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** 10MB를 넘으면 중간에 멈추고 오류를 냅니다. */
    public static String readText(ContentResolver resolver, Uri uri) throws IOException {
        try (InputStream in = resolver.openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("파일을 열 수 없습니다.");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > BackupCodec.MAX_BYTES) throw new IOException("백업 파일은 10MB 이하여야 합니다.");
            }
            return out.toString("UTF-8");
        }
    }
}
