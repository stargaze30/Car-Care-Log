package com.carcare.nativeapp.ui.care;

import android.view.View;
import android.view.ViewGroup;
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
import java.util.List;

/** 관리 탭: 내 차 정보, 소모품별 교체 시기, 정비 항목 설정. 레이아웃: fragment_care.xml */
public class CareFragment extends GarageFragment {
    private FragmentCareBinding b;
    /** 내 차 정보의 "자세히 보기"가 펼쳐져 있는지 (탭을 오가도 유지). */
    private boolean showSpecDetails;

    public CareFragment() {
        super(R.layout.fragment_care);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentCareBinding.bind(view);
        b.addMaintenance.setOnClickListener(v -> openRecordEditor(RecordType.MAINTENANCE, null));
        b.addRule.setOnClickListener(v -> openRuleEditor(null));
        b.editSpecs.setOnClickListener(v -> VehicleSpecsDialog.open(getParentFragmentManager()));
        b.toggleSpecDetails.setOnClickListener(v -> {
            showSpecDetails = !showSpecDetails;
            updateSpecDetails();
        });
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

    /**
     * 내 차 정보: 엔진오일(정비 기록에서 자동)·타이어·와이퍼는 저장된 것만 요약해서 보이고,
     * 나머지(배터리·부품번호·직접 추가한 항목)는 "자세히 보기"를 눌러야 보입니다.
     */
    private void renderSpecs(GarageSnapshot g) {
        b.specRows.removeAllViews();
        Entry oil = VehicleSpecs.latestOilChange(g.entries);
        if (oil != null) {
            String summary = VehicleSpecs.oilSummary(oil);
            String note = (oil.partInfo.isEmpty() ? "" : oil.partInfo + " · ") + Format.recordDate(oil.date) + " 교체 기록";
            addSpecRow(b.specRows, "엔진오일", summary.isEmpty() ? oil.partInfo : summary, summary.isEmpty() ? Format.recordDate(oil.date) + " 교체 기록" : note);
        }
        VehicleSpecs.Summary tire = VehicleSpecs.tire(g.specs);
        if (tire != null) addSpecRow(b.specRows, VehicleSpecs.GROUP_TIRE, tire.value, tire.note);
        VehicleSpecs.Summary wiper = VehicleSpecs.wiper(g.specs);
        if (wiper != null) addSpecRow(b.specRows, VehicleSpecs.GROUP_WIPER, wiper.value, wiper.note);

        b.specDetailRows.removeAllViews();
        List<VehicleSpec> details = VehicleSpecs.details(g.specs);
        for (VehicleSpec spec : details) addSpecRow(b.specDetailRows, spec.label, spec.value, "");
        if (details.isEmpty()) showSpecDetails = false;
        Ui.visible(b.toggleSpecDetails, !details.isEmpty());
        updateSpecDetails();

        Ui.visible(b.specEmpty, b.specRows.getChildCount() == 0 && details.isEmpty());
    }

    private void updateSpecDetails() {
        Ui.visible(b.specDetailRows, showSpecDetails);
        b.toggleSpecDetails.setText(showSpecDetails ? "간단히 보기" : "자세히 보기");
        b.toggleSpecDetails.setIconResource(showSpecDetails ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
    }

    private void addSpecRow(ViewGroup parent, String label, String value, String note) {
        ItemSpecRowBinding row = ItemSpecRowBinding.inflate(getLayoutInflater(), parent, true);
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
