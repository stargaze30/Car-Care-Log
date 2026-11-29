package com.carcare.nativeapp.ui.home;

import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.FragmentHomeBinding;
import com.carcare.nativeapp.domain.DrivingPace;
import com.carcare.nativeapp.domain.DueCalculator;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.DueCards;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.RecordCards;
import com.carcare.nativeapp.ui.common.Ui;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
        b.vehicleDescription.setText(Format.vehicleDescription(g.vehicle));
        b.odometer.setText(f.distance(VehicleStats.currentOdometer(g.vehicle, g.entries)));
        Ui.textOrHide(b.pace, paceText(g, f));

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
            RecordCards.add(b.recentList, entry, g.entries, g.attachments, f, () -> openRecordEditor(entry.recordType(), entry));
        }
        Ui.visible(b.recentEmpty, g.entries.isEmpty());
    }

    /**
     * 주행 패턴 한 줄. 예: "하루 평균 약 40 km · 현재 46,000 km 예상"
     * 마지막 주행거리 기록이 30일 넘었으면 기록을 부탁합니다.
     */
    private static String paceText(GarageSnapshot g, Format f) {
        LocalDate today = LocalDate.now();
        DrivingPace pace = DrivingPace.estimate(g.entries);
        LocalDate last = DrivingPace.lastReadingDate(g.entries);
        StringBuilder text = new StringBuilder();
        if (pace != null) {
            text.append("하루 평균 약 ").append(f.distance(Math.round(pace.kmPerDay)));
            if (pace.lastDate.isBefore(today)) {
                text.append(" · 현재 ").append(f.distance(Math.round(pace.estimatedOdometer(today) / 10.0) * 10)).append(" 예상");
            }
        }
        if (DrivingPace.isStale(g.entries, today) && last != null) {
            if (text.length() > 0) text.append('\n');
            text.append("마지막 주행거리 기록이 ").append(ChronoUnit.DAYS.between(last, today)).append("일 전이에요. 지금 주행거리를 기록해 주세요.");
        }
        return text.toString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
