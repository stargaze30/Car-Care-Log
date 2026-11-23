package com.carcare.nativeapp.ui.editor;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.RecordEditorBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.DateFields;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;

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
    protected void addButtons(AlertDialog.Builder builder) {
        if (previous == null) return;
        Entry target = previous;
        GarageViewModel vm = viewModel;
        builder.setNeutralButton("삭제", (d, w) -> {
            Context context = requireActivity();
            Ui.confirm(context, "기록 삭제", "이 기록을 삭제할까요?", "삭제", () -> vm.deleteEntry(target));
        });
    }

    @Override
    protected void onSaved() {
        Toast.makeText(requireContext(), "저장했습니다.", Toast.LENGTH_SHORT).show();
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
        Ui.visible(form.symptomFields, type == RecordType.SYMPTOM);
        Ui.visible(form.locationFields, type.hasLocation());
        Ui.visible(form.memoLabel, type.hasMemo());
        Ui.visible(form.memo, type.hasMemo());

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
            e.item = maintenanceItems.get(form.itemChoice.getSelectedItemPosition());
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
        return (onSaved, onError) -> viewModel.saveEntry(e, onSaved, onError);
    }

    private static String previousOr(@Nullable String value) {
        return value == null ? "" : value;
    }
}
