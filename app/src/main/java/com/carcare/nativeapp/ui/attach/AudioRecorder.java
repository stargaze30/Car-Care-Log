package com.carcare.nativeapp.ui.attach;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;

/**
 * 증상 소리 녹음 (MediaRecorder). 마이크 → AAC(.m4a) 파일.
 * RECORD_AUDIO 권한은 부르는 쪽에서 먼저 받아야 합니다.
 */
public class AudioRecorder {
    /** 한 번에 최대 1분. 이상한 소리를 남기기엔 충분하고 파일도 작습니다(약 0.7MB). */
    public static final int MAX_DURATION_MS = 60_000;

    private MediaRecorder recorder;
    private long startedAt;

    public boolean isRecording() {
        return recorder != null;
    }

    /** 녹음 시작. onMaxReached는 1분이 되면 불립니다(그때 stop()을 부르세요). */
    @SuppressWarnings("deprecation") // Android 12 미만은 인자 없는 생성자만 있음
    public void start(Context context, File out, Runnable onMaxReached) throws IOException {
        recorder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? new MediaRecorder(context) : new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioSamplingRate(44_100);
        recorder.setAudioEncodingBitRate(96_000);
        recorder.setMaxDuration(MAX_DURATION_MS);
        recorder.setOutputFile(out.getPath());
        recorder.setOnInfoListener((mr, what, extra) -> {
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached.run();
        });
        try {
            recorder.prepare();
            recorder.start();
        } catch (IOException | RuntimeException e) {
            release();
            throw new IOException("녹음을 시작하지 못했어요.", e);
        }
        startedAt = SystemClock.elapsedRealtime();
    }

    /** 지금까지 녹음한 시간(밀리초). */
    public long elapsedMs() {
        return recorder == null ? 0 : SystemClock.elapsedRealtime() - startedAt;
    }

    /** 녹음을 끝내고 길이(밀리초)를 돌려줍니다. 너무 짧아 저장되지 않았으면 -1. */
    public long stop() {
        if (recorder == null) return -1;
        long duration = Math.min(MAX_DURATION_MS, elapsedMs());
        try {
            recorder.stop();
        } catch (RuntimeException e) {
            duration = -1; // 시작하자마자 멈추면 파일이 만들어지지 않음
        }
        release();
        return duration;
    }

    public void release() {
        if (recorder == null) return;
        recorder.release();
        recorder = null;
    }
}
