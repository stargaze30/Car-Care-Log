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
 *   <li>채운 칸 제목에는 "영수증" 표시(Host가 붙임), 사진 옆에는 "5칸을 채웠어요" 한 줄
 *       → 사용자가 확인하고 저장하면 영수증 사진도 기록에 붙음</li>
 * </ol>
 * 금액은 글자 인식이 가장 자주 틀리는 칸이라, 비용 칸 아래에 영수증의 다른 금액을 버튼으로 보여 줘 눌러서 바꿀 수 있게 합니다.
 * (2026-12 사용자 피드백: 긴 안내 문장·"확실하지 않아요" 문구 대신 칸마다 표시하는 A안)
 * 기록 하나에 영수증은 한 장: 새로 찍으면 바뀝니다.
 */
public class ReceiptFiller {
    /** 입력창(Fragment)이 대신 해 줄 일. */
    public interface Host {
        void takePhoto(String fileName);

        void pickPhoto();

        /** 항목 드롭다운의 이름들 (영수증 글과 맞춰 볼 목록). */
        List<String> knownItems();

        /** 읽은 값을 입력 칸에 채우고 제목에 "영수증" 표시를 붙입니다. 돌려주는 값: 채운 칸 수. */
        int apply(ReceiptParser.Result result);

        /** 사용자가 고른 금액을 비용 칸에 넣기 (비용 제목에 "영수증" 표시). */
        void applyCost(long cost);

        /**
         * 영수증을 빼거나 바꿀 때: "영수증" 표시를 모두 지움.
         * @param clearValues true면 앞 영수증이 채운 선택 칸(정비소·부품·오일·비용)도 비움 (다른 영수증으로 바꿀 때)
         */
        void clearReceiptMarks(boolean clearValues);

        /** 지금 비용 칸의 글자. */
        String currentCost();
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
    /** 영수증에 있는 금액들 (비용 칸 아래 버튼). */
    private List<Long> costChoices = new ArrayList<>();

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
            forgetReading(false); // 사진만 빼고 채운 값은 그대로
        });
        form.receiptThumb.setOnClickListener(v -> showLarge());
        render();
        if (receipt != null && !isNew) status("눌러서 크게 볼 수 있어요");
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
        new Thread(() -> {
            try {
                Photos.copyScaled(context.getContentResolver(), uri, out);
                main.post(() -> {
                    replace(newReceipt(fileName));
                    read();
                });
            } catch (IOException | RuntimeException e) {
                main.post(() -> android.widget.Toast.makeText(context, "영수증 사진을 가져오지 못했어요.",
                        android.widget.Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void read() {
        if (receipt == null) return;
        forgetReading(true);
        status("읽는 중…");
        ReceiptReader.read(file(receipt), lines -> {
            ReceiptParser.Result result = ReceiptParser.parse(lines, host.knownItems(), LocalDate.now());
            if (result.isEmpty() && result.costChoices.isEmpty()) {
                status("글자를 찾지 못했어요. 밝은 곳에서 다시 찍어 주세요.");
                return;
            }
            int filled = host.apply(result);
            costChoices = new ArrayList<>(result.costChoices);
            onCostChanged();
            if (filled > 0) status(filled + "칸을 채웠어요");
            else status("비용 칸 아래에서 금액을 골라 주세요");
        }, this::status);
    }

    /** 앞 영수증에서 읽은 흔적(표시·금액 버튼·안내)을 지웁니다. */
    private void forgetReading(boolean clearValues) {
        host.clearReceiptMarks(clearValues);
        costChoices = new ArrayList<>();
        onCostChanged();
        Ui.visible(form.receiptStatus, false);
    }

    /**
     * 비용 칸이 바뀔 때마다 부름: 영수증의 금액 중 지금 비용 칸에 없는 것만 버튼으로 보여 줍니다.
     * 비용 칸이 영수증 금액 중 하나면 "영수증의 다른 금액", 아니면 "영수증의 금액".
     */
    public void onCostChanged() {
        String current = host.currentCost();
        List<Long> others = new ArrayList<>();
        for (long amount : costChoices) if (!Long.toString(amount).equals(current)) others.add(amount);
        form.receiptAmounts.removeAllViews();
        Ui.visible(form.receiptAmountsRow, !others.isEmpty());
        form.receiptAmountsLabel.setText(others.size() < costChoices.size() ? "영수증의 다른 금액" : "영수증의 금액");
        LayoutInflater inflater = LayoutInflater.from(context);
        for (long amount : others) {
            com.google.android.material.button.MaterialButton button = (com.google.android.material.button.MaterialButton)
                    inflater.inflate(com.carcare.nativeapp.R.layout.item_amount_choice, form.receiptAmounts, false);
            button.setText(Format.money(amount));
            button.setContentDescription("비용을 " + Format.money(amount) + "으로");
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
        Ui.visible(form.receiptIntro, receipt == null);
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
