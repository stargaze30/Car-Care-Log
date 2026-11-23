package com.carcare.nativeapp.ui.stats;

import android.view.LayoutInflater;
import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.FragmentStatsBinding;
import com.carcare.nativeapp.databinding.ItemLabelValueBinding;
import com.carcare.nativeapp.databinding.ItemMonthCostBinding;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.Ui;
import java.util.Map;

/** 통계 탭: 총 지출, 연비, 월별 지출, 정비 항목별 비용. 레이아웃: fragment_stats.xml */
public class StatsFragment extends GarageFragment {
    private FragmentStatsBinding b;

    public StatsFragment() {
        super(R.layout.fragment_stats);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentStatsBinding.bind(view);
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        Format f = Format.of(g);
        VehicleStats.Summary s = VehicleStats.summarize(g.vehicle, g.entries);

        b.totalCost.setText("총 차량 지출  " + Format.money(s.totalCost()));
        b.fuelAndMaintenance.setText("주유  " + Format.money(s.fuelCost) + " / 정비  " + Format.money(s.maintenanceCost));
        b.tuningCost.setText("튜닝  " + Format.money(s.tuningCost));
        b.totalLiters.setText("누적 주유량  " + Format.number(s.liters) + " L");
        b.efficiency.setText("평균 연비  " + f.efficiency(s.averageEfficiency));
        Double perKm = s.upkeepCostPerKm();
        Ui.textOrHide(b.costPerDistance, perKm == null ? "" : "거리당 유지비  " + f.costPerDistance(perKm));

        renderMonths(s);
        renderMaintenanceItems(s);
    }

    /** 최근 달이 위로. 막대 길이는 가장 많이 쓴 달 대비 비율. */
    private void renderMonths(VehicleStats.Summary s) {
        b.monthList.removeAllViews();
        long max = 1;
        for (VehicleStats.MonthCost cost : s.months.values()) max = Math.max(max, cost.total());

        LayoutInflater inflater = getLayoutInflater();
        for (String month : s.months.descendingKeySet()) {
            VehicleStats.MonthCost cost = s.months.get(month);
            ItemMonthCostBinding row = ItemMonthCostBinding.inflate(inflater, b.monthList, true);
            row.title.setText(month + "  " + Format.money(cost.total()));
            row.breakdown.setText("주유 " + Format.money(cost.fuel) + " · 정비 " + Format.money(cost.maintenance)
                    + " · 튜닝 " + Format.money(cost.tuning));
            row.bar.setProgress((int) (1000.0 * cost.total() / max));
        }
        Ui.visible(b.monthEmpty, s.months.isEmpty());
    }

    private void renderMaintenanceItems(VehicleStats.Summary s) {
        b.itemList.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        for (Map.Entry<String, Long> item : s.maintenanceByItem) {
            ItemLabelValueBinding row = ItemLabelValueBinding.inflate(inflater, b.itemList, true);
            row.label.setText(item.getKey());
            row.value.setText(Format.money(item.getValue()));
        }
        Ui.visible(b.itemList, !s.maintenanceByItem.isEmpty());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
