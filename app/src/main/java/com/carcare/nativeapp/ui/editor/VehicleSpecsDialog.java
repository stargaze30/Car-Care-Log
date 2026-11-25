package com.carcare.nativeapp.ui.editor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.databinding.DialogVehicleSpecsBinding;
import com.carcare.nativeapp.databinding.ItemSpecCustomBinding;
import com.carcare.nativeapp.databinding.ItemSpecInputBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.VehicleSpecs;
import com.carcare.nativeapp.ui.common.Ui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 내 차 정보 편집 창 (관리 탭 "내 차 정보" → 편집). 레이아웃: dialog_vehicle_specs.xml
 * 기본 항목(VehicleSpecs.PRESETS)은 값만, 직접 추가한 항목은 이름과 값을 입력합니다.
 * 값이 빈 줄은 저장하지 않습니다.
 */
public class VehicleSpecsDialog extends EditorDialog {
    public static final String TAG = "vehicle-specs";

    private DialogVehicleSpecsBinding form;
    private final List<ItemSpecInputBinding> presetRows = new ArrayList<>();
    /** 직접 추가한 항목 줄과 그 줄의 id ("custom-..."). */
    private final Map<ItemSpecCustomBinding, String> customRows = new HashMap<>();
    private final List<ItemSpecCustomBinding> customOrder = new ArrayList<>();

    public static void open(FragmentManager fm) {
        VehicleSpecsDialog dialog = new VehicleSpecsDialog();
        dialog.setArguments(new Bundle());
        dialog.show(fm, TAG);
    }

    @Override
    protected boolean load(@NonNull Bundle args) {
        return true;
    }

    @Override
    protected String title() {
        return "내 차 정보";
    }

    @Override
    protected View createForm(LayoutInflater inflater) {
        form = DialogVehicleSpecsBinding.inflate(inflater);
        Map<String, VehicleSpec> saved = new HashMap<>();
        for (VehicleSpec spec : garage.specs) saved.put(spec.id, spec);

        for (String[] preset : VehicleSpecs.PRESETS) {
            ItemSpecInputBinding row = ItemSpecInputBinding.inflate(inflater, form.presetRows, true);
            row.label.setText(preset[1]);
            row.value.setHint(preset[2]);
            row.value.setContentDescription(preset[1]);
            VehicleSpec existing = saved.get(preset[0]);
            if (existing != null) row.value.setText(existing.value);
            presetRows.add(row);
        }
        for (VehicleSpec spec : garage.specs) {
            if (!VehicleSpecs.isPreset(spec.id)) addCustomRow(inflater, spec.id, spec.label, spec.value);
        }
        form.addCustom.setOnClickListener(v -> addCustomRow(getLayoutInflater(),
                VehicleSpecs.CUSTOM_PREFIX + Ids.newId(), "", ""));
        return form.getRoot();
    }

    private void addCustomRow(LayoutInflater inflater, String id, String name, String value) {
        ItemSpecCustomBinding row = ItemSpecCustomBinding.inflate(inflater, form.customRows, true);
        row.name.setText(name);
        row.value.setText(value);
        row.remove.setOnClickListener(v -> {
            form.customRows.removeView(row.getRoot());
            customRows.remove(row);
            customOrder.remove(row);
        });
        customRows.put(row, id);
        customOrder.add(row);
    }

    @Override
    protected TextView errorView() {
        return form.specsError;
    }

    @Override
    protected SaveAction readForm() {
        List<VehicleSpec> specs = new ArrayList<>();
        for (int i = 0; i < VehicleSpecs.PRESETS.length; i++) {
            String[] preset = VehicleSpecs.PRESETS[i];
            specs.add(spec(preset[0], preset[1], Ui.text(presetRows.get(i).value)));
        }
        for (ItemSpecCustomBinding row : customOrder) {
            String name = Ui.text(row.name);
            String value = Ui.text(row.value);
            if (name.isEmpty() && value.isEmpty()) continue;
            if (name.isEmpty()) throw new IllegalArgumentException("직접 추가한 항목의 이름을 입력해 주세요.");
            specs.add(spec(customRows.get(row), name, value));
        }
        String vehicleId = garage.vehicle.id;
        return (onSaved, onError) -> viewModel.saveSpecs(vehicleId, specs, onSaved, onError);
    }

    private static VehicleSpec spec(String id, String label, String value) {
        VehicleSpec spec = new VehicleSpec();
        spec.id = id;
        spec.label = label;
        spec.value = value;
        return spec;
    }
}
