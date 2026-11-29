package com.carcare.nativeapp.ui.attach;

import android.media.MediaPlayer;
import androidx.annotation.Nullable;
import java.io.File;
import java.io.IOException;

/** 녹음 듣기 (MediaPlayer). 한 번에 하나만 재생합니다. */
public class AudioPlayer {
    private MediaPlayer player;
    @Nullable private String playingKey;

    /** 지금 재생 중인 녹음 (Attachment.id). 없으면 null. */
    @Nullable
    public String playingKey() {
        return playingKey;
    }

    /** 재생 시작. 다른 녹음이 재생 중이면 멈추고 바꿉니다. onDone은 끝까지 들었을 때. */
    public void play(String key, File file, Runnable onDone) throws IOException {
        stop();
        player = new MediaPlayer();
        player.setDataSource(file.getPath());
        player.setOnCompletionListener(mp -> {
            stop();
            onDone.run();
        });
        player.prepare();
        player.start();
        playingKey = key;
    }

    public void stop() {
        playingKey = null;
        if (player == null) return;
        player.release();
        player = null;
    }
}
