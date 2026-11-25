package com.carcare.nativeapp.ui.care;

import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.databinding.FragmentCareBinding;
import com.carcare.nativeapp.databinding.ItemSpecRowBinding;
import com.carcare.nativeapp.domain.DueCalculator;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.VehicleSpecs;
import com.carcare.nativeapp.ui.common.DueCards;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.editor.VehicleSpecsDialog;

/** 관리 탭: 내 차 정보, 소모품별 교체 시기, 정비 항목 설정. 레이아웃: fragment_care.xml */
public class CareFragment extends GarageFragment {
    private FragmentCareBinding b;

    public CareFragment() {
        super(R.layout.fragment_care);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentCareBinding.bind(view);
        b.addMaintenance.setOnClickListener(v -> openRecordEditor(RecordType.MAINTENANCE, null));
        b.addRule.setOnClickListener(v -> openRuleEditor(null));
        b.editSpecs.setOnClickListener(v -> VehicleSpecsDialog.open(getParentFragmentManager()));
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        Format f = Format.of(g);
        renderSpecs(g);

        b.dueList.removeAllViews();
        for (DueCalculator.Due due : DueCalculator.calculate(g.vehicle, g.entries, g.rules)) {
            DueCards.add(b.dueList, due, f, () -> openRuleEditor(due.rule));
        }

        b.disabledList.removeAllViews();
        for (Rule rule : g.rules) {
            if (!rule.enabled) DueCards.addDisabled(b.disabledList, rule, () -> openRuleEditor(rule));
        }
    }

    /** 내 차 정보: 최근 엔진오일(정비 기록에서 자동) + 사용자가 적어 둔 항목들. */
    private void renderSpecs(GarageSnapshot g) {
        b.specRows.removeAllViews();
        Entry oil = VehicleSpecs.latestOilChange(g.entries);
        if (oil != null) {
            String summary = VehicleSpecs.oilSummary(oil);
            String note = (oil.partInfo.isEmpty() ? "" : oil.partInfo + " · ") + Format.recordDate(oil.date) + " 교체 기록";
            addSpecRow("엔진오일", summary.isEmpty() ? oil.partInfo : summary, summary.isEmpty() ? Format.recordDate(oil.date) + " 교체 기록" : note);
        }
        for (VehicleSpec spec : g.specs) addSpecRow(spec.label, spec.value, "");
        Ui.visible(b.specEmpty, b.specRows.getChildCount() == 0);
    }

    private void addSpecRow(String label, String value, String note) {
        ItemSpecRowBinding row = ItemSpecRowBinding.inflate(getLayoutInflater(), b.specRows, true);
        row.label.setText(label);
        row.value.setText(value);
        Ui.textOrHide(row.note, note);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
