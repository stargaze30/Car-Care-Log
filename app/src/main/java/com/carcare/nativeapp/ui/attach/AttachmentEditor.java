package com.carcare.nativeapp.ui.attach;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.databinding.DialogPhotoBinding;
import com.carcare.nativeapp.databinding.ItemAudioRowBinding;
import com.carcare.nativeapp.databinding.RecordEditorBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.ui.common.Ui;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 증상 입력창의 "사진·녹음" 칸 (record_editor.xml의 attachmentFields).
 *
 * <p>새로 찍은 사진·녹음은 저장 전까지 임시 폴더(pending/)에 두고, 저장을 누르면 기록과 함께 확정됩니다
 * ({@link #added()}, {@link #removedIds()} → CarRepository.saveEntryWithAttachments).
 * 취소하면 {@link #discardPending()}로 임시 파일을 지웁니다.
 *
 * <p>카메라·앨범·마이크 권한 요청은 Fragment만 할 수 있어서 {@link Host}(RecordEditorDialog)에 맡깁니다.
 */
public class AttachmentEditor {
    public static final int MAX_PHOTOS = 6;
    public static final int MAX_AUDIOS = 3;

    /** 입력창(Fragment)이 대신 해 줄 일. */
    public interface Host {
        /** CameraActivity를 열어 fileName으로 사진 저장. */
        void takePhoto(String fileName);

        /** 사진 선택기(앨범) 열기. */
        void pickPhoto();

        /** 마이크 권한 확인 후 {@link #startRecording()} 호출. */
        void startRecordingWithPermission();

        /** 저장하고 증상 리포트 만들기. */
        void makeReport();
    }

    private static final String STATE_ITEMS = "attachments.items";
    private static final String STATE_ADDED = "attachments.added";
    private static final String STATE_REMOVED = "attachments.removed";

    private final Context context;
    private final RecordEditorBinding form;
    private final AttachmentFiles files;
    private final Host host;
    /** 화면에 보이는 첨부 (기존 + 새로 추가, 순서대로). */
    private final List<Attachment> items = new ArrayList<>();
    /** 이번 입력창에서 새로 추가한 첨부 id (파일이 pending/에 있음). */
    private final Set<String> addedIds = new HashSet<>();
    /** 이번 입력창에서 뺀 기존 첨부 id. */
    private final List<String> removedIds = new ArrayList<>();

    private final AudioRecorder recorder = new AudioRecorder();
    private final AudioPlayer player = new AudioPlayer();
    /** 녹음 시간을 0.5초마다 버튼에 표시 (W6: 메인 Looper에 연결된 Handler). */
    private final Handler ticker = new Handler(Looper.getMainLooper());
    @Nullable private Attachment recording;

    public AttachmentEditor(Context context, RecordEditorBinding form, AttachmentFiles files, Host host,
                            List<Attachment> existing, @Nullable Bundle savedState) {
        this.context = context;
        this.form = form;
        this.files = files;
        this.host = host;
        if (savedState != null && savedState.containsKey(STATE_ITEMS)) {
            restore(savedState); // 화면 회전: 입력 중이던 첨부 그대로
        } else {
            items.addAll(existing);
        }
        form.takePhoto.setOnClickListener(v -> host.takePhoto(Ids.newId() + ".jpg"));
        form.pickPhoto.setOnClickListener(v -> host.pickPhoto());
        form.record.setOnClickListener(v -> {
            if (recorder.isRecording()) stopRecording();
            else host.startRecordingWithPermission();
        });
        form.makeReport.setOnClickListener(v -> host.makeReport());
        render();
    }

    // ---------------------------------------------------------------- 추가

    /** CameraActivity가 사진을 저장했을 때. */
    public void onPhotoTaken(String fileName) {
        add(Attachment.PHOTO, fileName, 0);
    }

    /** 앨범에서 고른 사진: 앱 폴더로 줄여서 복사 (시간이 걸려 백그라운드 스레드에서, W6). */
    public void onPhotoPicked(Uri uri) {
        String fileName = Ids.newId() + ".jpg";
        File out = files.newPending(fileName);
        new Thread(() -> {
            try {
                Photos.copyScaled(context.getContentResolver(), uri, out);
                ticker.post(() -> add(Attachment.PHOTO, fileName, 0));
            } catch (IOException | RuntimeException e) {
                ticker.post(() -> toast("사진을 가져오지 못했어요."));
            }
        }).start();
    }

    /** 마이크 권한을 받은 뒤 Host가 부릅니다. */
    public void startRecording() {
        if (recorder.isRecording() || count(Attachment.AUDIO) >= MAX_AUDIOS) return;
        player.stop();
        String fileName = Ids.newId() + ".m4a";
        try {
            recorder.start(context, files.newPending(fileName), this::stopRecording);
        } catch (IOException e) {
            toast(e.getMessage());
            return;
        }
        recording = newAttachment(Attachment.AUDIO, fileName, 0);
        ticker.post(tick);
        render();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!recorder.isRecording()) return;
            form.record.setText("정지 " + duration(recorder.elapsedMs()));
            ticker.postDelayed(this, 500);
        }
    };

    /** 녹음 끝: 1초 미만이면 버림. */
    public void stopRecording() {
        if (recording == null) return;
        ticker.removeCallbacks(tick);
        long durationMs = recorder.stop();
        Attachment done = recording;
        recording = null;
        if (durationMs < 1000) {
            files.discardPending(done.fileName);
            toast("녹음이 너무 짧아요.");
        } else {
            done.durationMs = durationMs;
            items.add(done);
            addedIds.add(done.id);
        }
        render();
    }

    private void add(String kind, String fileName, long durationMs) {
        Attachment a = newAttachment(kind, fileName, durationMs);
        items.add(a);
        addedIds.add(a.id);
        render();
    }

    private static Attachment newAttachment(String kind, String fileName, long durationMs) {
        Attachment a = new Attachment();
        a.id = Ids.newId();
        a.kind = kind;
        a.fileName = fileName;
        a.durationMs = durationMs;
        return a;
    }

    // ---------------------------------------------------------------- 빼기

    private void remove(Attachment a) {
        if (a.id.equals(player.playingKey())) player.stop();
        items.remove(a);
        if (addedIds.remove(a.id)) files.discardPending(a.fileName);
        else removedIds.add(a.id);
        render();
    }

    // ---------------------------------------------------------------- 화면

    private void render() {
        form.photoRow.removeAllViews();
        form.audioList.removeAllViews();
        int photoNumber = 0;
        int audioNumber = 0;
        for (Attachment a : items) {
            if (a.isPhoto()) addThumb(a, ++photoNumber);
            else addAudioRow(a, ++audioNumber);
        }
        Ui.visible(form.photoScroll, photoNumber > 0);
        boolean recordingNow = recorder.isRecording();
        form.takePhoto.setEnabled(!recordingNow && photoNumber < MAX_PHOTOS);
        form.pickPhoto.setEnabled(!recordingNow && photoNumber < MAX_PHOTOS);
        form.record.setEnabled(recordingNow || audioNumber < MAX_AUDIOS);
        form.record.setText(recordingNow ? "정지 " + duration(recorder.elapsedMs()) : "녹음");
        form.record.setIconResource(recordingNow ? R.drawable.ic_stop : R.drawable.ic_mic);
    }

    private void addThumb(Attachment a, int number) {
        ImageView thumb = (ImageView) LayoutInflater.from(context).inflate(R.layout.item_photo_thumb, form.photoRow, false);
        Bitmap bitmap = Photos.load(file(a), 256);
        if (bitmap != null) thumb.setImageBitmap(bitmap);
        thumb.setContentDescription("사진 " + number + ", 눌러서 크게 보기");
        thumb.setOnClickListener(v -> showPhoto(a, number));
        form.photoRow.addView(thumb);
    }

    private void showPhoto(Attachment a, int number) {
        DialogPhotoBinding view = DialogPhotoBinding.inflate(LayoutInflater.from(context));
        Bitmap bitmap = Photos.load(file(a), 1600);
        if (bitmap != null) view.photo.setImageBitmap(bitmap);
        new MaterialAlertDialogBuilder(context)
                .setTitle("사진 " + number)
                .setView(view.getRoot())
                .setNeutralButton("삭제", (d, w) -> remove(a))
                .setPositiveButton("닫기", null)
                .show();
    }

    private void addAudioRow(Attachment a, int number) {
        ItemAudioRowBinding row = ItemAudioRowBinding.inflate(LayoutInflater.from(context), form.audioList, true);
        row.label.setText("녹음 " + number + " · " + duration(a.durationMs));
        boolean playing = a.id.equals(player.playingKey());
        MaterialButton play = row.play;
        play.setText(playing ? "멈춤" : "듣기");
        play.setIconResource(playing ? R.drawable.ic_stop : R.drawable.ic_play);
        play.setOnClickListener(v -> {
            if (a.id.equals(player.playingKey())) {
                player.stop();
            } else {
                try {
                    player.play(a.id, file(a), this::render);
                } catch (IOException e) {
                    toast("녹음을 재생하지 못했어요.");
                }
            }
            render();
        });
        row.remove.setOnClickListener(v -> remove(a));
    }

    private File file(Attachment a) {
        return addedIds.contains(a.id) ? files.pendingFile(a.fileName) : files.file(a.fileName);
    }

    /** 0:07, 1:00 */
    public static String duration(long ms) {
        long seconds = Math.round(ms / 1000.0);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private int count(String kind) {
        int n = 0;
        for (Attachment a : items) if (a.kind.equals(kind)) n++;
        return n;
    }

    private void toast(String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- 저장·취소

    /** 저장할 새 첨부 (순서 포함). */
    public List<Attachment> added() {
        stopRecording(); // 녹음 중에 저장을 누르면 거기까지 저장
        List<Attachment> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Attachment a = items.get(i);
            a.orderIndex = i;
            if (addedIds.contains(a.id)) result.add(a);
        }
        return result;
    }

    public List<String> removedIds() {
        return new ArrayList<>(removedIds);
    }

    /** 입력창이 닫힐 때: 녹음·재생 멈추기. */
    public void release() {
        ticker.removeCallbacksAndMessages(null);
        if (recording != null) {
            recorder.stop();
            files.discardPending(recording.fileName);
            recording = null;
        }
        recorder.release();
        player.stop();
    }

    /** 저장하지 않고 닫을 때: 이번에 만든 임시 파일 지우기. */
    public void discardPending() {
        for (Attachment a : items) if (addedIds.contains(a.id)) files.discardPending(a.fileName);
    }

    /** 화면 회전 대비: 목록을 "id|kind|fileName|duration|orderIndex" 문자열로 저장. */
    public void saveState(Bundle out) {
        ArrayList<String> encoded = new ArrayList<>();
        for (Attachment a : items) {
            encoded.add(a.id + "|" + a.kind + "|" + a.fileName + "|" + a.durationMs + "|" + a.orderIndex);
        }
        out.putStringArrayList(STATE_ITEMS, encoded);
        out.putStringArrayList(STATE_ADDED, new ArrayList<>(addedIds));
        out.putStringArrayList(STATE_REMOVED, new ArrayList<>(removedIds));
    }

    private void restore(Bundle in) {
        List<String> encoded = in.getStringArrayList(STATE_ITEMS);
        if (encoded != null) {
            for (String line : encoded) {
                String[] p = line.split("\\|", -1);
                Attachment a = newAttachment(p[1], p[2], Long.parseLong(p[3]));
                a.id = p[0];
                a.orderIndex = Integer.parseInt(p[4]);
                items.add(a);
            }
        }
        List<String> added = in.getStringArrayList(STATE_ADDED);
        if (added != null) addedIds.addAll(added);
        List<String> removed = in.getStringArrayList(STATE_REMOVED);
        if (removed != null) removedIds.addAll(removed);
    }
}
