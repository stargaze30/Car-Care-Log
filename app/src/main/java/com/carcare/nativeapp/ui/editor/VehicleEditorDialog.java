package com.carcare.nativeapp.ui.editor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.databinding.VehicleEditorBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;

/** 차량 추가/수정 창. 레이아웃: vehicle_editor.xml */
public class VehicleEditorDialog extends EditorDialog {
    public static final String TAG = "vehicle-editor";
    private static final String ARG_VEHICLE_ID = "vehicleId";

    /** 수정 중인 차량. 새 차량이면 null. */
    @Nullable private Vehicle previous;
    private VehicleEditorBinding form;

    /** vehicleId가 null이면 새 차량 추가. */
    public static void open(FragmentManager fm, @Nullable String vehicleId) {
        VehicleEditorDialog dialog = new VehicleEditorDialog();
        dialog.setArguments(args(ARG_VEHICLE_ID, vehicleId));
        dialog.show(fm, TAG);
    }

    @Override
    protected boolean load(@NonNull Bundle args) {
        String vehicleId = args.getString(ARG_VEHICLE_ID);
        if (vehicleId == null) return true;
        previous = garage.findVehicle(vehicleId);
        return previous != null;
    }

    @Override
    protected String title() {
        return previous == null ? "새 차량 추가" : "차량 정보 수정";
    }

    @Override
    protected View createForm(LayoutInflater inflater) {
        form = VehicleEditorBinding.inflate(inflater);
        Ui.setOptions(form.vehicleLogo, Catalog.BRANDS.labels(),
                previous == null ? 0 : Catalog.BRANDS.indexOf(previous.logo));
        if (previous == null) {
            form.vehicleOdometer.setText("0");
        } else {
            form.vehicleName.setText(previous.name);
            form.vehicleModel.setText(previous.model);
            form.vehicleOdometer.setText(Format.plain(previous.odometer));
            form.vehicleDate.setText(previous.registrationDate);
        }
        return form.getRoot();
    }

    @Override
    protected TextView errorView() {
        return form.vehicleError;
    }

    @Override
    protected SaveAction readForm() {
        Vehicle v = new Vehicle();
        v.id = previous == null ? Ids.newId() : previous.id;
        v.name = Validation.required(Ui.text(form.vehicleName), "차량명");
        v.model = Ui.text(form.vehicleModel);
        v.logo = Catalog.BRANDS.keyAt(form.vehicleLogo.getSelectedItemPosition());
        v.odometer = Validation.number(Ui.text(form.vehicleOdometer), "주행거리", false);
        v.registrationDate = Ui.text(form.vehicleDate);
        if (!v.registrationDate.isEmpty()) Validation.date(v.registrationDate);
        if (previous != null) {
            v.unit = previous.unit;
            v.theme = previous.theme;
        }
        boolean isNew = previous == null;
        return (onSaved, onError) -> viewModel.saveVehicle(v, isNew, onSaved, onError);
    }
}
