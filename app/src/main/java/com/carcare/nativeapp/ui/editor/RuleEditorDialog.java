package com.carcare.nativeapp.ui.editor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentManager;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.RuleEditorBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.Validation;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.Ui;

/** 소모품 교체 주기 추가/수정 창. 레이아웃: rule_editor.xml */
public class RuleEditorDialog extends EditorDialog {
    public static final String TAG = "rule-editor";
    private static final String ARG_RULE_ID = "ruleId";

    /** 수정 중인 규칙. 새 규칙이면 null. */
    @Nullable private Rule previous;
    private RuleEditorBinding form;

    /** ruleId가 null이면 새 교체 주기 추가. */
    public static void open(FragmentManager fm, @Nullable String ruleId) {
        RuleEditorDialog dialog = new RuleEditorDialog();
        dialog.setArguments(args(ARG_RULE_ID, ruleId));
        dialog.show(fm, TAG);
    }

    @Override
    protected boolean load(@NonNull Bundle args) {
        String ruleId = args.getString(ARG_RULE_ID);
        if (ruleId == null) return true;
        previous = garage.findRule(ruleId);
        return previous != null;
    }

    @Override
    protected String title() {
        return "소모품 교체 주기";
    }

    @Override
    protected View createForm(LayoutInflater inflater) {
        form = RuleEditorBinding.inflate(inflater);
        Ui.showMaintenanceSuggestions(form.ruleItem);
        if (previous != null) {
            form.ruleItem.setText(previous.item, false);
            form.ruleKm.setText(previous.intervalKm == null ? "" : Format.plain(previous.intervalKm));
            form.ruleMonths.setText(previous.intervalMonths == null ? "" : previous.intervalMonths.toString());
            form.ruleEnabled.setChecked(previous.enabled);
        }
        return form.getRoot();
    }

    @Override
    protected TextView errorView() {
        return form.ruleError;
    }

    @Override
    protected void addButtons(AlertDialog.Builder builder) {
        if (previous == null) return;
        Rule target = previous;
        GarageViewModel vm = viewModel;
        builder.setNeutralButton("삭제", (d, w) -> vm.deleteRule(target));
    }

    @Override
    protected SaveAction readForm() {
        Rule r = new Rule();
        r.id = previous == null ? Ids.newId() : previous.id;
        r.vehicleId = garage.vehicle.id;
        r.item = Validation.required(Ui.text(form.ruleItem), "항목");
        r.enabled = form.ruleEnabled.isChecked();
        r.orderIndex = previous == null ? garage.rules.size() : previous.orderIndex;
        String km = Ui.text(form.ruleKm);
        if (!km.isEmpty()) r.intervalKm = Validation.number(km, "거리 주기", true);
        r.intervalMonths = Validation.intervalMonths(Ui.text(form.ruleMonths));
        if (r.enabled && r.intervalKm == null && r.intervalMonths == null) {
            throw new IllegalArgumentException("거리 또는 기간 주기를 입력해 주세요.");
        }
        return (onSaved, onError) -> viewModel.saveRule(r, onSaved, onError);
    }
}
