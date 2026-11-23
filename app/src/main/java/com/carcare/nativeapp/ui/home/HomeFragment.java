package com.carcare.nativeapp.ui.home;

import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.FragmentHomeBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.DueCalculator;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.DueCards;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.RecordCards;
import com.carcare.nativeapp.ui.common.Ui;
import java.util.List;

/** 홈 탭: 차량 요약, 빠른 기록, 이번 달 유지비, 다음 관리 항목, 최근 기록. 레이아웃: fragment_home.xml */
public class HomeFragment extends GarageFragment {
    private static final int DUE_ITEMS_SHOWN = 2;
    private static final int RECENT_RECORDS_SHOWN = 3;

    private FragmentHomeBinding b;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentHomeBinding.bind(view);
        b.recordOdometer.setOnClickListener(v -> openRecordEditor(RecordType.ODOMETER, null));
        b.addFuel.setOnClickListener(v -> openRecordEditor(RecordType.FUEL, null));
        b.addMaintenance.setOnClickListener(v -> openRecordEditor(RecordType.MAINTENANCE, null));
        b.addTuning.setOnClickListener(v -> openRecordEditor(RecordType.TUNING, null));
        b.addMemo.setOnClickListener(v -> openRecordEditor(RecordType.DRIVE_MEMO, null));
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        Format f = Format.of(g);

        b.vehicleName.setText(g.vehicle.name);
        b.vehicleModel.setText(g.vehicle.model);
        b.vehicleBrand.setText(Catalog.BRANDS.labelOf(g.vehicle.logo));
        b.odometer.setText(f.distance(VehicleStats.currentOdometer(g.vehicle, g.entries)));

        String thisMonth = Ids.today().substring(0, 7);
        b.monthUpkeep.setText(Format.money(VehicleStats.upkeepCostInMonth(g.entries, thisMonth)));
        b.efficiency.setText("평균 연비  " + f.efficiency(VehicleStats.averageEfficiency(g.entries)));

        List<DueCalculator.Due> due = DueCalculator.calculate(g.vehicle, g.entries, g.rules);
        b.dueList.removeAllViews();
        for (int i = 0; i < Math.min(DUE_ITEMS_SHOWN, due.size()); i++) {
            DueCalculator.Due d = due.get(i);
            DueCards.add(b.dueList, d, f, () -> openRuleEditor(d.rule));
        }
        Ui.visible(b.dueEmpty, due.isEmpty());

        b.recentList.removeAllViews();
        for (int i = 0; i < Math.min(RECENT_RECORDS_SHOWN, g.entries.size()); i++) {
            Entry entry = g.entries.get(i);
            RecordCards.add(b.recentList, entry, f, () -> openRecordEditor(entry.recordType(), entry));
        }
        Ui.visible(b.recentEmpty, g.entries.isEmpty());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
