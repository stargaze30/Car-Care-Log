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
import com.carcare.nativeapp.domain.Places;
import com.carcare.nativeapp.domain.ReceiptParser;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.notify.Notifications;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.attach.AttachmentEditor;
import com.carcare.nativeapp.ui.attach.CameraActivity;
import com.carcare.nativeapp.ui.attach.ReceiptFiller;
import com.carcare.nativeapp.ui.common.CalendarEvents;
import com.carcare.nativeapp.ui.common.CurrentPlace;
import com.carcare.nativeapp.ui.common.DateFields;
import com.carcare.nativeapp.ui.common.FieldLabel;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.MapLink;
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
    /** 정비 기록의 "영수증으로 채우기" 칸. 정비가 아니면 null. */
    @Nullable private ReceiptFiller receipt;
    /** 화면 회전 전 입력 중이던 첨부 목록. */
    @Nullable private Bundle restoredState;
    private boolean saved;
    /** "현재 위치로 채우기"로 받은 좌표와 그때 채운 주소. 주소를 직접 바꾸면 좌표는 저장하지 않음. */
    @Nullable private Places.LatLng pickedAt;
    @Nullable private String pickedAddress;
    /** 정비 "상세 정보 입력"이 펼쳐져 있는지. */
    private boolean detailsOpen;
    /** "저장하고 증상 리포트 만들기"를 눌렀는지. */
    private boolean reportAfterSave;

    // 다른 화면·권한 창의 결과를 받는 곳 (W3-1 registerForActivityResult). Fragment가 만들어질 때 등록해야 합니다.
    private final ActivityResultLauncher<Intent> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
                String fileName = result.getData().getStringExtra(CameraActivity.EXTRA_FILE_NAME);
                if (fileName == null) return;
                if (receipt != null) receipt.onPhotoTaken(fileName);
                else if (attachments != null) attachments.onPhotoTaken(fileName);
            });
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                if (receipt != null) receipt.onPhotoPicked(uri);
                else if (attachments != null) attachments.onPhotoPicked(uri);
            });
    /** 위치 권한 (정확한 위치를 거절하고 대략적인 위치만 허용해도 됨). */
    private final ActivityResultLauncher<String[]> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), granted -> {
                if (granted.containsValue(Boolean.TRUE)) findCurrentLocation();
                else Toast.makeText(requireContext(), "위치 권한이 있어야 현재 위치를 채울 수 있어요.", Toast.LENGTH_LONG).show();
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
        if (receipt != null) receipt.saveState(outState);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        boolean closing = !saved && !requireActivity().isChangingConfigurations();
        if (receipt != null && closing) receipt.discardPending();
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
        setUpReceipt();
        // "현재 위치로 채우기"는 주유만: 주유는 주유소에서 바로 적는 경우가 많지만,
        // 정비·튜닝·메모는 집에 와서 적는 경우가 많아 현재 위치가 맞지 않음 (사용자 피드백)
        Ui.visible(form.useCurrentLocation, fuel);
        if (type.hasLocation()) {
            form.useCurrentLocation.setOnClickListener(v -> {
                if (hasLocationPermission()) findCurrentLocation();
                else locationPermission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION});
            });
            form.openMap.setOnClickListener(v -> MapLink.open(requireContext(),
                    Places.mapUri(currentCoordinates(), Ui.text(form.address), Ui.text(form.place))));
        }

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
            form.toggleDetails.setOnClickListener(v -> setDetailsOpen(!detailsOpen));
            Ui.onTextChanged(form.cost, text -> {
                updateCostComparison();
                if (receipt != null) receipt.onCostChanged(); // 비용 칸에 든 금액은 버튼에서 뺌
                if (receiptCost != null && !receiptCost.equals(text.toString().trim())) {
                    form.costLabel.setFromReceipt(false); // 직접 고친 비용은 "영수증" 표시를 뗌
                }
            });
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

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** 지금 위치를 한 번 받아 주소 칸을 채웁니다. 좌표는 저장할 때 기록에 같이 넣습니다(지도에서 보기용). */
    private void findCurrentLocation() {
        form.useCurrentLocation.setEnabled(false);
        Ui.textOrHide(form.locationStatus, "현재 위치를 찾는 중…");
        CurrentPlace.find(requireContext(), result -> {
            if (!isAdded()) return;
            form.useCurrentLocation.setEnabled(true);
            pickedAt = result.at;
            if (!result.address.isEmpty()) form.address.setText(result.address);
            pickedAddress = Ui.text(form.address);
            form.locationStatus.setText(result.address.isEmpty()
                    ? "주소는 찾지 못했지만 위치는 저장돼서 지도에서 볼 수 있어요."
                    : "현재 위치의 주소를 채웠어요. " + (type == RecordType.FUEL ? "주유소" : "장소") + " 이름은 직접 적어 주세요.");
        }, message -> {
            if (!isAdded()) return;
            form.useCurrentLocation.setEnabled(true);
            form.locationStatus.setText(message);
        });
    }

    /** 저장·지도에 쓸 좌표: 주소를 그대로 두었을 때만 (직접 다른 주소를 적으면 좌표는 버림). */
    @Nullable
    private Places.LatLng currentCoordinates() {
        String address = Ui.text(form.address);
        if (pickedAt != null && address.equals(pickedAddress)) return pickedAt;
        if (pickedAt == null && previous != null && address.equals(previous.address)) {
            return Places.coordinates(previous.extraJson);
        }
        return null;
    }

    /** 정비 기록이면 "영수증으로 채우기" 칸을 만듭니다. */
    private void setUpReceipt() {
        AttachmentFiles files = CarCareApp.from(requireContext()).repository().files();
        boolean maintenance = type == RecordType.MAINTENANCE && files != null;
        Ui.visible(form.receiptFields, maintenance);
        if (!maintenance) return;
        Attachment existing = null;
        if (previous != null) {
            for (Attachment a : garage.attachmentsOf(previous.id)) if (a.isReceipt()) existing = a;
        }
        receipt = new ReceiptFiller(requireContext(), form, files, new ReceiptFiller.Host() {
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
            public java.util.List<String> knownItems() {
                return maintenanceItems;
            }

            @Override
            public int apply(ReceiptParser.Result r) {
                return applyReceipt(r);
            }

            @Override
            public void applyCost(long cost) {
                setReceiptCost(cost);
            }

            @Override
            public void clearReceiptMarks(boolean clearValues) {
                if (clearValues) {
                    // 앞 영수증에서 채운 선택 칸이 새 영수증 값처럼 남지 않게 (날짜·주행거리·항목은 필수라 그대로 둠)
                    if (form.placeLabel.isFromReceipt()) form.place.setText("");
                    if (form.partLabel.isFromReceipt()) form.partInfo.setText("");
                    if (form.viscosityLabel.isFromReceipt()) form.oilViscosity.setText("");
                    if (form.oilLitersLabel.isFromReceipt()) form.oilLiters.setText("");
                    if (form.oilSpecLabel.isFromReceipt()) form.oilSpec.setText("");
                    if (receiptCost != null && receiptCost.equals(Ui.text(form.cost))) form.cost.setText("");
                }
                for (FieldLabel label : receiptLabels()) label.setFromReceipt(false);
            }

            @Override
            public String currentCost() {
                return Ui.text(form.cost);
            }
        }, existing, restoredState);
    }

    /** 영수증으로 채운 비용 글자. 사용자가 직접 적은 비용과 구분해, 다른 영수증으로 바꿀 때 지울지 정합니다. */
    @Nullable private String receiptCost;

    private void setReceiptCost(long cost) {
        receiptCost = Long.toString(cost);
        form.cost.setText(receiptCost); // 비용 비교·금액 버튼은 글자 변경 리스너가 다시 계산
        form.costLabel.setFromReceipt(true);
    }

    /** "영수증" 표시를 붙일 수 있는 칸 제목들. */
    private FieldLabel[] receiptLabels() {
        return new FieldLabel[]{form.dateLabel, form.odometerLabel, form.itemLabel, form.costLabel, form.placeLabel,
                form.partLabel, form.viscosityLabel, form.oilLitersLabel, form.oilSpecLabel};
    }

    /**
     * 영수증에서 읽은 값을 칸에 채우고 그 칸 제목에 "영수증" 표시를 붙입니다 (못 찾은 칸은 그대로).
     * @return 채운 칸 수 (사진 옆 "5칸을 채웠어요")
     */
    private int applyReceipt(ReceiptParser.Result r) {
        int filled = 0;
        if (!r.date.isEmpty()) {
            form.date.setText(r.date);
            form.dateLabel.setFromReceipt(true);
            filled++;
        }
        if (r.odometerKm > 0) {
            form.odometer.setText(Format.plain(Math.round(format.toDisplay(r.odometerKm))));
            form.odometerLabel.setFromReceipt(true);
            filled++;
        }
        if (!r.items.isEmpty()) {
            int index = maintenanceItems.indexOf(r.items.get(0));
            if (index >= 0) {
                form.itemChoice.setSelection(index);
                form.itemLabel.setFromReceipt(true);
                filled++;
            }
            updateItemDetails();
        }
        if (r.cost > 0) {
            setReceiptCost(r.cost);
            filled++;
        }
        if (!r.shop.isEmpty()) {
            form.place.setText(r.shop);
            form.placeLabel.setFromReceipt(true);
            filled++;
        }
        boolean oil = MaintenanceItems.ENGINE_OIL.equals(selectedMaintenanceItem());
        boolean details = false;
        if (oil) {
            if (!r.oilViscosity.isEmpty()) {
                form.oilViscosity.setText(r.oilViscosity);
                form.viscosityLabel.setFromReceipt(true);
                filled++;
            }
            if (!r.oilSpec.isEmpty()) {
                form.oilSpec.setText(r.oilSpec);
                form.oilSpecLabel.setFromReceipt(true);
                filled++;
            }
            if (r.oilLiters > 0) {
                form.oilLiters.setText(Format.plain(r.oilLiters));
                form.oilLitersLabel.setFromReceipt(true);
                filled++;
            }
            details = !r.oilViscosity.isEmpty() || !r.oilSpec.isEmpty() || r.oilLiters > 0;
        } else if (!r.partNumber.isEmpty()) {
            form.partInfo.setText(r.partNumber);
            form.partLabel.setFromReceipt(true);
            filled++;
            details = true;
        }
        if (details) setDetailsOpen(true); // 영수증에서 읽은 상세 정보도 확인할 수 있게 펼침
        updateCostComparison();
        return filled;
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

    /** 상세 정보(부품·오일 규격) 칸 펼치기/접기. */
    private void setDetailsOpen(boolean open) {
        detailsOpen = open;
        Ui.visible(form.detailFields, open);
        form.toggleDetails.setText(open ? "상세 정보 접기" : "상세 정보 입력");
        form.toggleDetails.setIconResource(open ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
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
        // 이미 적어 둔 상세 정보가 있으면 펼친 채로 보여줌
        if (!previous.partInfo.isEmpty() || !previous.oilViscosity.isEmpty() || !previous.oilSpec.isEmpty()
                || previous.oilLiters > 0) {
            setDetailsOpen(true);
        }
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
        // 현재 위치로 채운 좌표 (지도에서 보기). 주소를 바꿨으면 예전 좌표도 뺌
        if (type.hasLocation()) e.extraJson = Places.withCoordinates(e.extraJson, currentCoordinates());

        Validation.entry(e);
        savedEntry = e;
        // 함께 저장할 것: 사진·녹음(증상) 또는 영수증(정비), 다음 교체 알림(정비)
        java.util.List<Attachment> added = new java.util.ArrayList<>();
        java.util.List<String> removed = new java.util.ArrayList<>();
        if (attachments != null) {
            added.addAll(attachments.added());
            removed.addAll(attachments.removedIds());
        }
        if (receipt != null) {
            added.addAll(receipt.added());
            removed.addAll(receipt.removedIds());
        }
        String ruleId = null;
        int remindDays = Reminders.OFF;
        Rule rule = type == RecordType.MAINTENANCE ? ruleForSelectedItem() : null;
        if (rule != null && Reminders.canRemind(rule)) {
            remindDays = Reminders.OPTION_DAYS[Math.max(0, form.reminder.getSelectedItemPosition())];
            if (remindDays != rule.remindDays) ruleId = rule.id;
        }
        if (added.isEmpty() && removed.isEmpty() && ruleId == null) {
            return (onSaved, onError) -> viewModel.saveEntry(e, onSaved, onError);
        }
        String finalRuleId = ruleId;
        int finalRemindDays = remindDays;
        return (onSaved, onError) -> viewModel.saveEntryAll(e, added, removed, finalRuleId, finalRemindDays, onSaved, onError);
    }

    private static String previousOr(@Nullable String value) {
        return value == null ? "" : value;
    }
}
