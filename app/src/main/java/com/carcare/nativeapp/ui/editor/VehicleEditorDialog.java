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

/** 차량 추가/수정 창. 입력 칸은 VehicleForm(vehicle_form.xml)과 첫 실행 등록 화면이 공유합니다. */
public class VehicleEditorDialog extends EditorDialog {
    public static final String TAG = "vehicle-editor";
    private static final String ARG_VEHICLE_ID = "vehicleId";

    /** 수정 중인 차량. 새 차량이면 null. */
    @Nullable private Vehicle previous;
    private VehicleForm form;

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
        VehicleEditorBinding binding = VehicleEditorBinding.inflate(inflater);
        form = new VehicleForm(binding.form, getChildFragmentManager());
        form.fill(previous);
        return binding.getRoot();
    }

    @Override
    protected TextView errorView() {
        return form.errorView();
    }

    @Override
    protected SaveAction readForm() {
        Vehicle v = form.read(previous);
        boolean isNew = previous == null;
        return (onSaved, onError) -> viewModel.saveVehicle(v, isNew, onSaved, onError);
    }
}
