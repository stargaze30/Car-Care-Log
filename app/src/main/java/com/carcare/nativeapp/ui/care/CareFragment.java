package com.carcare.nativeapp.ui.care;

import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.FragmentCareBinding;
import com.carcare.nativeapp.domain.DueCalculator;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.common.DueCards;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;

/** 관리 탭: 소모품별 교체 시기와 교체 주기 설정. 레이아웃: fragment_care.xml */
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
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        Format f = Format.of(g);

        b.dueList.removeAllViews();
        for (DueCalculator.Due due : DueCalculator.calculate(g.vehicle, g.entries, g.rules)) {
            DueCards.add(b.dueList, due, f, () -> openRuleEditor(due.rule));
        }

        b.disabledList.removeAllViews();
        for (Rule rule : g.rules) {
            if (!rule.enabled) DueCards.addDisabled(b.disabledList, rule, () -> openRuleEditor(rule));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
