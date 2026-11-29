package com.carcare.nativeapp.ui.editor;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.RecordEditorBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.CostComparison;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.notify.Notifications;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.attach.AttachmentEditor;
import com.carcare.nativeapp.ui.attach.CameraActivity;
import com.carcare.nativeapp.ui.common.CalendarEvents;
import com.carcare.nativeapp.ui.common.DateFields;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.report.ReportDialog;

/**
 * 기록 추가/수정 창. 모든 기록 종류가 같은 폼(record_editor.xml)을 쓰고, 종류에 맞지 않는 칸은 숨깁니다.
 * 새 입력 칸을 추가할 때: XML에 칸 추가 → configureFields(표시 여부) → fillFields(기존 값) → readForm(저장 값).
 * 정비 항목은 관리 탭에서 추가한 항목(Rule)이 드롭다운에 나옵니다 (MaintenanceItems.choicesFor).
 */
public class RecordEditorDialog extends EditorDialog {
    public static final String TAG = "record-editor";
    private static final String ARG_TYPE = "type";
    private static final String ARG_ENTRY_ID = "entryId";

    private RecordType type;
    /** 수정 중인 기존 기록. 새 기록이면 null. */
    @Nullable private Entry previous;
    private Format format;
    private RecordEditorBinding form;
    /** 정비 항목 드롭다운 목록 (관리 탭의 정비 항목 + 기타). */
    private java.util.List<String> maintenanceItems = new java.util.ArrayList<>();
    /** 저장한 기록. "캘린더에 추가"를 골랐으면 저장 뒤 캘린더 일정에 씁니다. */
    @Nullable private Entry savedEntry;
    /** 증상 기록의 사진·녹음 칸. 증상이 아니면 null. */
    @Nullable private AttachmentEditor attachments;
    /** 화면 회전 전 입력 중이던 첨부 목록. */
    @Nullable private Bundle restoredState;
    private boolean saved;
    /** "저장하고 증상 리포트 만들기"를 눌렀는지. */
    private boolean reportAfterSave;

    // 다른 화면·권한 창의 결과를 받는 곳 (W3-1 registerForActivityResult). Fragment가 만들어질 때 등록해야 합니다.
    private final ActivityResultLauncher<Intent> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || attachments == null) return;
                String fileName = result.getData().getStringExtra(CameraActivity.EXTRA_FILE_NAME);
                if (fileName != null) attachments.onPhotoTaken(fileName);
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null && attachments != null) attachments.onPhotoPicked(uri);
            });
    private final ActivityResultLauncher<String> micPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (attachments == null) return;
                if (granted) attachments.startRecording();
                else Toast.makeText(requireContext(), "마이크 권한이 있어야 녹음할 수 있어요.", Toast.LENGTH_LONG).show();
            });

    public static void open(FragmentManager fm, RecordType type, @Nullable String entryId) {
        RecordEditorDialog dialog = new RecordEditorDialog();
        Bundle args = args(ARG_ENTRY_ID, entryId);
        args.putString(ARG_TYPE, type.key);
        dialog.setArguments(args);
        dialog.show(fm, TAG);
    }

    @Override
    protected boolean load(@NonNull Bundle args) {
        type = RecordType.fromKey(args.getString(ARG_TYPE));
        format = Format.of(garage);
        String entryId = args.getString(ARG_ENTRY_ID);
        if (entryId == null) return true;
        previous = garage.findEntry(entryId);
        return previous != null;
    }

    @Override
    protected String title() {
        return type.label + (previous == null ? " 기록" : " 수정");
    }

    @Override
    protected View createForm(LayoutInflater inflater) {
        form = RecordEditorBinding.inflate(inflater);
        configureFields();
        fillFields();
        return form.getRoot();
    }

    @Override
    protected TextView errorView() {
        return form.formError;
    }

    @Override
    protected Runnable deleteAction() {
        if (previous == null) return null;
        Entry target = previous;
        GarageViewModel vm = viewModel;
        Context context = requireActivity();
        return () -> Ui.confirm(context, "기록 삭제", "이 기록을 삭제할까요?", "삭제", () -> vm.deleteEntry(target));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        restoredState = savedInstanceState;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (attachments != null) attachments.saveState(outState);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (attachments == null) return;
        attachments.release();
        // 저장하지 않고 닫았으면 이번에 찍은 사진·녹음 지우기 (화면 회전은 제외)
        if (!saved && !requireActivity().isChangingConfigurations()) attachments.discardPending();
    }

    @Override
    protected void onSaved() {
        saved = true;
        if (reportAfterSave && savedEntry != null) {
            ReportDialog.open(getParentFragmentManager(), savedEntry.id);
            return;
        }
        Toast.makeText(requireContext(), "저장했습니다.", Toast.LENGTH_SHORT).show();
        if (savedEntry != null && form.addToCalendar.isChecked()) {
            CalendarEvents.open(requireActivity(), garage.vehicle, savedEntry, garage.entries, format);
        }
    }

    /** 기록 종류에 맞는 칸만 보여주고 라벨을 바꿉니다. */
    private void configureFields() {
        boolean fuel = type == RecordType.FUEL;

        DateFields.attach(form.date, getChildFragmentManager(), type.label + " 날짜");
        form.odometerLabel.setText("누적 주행거리 (" + format.unit() + ") · 필수");
        Ui.visible(form.odometerLabel, type.tracksOdometer());
        Ui.visible(form.odometer, type.tracksOdometer());
        Ui.visible(form.fuelFields, fuel);
        Ui.visible(form.itemLabel, type.hasItem());
        Ui.visible(form.itemChoice, type == RecordType.MAINTENANCE); // 정비: 드롭다운
        Ui.visible(form.item, type == RecordType.TUNING);            // 튜닝: 직접 입력
        Ui.visible(form.costLabel, type.hasCost());
        Ui.visible(form.cost, type.hasCost());
        Ui.visible(form.maintenanceDetails, type == RecordType.MAINTENANCE);
        Ui.visible(form.costCompare, type == RecordType.MAINTENANCE);
        Ui.visible(form.symptomFields, type == RecordType.SYMPTOM);
        Ui.visible(form.locationFields, type.hasLocation());
        Ui.visible(form.memoLabel, type.hasMemo());
        Ui.visible(form.memo, type.hasMemo());
        Ui.visible(form.addToCalendar, type == RecordType.MAINTENANCE || type == RecordType.TUNING);
        setUpAttachments();

        form.placeLabel.setText(fuel ? "주유소명 · 선택" : type.hasItem() ? "정비소 / 장소명 · 선택" : "장소명 · 선택");
        form.memoLabel.setText(type.requiresText() ? "내용 · 필수" : "메모 · 선택");

        Ui.setOptions(form.fuelType, Catalog.FUEL_TYPES.labels(),
                previous == null ? 0 : Catalog.FUEL_TYPES.indexOf(previous.fuelType));
        Ui.setOptions(form.category, Catalog.SYMPTOM_CATEGORIES.labels(), Catalog.SYMPTOM_CATEGORIES.indexOf(
                previous == null ? Catalog.DEFAULT_SYMPTOM_CATEGORY : previous.category));
        Ui.setOptions(form.severity, Catalog.SEVERITIES.labels(),
                previous == null ? 0 : Catalog.SEVERITIES.indexOf(previous.severity));
        if (type == RecordType.MAINTENANCE) {
            maintenanceItems = MaintenanceItems.choicesFor(garage.rules, previous == null ? null : previous.item);
            String selected = previous == null ? MaintenanceItems.ENGINE_OIL : MaintenanceItems.normalize(previous.item);
            Ui.setOptions(form.itemChoice, maintenanceItems.toArray(new String[0]), Math.max(0, maintenanceItems.indexOf(selected)));
            // 항목·날짜·비용이 바뀌면 오일 칸 표시와 지난번 비용 비교를 다시 계산
            Ui.setOptions(form.reminder, Reminders.OPTION_LABELS, 0);
            Ui.onSelected(form.itemChoice, position -> {
                updateItemDetails();
                updateCostComparison();
                updateReminder();
            });
            Ui.onSelected(form.reminder, position -> {
                if (Reminders.OPTION_DAYS[position] != Reminders.OFF) Notifications.requestPermissionIfNeeded(requireActivity());
            });
            Ui.onTextChanged(form.cost, text -> updateCostComparison());
            Ui.onTextChanged(form.date, text -> updateCostComparison());
            updateItemDetails();
            updateReminder();
        } else {
            Ui.visible(form.reminderFields, false);
        }
    }

    /** 고른 정비 항목의 관리 탭 설정(Rule). 없으면 null. */
    @Nullable
    private Rule ruleForSelectedItem() {
        String item = MaintenanceItems.normalize(selectedMaintenanceItem());
        for (Rule rule : garage.rules) if (MaintenanceItems.normalize(rule.item).equals(item)) return rule;
        return null;
    }

    /**
     * 다음 교체 알림: 항목에 교체 주기가 있으면 지금 설정을 보여주고, 없으면 안내만.
     * "기타"는 알림 칸을 숨깁니다.
     */
    private void updateReminder() {
        Rule rule = ruleForSelectedItem();
        Ui.visible(form.reminderFields, rule != null);
        if (rule == null) return;
        boolean can = Reminders.canRemind(rule);
        Ui.visible(form.reminder, can);
        if (!can) {
            form.reminderHint.setText("이 항목은 교체 주기가 없어 알림을 받을 수 없어요. 관리 탭에서 주기를 넣어 주세요.");
            return;
        }
        form.reminder.setSelection(Reminders.optionIndex(rule.remindDays));
        StringBuilder hint = new StringBuilder();
        if (rule.intervalKm != null) hint.append(format.distance(rule.intervalKm));
        if (rule.intervalMonths != null) hint.append(hint.length() > 0 ? " 또는 " : "").append(rule.intervalMonths).append("개월");
        hint.append(" 뒤에 교체할 때가 돼요.");
        if (rule.intervalKm != null) hint.append(" 거리는 주행 패턴으로 날짜를 예상해서 알려줘요.");
        form.reminderHint.setText(hint);
    }

    /** 증상 기록이면 사진·녹음 칸을 만듭니다. */
    private void setUpAttachments() {
        AttachmentFiles files = CarCareApp.from(requireContext()).repository().files();
        boolean symptom = type == RecordType.SYMPTOM && files != null;
        Ui.visible(form.attachmentFields, symptom);
        if (!symptom) return;
        java.util.List<Attachment> existing = previous == null ? new java.util.ArrayList<>() : garage.attachmentsOf(previous.id);
        attachments = new AttachmentEditor(requireContext(), form, files, new AttachmentEditor.Host() {
            @Override
            public void takePhoto(String fileName) {
                cameraLauncher.launch(CameraActivity.intent(requireContext(), fileName));
            }

            @Override
            public void pickPhoto() {
                photoPicker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build());
            }

            @Override
            public void startRecordingWithPermission() {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {
                    attachments.startRecording();
                } else {
                    micPermission.launch(Manifest.permission.RECORD_AUDIO);
                }
            }

            @Override
            public void makeReport() {
                reportAfterSave = true;
                if (!save()) reportAfterSave = false; // 입력값이 잘못돼 저장하지 못함
            }
        }, existing, restoredState);
    }

    private String selectedMaintenanceItem() {
        int position = form.itemChoice.getSelectedItemPosition();
        return position < 0 || position >= maintenanceItems.size() ? "" : maintenanceItems.get(position);
    }

    /** 엔진오일이면 오일 칸(점도·주입량·규격)을 보여주고, 부품 칸 이름을 "오일 제품명"으로. */
    private void updateItemDetails() {
        boolean oil = MaintenanceItems.ENGINE_OIL.equals(selectedMaintenanceItem());
        Ui.visible(form.oilFields, oil);
        form.partLabel.setText(oil ? "오일 제품명 · 선택" : "사용 부품·제품 · 선택");
        form.partInfo.setHint(oil ? "예: 쉘 힐릭스 울트라" : "제품명이나 부품번호");
    }

    /**
     * 비용 칸 아래 안내: 같은 항목의 지난번 정비와 비교합니다(차별점 E).
     * 예) "지난번 120,000원 · 6월 12일 · 블루핸즈 강남점" / "이번이 8% 더 비싸요"
     */
    private void updateCostComparison() {
        String item = selectedMaintenanceItem();
        String date = Ui.text(form.date).isEmpty() ? Ids.today() : Ui.text(form.date);
        double odometer = parseOrZero(Ui.text(form.odometer));
        String excludeId = previous == null ? "" : previous.id;
        Entry last = CostComparison.previousService(garage.entries, item, date, format.toKm(odometer), excludeId);
        if (last == null) {
            Ui.textOrHide(form.costCompare, MaintenanceItems.OTHER.equals(item) ? "" : "이 항목의 첫 정비 기록이에요.");
            return;
        }
        SpannableStringBuilder text = new SpannableStringBuilder("지난번 " + Format.money(last.cost) + " · " + Format.recordDate(last.date));
        if (!last.place.isEmpty()) text.append(" · ").append(last.place);

        long cost = (long) parseOrZero(Ui.text(form.cost));
        if (cost > 0 && last.cost > 0) {
            int percent = (int) Math.round(100.0 * (cost - last.cost) / last.cost);
            String change = percent == 0 ? "지난번과 같아요"
                    : "이번이 " + Math.abs(percent) + "% " + (percent > 0 ? "더 비싸요" : "더 저렴해요");
            int color = ContextCompat.getColor(requireContext(),
                    percent > 0 ? R.color.status_overdue : percent < 0 ? R.color.status_ok : R.color.muted);
            text.append("\n");
            int start = text.length();
            text.append(change);
            text.setSpan(new ForegroundColorSpan(color), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new StyleSpan(Typeface.BOLD), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        Ui.visible(form.costCompare, true);
        form.costCompare.setText(text);
    }

    private static double parseOrZero(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** 새 기록이면 기본값, 수정이면 기존 값을 채웁니다. */
    private void fillFields() {
        double odometerKm = previous == null
                ? VehicleStats.currentOdometer(garage.vehicle, garage.entries)
                : previous.odometer;
        form.date.setText(previous == null ? Ids.today() : previous.date);
        form.odometer.setText(Format.plain(format.toDisplay(odometerKm)));

        if (previous == null) return;
        form.item.setText(previous.item);
        form.liters.setText(Format.plain(previous.liters));
        form.cost.setText(Long.toString(previous.cost));
        form.place.setText(previous.place);
        form.address.setText(previous.address);
        form.memo.setText(previous.text);
        form.resolved.setChecked(previous.resolved);
        form.partInfo.setText(previous.partInfo);
        form.oilViscosity.setText(previous.oilViscosity);
        form.oilSpec.setText(previous.oilSpec);
        form.oilLiters.setText(previous.oilLiters > 0 ? Format.plain(previous.oilLiters) : "");
    }

    @Override
    protected SaveAction readForm() {
        Entry e = new Entry();
        e.id = previous == null ? Ids.newId() : previous.id;
        e.vehicleId = garage.vehicle.id;
        e.type = type.key;
        e.date = Validation.date(Ui.text(form.date));
        if (type.tracksOdometer()) {
            e.odometer = format.toKm(Validation.number(Ui.text(form.odometer), "주행거리", false));
        }
        if (type == RecordType.MAINTENANCE) {
            e.item = selectedMaintenanceItem();
            e.partInfo = Ui.text(form.partInfo);
            if (MaintenanceItems.ENGINE_OIL.equals(e.item)) {
                e.oilViscosity = Ui.text(form.oilViscosity).toUpperCase(java.util.Locale.ROOT);
                e.oilSpec = Ui.text(form.oilSpec);
                String liters = Ui.text(form.oilLiters);
                e.oilLiters = liters.isEmpty() ? 0 : Validation.number(liters, "오일 주입량", false);
            }
        } else if (type == RecordType.TUNING) {
            e.item = Ui.text(form.item);
        }
        if (type == RecordType.FUEL) e.liters = Validation.number(Ui.text(form.liters), "주유량", true);
        if (type.hasCost()) e.cost = Validation.money(Ui.text(form.cost));

        e.fuelType = Catalog.FUEL_TYPES.keyAt(form.fuelType.getSelectedItemPosition());
        e.category = Catalog.SYMPTOM_CATEGORIES.keyAt(form.category.getSelectedItemPosition());
        e.severity = Catalog.SEVERITIES.keyAt(form.severity.getSelectedItemPosition());
        e.resolved = form.resolved.isChecked();

        // 숨겨진 칸은 기존 값을 그대로 유지합니다.
        e.place = type.hasLocation() ? Ui.text(form.place) : previousOr(previous == null ? null : previous.place);
        e.address = type.hasLocation() ? Ui.text(form.address) : previousOr(previous == null ? null : previous.address);
        e.text = type.hasMemo() ? Ui.text(form.memo) : previousOr(previous == null ? null : previous.text);
        if (previous != null) {
            e.extraJson = previous.extraJson;
            e.maintenanceId = previous.maintenanceId;
        }

        Validation.entry(e);
        savedEntry = e;
        if (attachments != null) {
            java.util.List<Attachment> added = attachments.added();
            java.util.List<String> removed = attachments.removedIds();
            return (onSaved, onError) -> viewModel.saveEntryWithAttachments(e, added, removed, onSaved, onError);
        }
        Rule rule = type == RecordType.MAINTENANCE ? ruleForSelectedItem() : null;
        if (rule != null && Reminders.canRemind(rule)) {
            int remindDays = Reminders.OPTION_DAYS[Math.max(0, form.reminder.getSelectedItemPosition())];
            if (remindDays != rule.remindDays) {
                String ruleId = rule.id;
                return (onSaved, onError) -> viewModel.saveEntryWithReminder(e, ruleId, remindDays, onSaved, onError);
            }
        }
        return (onSaved, onError) -> viewModel.saveEntry(e, onSaved, onError);
    }

    private static String previousOr(@Nullable String value) {
        return value == null ? "" : value;
    }
}
