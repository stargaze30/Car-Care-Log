package com.carcare.nativeapp.ui.editor;

import android.content.Context;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.fragment.app.FragmentActivity;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.GarageViewModel;
import java.util.function.Consumer;

/** 간단한 목록 선택 대화상자. */
public final class Pickers {
    private Pickers() {}

    /** "새로운 기록" → 기록 종류 고르기. */
    public static void chooseRecordType(Context context, Consumer<RecordType> onChosen) {
        new MaterialAlertDialogBuilder(context)
                .setTitle("새로운 기록")
                .setItems(RecordType.labels(), (dialog, index) -> onChosen.accept(RecordType.values()[index]))
                .show();
    }

    /** 차량 전환. 마지막 줄은 "새 차량 추가". */
    public static void chooseVehicle(FragmentActivity activity, GarageViewModel viewModel) {
        GarageSnapshot g = viewModel.current();
        if (g == null) return;
        int count = g.vehicles.size();
        String[] names = new String[count + 1];
        for (int i = 0; i < count; i++) names[i] = g.vehicles.get(i).name;
        names[count] = "+ 새 차량 추가";

        new MaterialAlertDialogBuilder(activity)
                .setTitle("차량 선택")
                .setItems(names, (dialog, index) -> {
                    if (index == count) VehicleEditorDialog.open(activity.getSupportFragmentManager(), null);
                    else viewModel.selectVehicle(g.vehicles.get(index).id);
                })
                .show();
    }
}
