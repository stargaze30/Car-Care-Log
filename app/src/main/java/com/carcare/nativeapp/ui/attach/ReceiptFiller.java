package com.carcare.nativeapp.ui.attach;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import androidx.annotation.Nullable;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.databinding.DialogPhotoBinding;
import com.carcare.nativeapp.databinding.RecordEditorBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.ReceiptParser;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 정비 입력창의 "영수증으로 채우기" 칸 (record_editor.xml의 receiptFields, 차별점 D).
 *
 * <ol>
 *   <li>영수증을 찍거나(CameraActivity) 앨범에서 고르면 임시 폴더(pending/)에 저장</li>
 *   <li>ML Kit로 글자를 읽고(ReceiptReader) 칸을 골라(ReceiptParser) Host.apply로 입력 칸에 채움</li>
 *   <li>"영수증에서 읽음: 날짜 · 비용 …" 안내 → 사용자가 확인하고 저장하면 영수증 사진도 기록에 붙음</li>
 * </ol>
 * 금액은 글자 인식이 가장 자주 틀리는 칸이라, 영수증에 있는 금액들을 버튼으로 보여 줘 눌러서 고를 수 있게 합니다.
 * 기록 하나에 영수증은 한 장: 새로 찍으면 바뀝니다.
 */
public class ReceiptFiller {
    /** 입력창(Fragment)이 대신 해 줄 일. */
    public interface Host {
        void takePhoto(String fileName);

        void pickPhoto();

        /** 항목 드롭다운의 이름들 (영수증 글과 맞춰 볼 목록). */
        List<String> knownItems();

        /** 읽은 값을 입력 칸에 채우기. */
        void apply(ReceiptParser.Result result);

        /** 사용자가 고른 금액을 비용 칸에 넣기. */
        void applyCost(long cost);
    }

    private static final String STATE = "receipt.state";
    private static final String STATE_REMOVED = "receipt.removed";

    private final Context context;
    private final RecordEditorBinding form;
    private final AttachmentFiles files;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** 지금 붙어 있는 영수증. 없으면 null. */
    @Nullable private Attachment receipt;
    /** receipt가 이번 입력창에서 새로 찍은 것인지 (파일이 pending/에 있음). */
    private boolean isNew;
    /** 이번 입력창에서 뺀 기존 영수증 id. */
    private final List<String> removedIds = new ArrayList<>();

    public ReceiptFiller(Context context, RecordEditorBinding form, AttachmentFiles files, Host host,
                         @Nullable Attachment existing, @Nullable Bundle savedState) {
        this.context = context;
        this.form = form;
        this.files = files;
        this.host = host;
        if (savedState != null && savedState.containsKey(STATE_REMOVED)) restore(savedState);
        else receipt = existing;
        form.scanReceipt.setOnClickListener(v -> host.takePhoto(Ids.newId() + ".jpg"));
        form.pickReceipt.setOnClickListener(v -> host.pickPhoto());
        form.removeReceipt.setOnClickListener(v -> {
            replace(null);
            Ui.visible(form.receiptStatus, false);
            showCostChoices(new ArrayList<>());
        });
        form.receiptThumb.setOnClickListener(v -> showLarge());
        render();
    }

    /** CameraActivity가 영수증을 찍었을 때. */
    public void onPhotoTaken(String fileName) {
        replace(newReceipt(fileName));
        read();
    }

    /** 앨범에서 고른 영수증: 앱 폴더로 줄여서 복사(백그라운드 스레드) 후 읽기. */
    public void onPhotoPicked(Uri uri) {
        String fileName = Ids.newId() + ".jpg";
        File out = files.newPending(fileName);
        status("영수증을 가져오는 중…");
        new Thread(() -> {
            try {
                Photos.copyScaled(context.getContentResolver(), uri, out);
                main.post(() -> {
                    replace(newReceipt(fileName));
                    read();
                });
            } catch (IOException | RuntimeException e) {
                main.post(() -> status("영수증 사진을 가져오지 못했어요."));
            }
        }).start();
    }

    private void read() {
        if (receipt == null) return;
        status("영수증을 읽는 중…");
        showCostChoices(new ArrayList<>());
        ReceiptReader.read(file(receipt), lines -> {
            ReceiptParser.Result result = ReceiptParser.parse(lines, host.knownItems(), LocalDate.now());
            if (result.isEmpty() && result.costChoices.isEmpty()) {
                status("글자를 찾지 못했어요. 밝은 곳에서 영수증 전체가 보이게 다시 찍어 주세요.");
                return;
            }
            host.apply(result);
            status(statusText(result));
            showCostChoices(result.costChoices);
        }, this::status);
    }

    /** 예: "영수증에서 읽음: 날짜 · 항목 · 정비소\n비용은 확실하지 않아 비워 뒀어요. 아래 금액을 누르거나 직접 적어 주세요." */
    static String statusText(ReceiptParser.Result r) {
        StringBuilder text = new StringBuilder();
        if (!r.foundLabels().isEmpty()) text.append("영수증에서 읽음: ").append(String.join(" · ", r.foundLabels())).append('\n');
        if (r.cost > 0) {
            text.append("비용은 결제금액·합계 줄에서 읽었어요.");
            if (r.costChoices.size() > 1) text.append(" 다르면 아래 금액을 눌러 바꿔 주세요.");
            text.append('\n');
        } else if (!r.costChoices.isEmpty()) {
            text.append("비용은 확실하지 않아 비워 뒀어요. 아래 금액을 누르거나 직접 적어 주세요.\n");
        }
        return text.append("맞는지 확인하고 저장해 주세요.").toString();
    }

    /** 금액 버튼들. 누르면 비용 칸에 들어갑니다. */
    private void showCostChoices(List<Long> choices) {
        form.receiptAmounts.removeAllViews();
        Ui.visible(form.receiptAmounts, !choices.isEmpty());
        LayoutInflater inflater = LayoutInflater.from(context);
        for (long amount : choices) {
            com.google.android.material.button.MaterialButton button = (com.google.android.material.button.MaterialButton)
                    inflater.inflate(com.carcare.nativeapp.R.layout.item_amount_choice, form.receiptAmounts, false);
            button.setText(Format.money(amount));
            button.setContentDescription("비용에 " + Format.money(amount) + " 넣기");
            button.setOnClickListener(v -> host.applyCost(amount));
            form.receiptAmounts.addView(button);
        }
    }

    private static Attachment newReceipt(String fileName) {
        Attachment a = new Attachment();
        a.id = Ids.newId();
        a.kind = Attachment.RECEIPT;
        a.fileName = fileName;
        return a;
    }

    /** 영수증 바꾸기(null이면 빼기). 이전 것이 새로 찍은 것이면 파일을 지우고, 저장된 것이면 저장할 때 지움. */
    private void replace(@Nullable Attachment next) {
        if (receipt != null) {
            if (isNew) files.discardPending(receipt.fileName);
            else removedIds.add(receipt.id);
        }
        receipt = next;
        isNew = next != null;
        render();
    }

    private void render() {
        Ui.visible(form.receiptRow, receipt != null);
        if (receipt == null) return;
        Bitmap thumb = Photos.load(file(receipt), 160);
        if (thumb != null) form.receiptThumb.setImageBitmap(thumb);
    }

    private void showLarge() {
        if (receipt == null) return;
        DialogPhotoBinding view = DialogPhotoBinding.inflate(LayoutInflater.from(context));
        Bitmap bitmap = Photos.load(file(receipt), 1600);
        if (bitmap != null) view.photo.setImageBitmap(bitmap);
        new MaterialAlertDialogBuilder(context).setTitle("영수증").setView(view.getRoot())
                .setPositiveButton("닫기", null).show();
    }

    private void status(String message) {
        Ui.textOrHide(form.receiptStatus, message);
    }

    private File file(Attachment a) {
        return isNew && a == receipt ? files.pendingFile(a.fileName) : files.file(a.fileName);
    }

    // ---------------------------------------------------------------- 저장·취소

    public List<Attachment> added() {
        List<Attachment> result = new ArrayList<>();
        if (receipt != null && isNew) result.add(receipt);
        return result;
    }

    public List<String> removedIds() {
        return new ArrayList<>(removedIds);
    }

    public boolean hasChanges() {
        return isNew || !removedIds.isEmpty();
    }

    /** 저장하지 않고 닫을 때. */
    public void discardPending() {
        if (receipt != null && isNew) files.discardPending(receipt.fileName);
    }

    /** 화면 회전 대비. */
    public void saveState(Bundle out) {
        out.putStringArray(STATE, receipt == null ? null
                : new String[]{receipt.id, receipt.fileName, Boolean.toString(isNew)});
        out.putStringArrayList(STATE_REMOVED, new ArrayList<>(removedIds));
    }

    private void restore(Bundle in) {
        String[] state = in.getStringArray(STATE);
        if (state != null) {
            receipt = newReceipt(state[1]);
            receipt.id = state[0];
            isNew = Boolean.parseBoolean(state[2]);
        }
        List<String> removed = in.getStringArrayList(STATE_REMOVED);
        if (removed != null) removedIds.addAll(removed);
    }
}
