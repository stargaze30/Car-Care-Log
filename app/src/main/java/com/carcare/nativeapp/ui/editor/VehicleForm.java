package com.carcare.nativeapp.ui.editor;

import android.widget.ArrayAdapter;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.databinding.VehicleFormBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.domain.VehicleModels;
import com.carcare.nativeapp.ui.common.DateFields;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;
import java.time.LocalDate;

/**
 * 차량 입력 칸(vehicle_form.xml) 다루기. 첫 실행 등록 화면과 차량 수정 창이 함께 씁니다.
 * 브랜드를 고르면 차종 칸에 그 브랜드의 대표 차종이 자동완성으로 뜹니다.
 */
public final class VehicleForm {
    private final VehicleFormBinding b;
    /** 연식 Spinner 위치 → 연도. 0번은 "선택 안 함"(0). */
    private final int[] years;

    public VehicleForm(VehicleFormBinding binding, FragmentManager fragments) {
        b = binding;

        Ui.setOptions(b.vehicleBrand, Catalog.BRANDS.labels(), 0);
        Ui.onSelected(b.vehicleBrand, position -> showModelSuggestions(Catalog.BRANDS.keyAt(position)));
        b.vehicleModel.setThreshold(1);
        b.vehicleModel.setOnClickListener(v -> {
            if (b.vehicleModel.getAdapter() != null && !b.vehicleModel.getAdapter().isEmpty()) b.vehicleModel.showDropDown();
        });

        int newest = LocalDate.now().getYear() + 1;
        years = new int[newest - Validation.OLDEST_MODEL_YEAR + 2];
        String[] yearLabels = new String[years.length];
        yearLabels[0] = "선택 안 함";
        for (int i = 1; i < years.length; i++) {
            years[i] = newest - (i - 1); // 최신 연도가 위로
            yearLabels[i] = years[i] + "년식";
        }
        Ui.setOptions(b.vehicleYear, yearLabels, 0);

        DateFields.attach(b.vehicleDate, fragments, "차량 등록일");
        b.vehicleDateClear.setOnClickListener(v -> b.vehicleDate.setText(""));
    }

    /** 기존 차량 값으로 채웁니다. null이면 빈 폼. */
    public void fill(@Nullable Vehicle v) {
        if (v == null) return;
        b.vehicleBrand.setSelection(Catalog.BRANDS.indexOf(v.logo));
        showModelSuggestions(v.logo);
        b.vehicleModel.setText(v.model, false);
        b.vehicleYear.setSelection(yearIndex(v.modelYear));
        b.vehicleName.setText(v.name);
        b.vehicleOdometer.setText(Format.plain(v.odometer));
        b.vehicleDate.setText(v.registrationDate);
    }

    /**
     * 입력값을 읽고 검사합니다. 잘못된 값이면 IllegalArgumentException.
     * @param previous 수정 중인 차량(단위·테마 설정을 이어받음). 새 차량이면 null.
     */
    public Vehicle read(@Nullable Vehicle previous) {
        Vehicle v = new Vehicle();
        v.id = previous == null ? Ids.newId() : previous.id;
        v.logo = Catalog.BRANDS.keyAt(b.vehicleBrand.getSelectedItemPosition());
        v.model = Validation.required(Ui.text(b.vehicleModel), "차종");
        v.modelYear = years[b.vehicleYear.getSelectedItemPosition()];
        String nickname = Ui.text(b.vehicleName);
        v.name = nickname.isEmpty() ? v.model : nickname;
        v.odometer = Validation.number(Ui.text(b.vehicleOdometer), "현재 주행거리", false);
        v.registrationDate = Ui.text(b.vehicleDate);
        if (!v.registrationDate.isEmpty()) Validation.date(v.registrationDate);
        if (previous != null) {
            v.unit = previous.unit;
            v.theme = previous.theme;
        }
        Validation.vehicle(v);
        return v;
    }

    public TextView errorView() {
        return b.vehicleError;
    }

    private void showModelSuggestions(String brandKey) {
        b.vehicleModel.setAdapter(new ArrayAdapter<>(b.vehicleModel.getContext(),
                android.R.layout.simple_dropdown_item_1line, VehicleModels.forBrand(brandKey)));
    }

    private int yearIndex(int year) {
        for (int i = 0; i < years.length; i++) if (years[i] == year) return i;
        return 0;
    }
}
