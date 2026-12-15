package com.carcare.nativeapp.widget;

import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.domain.DueCalculator;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.Format;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 홈 화면 위젯에 쓸 글자들. 안드로이드 화면 코드(RemoteViews)와 나눠 두어 단위 테스트로 확인합니다.
 * 위젯에 그리는 일은 {@link CarWidget}.
 */
public final class WidgetSummary {
    /** 위젯에 보여 줄 다음 교체 항목 수. 늘리면 layout/widget_car.xml의 줄도 늘리세요. */
    public static final int DUE_ROWS = 2;

    public static final class Row {
        public final String item;
        public final String detail;
        /** 교체 임박·지남이면 true (빨간 글자). */
        public final boolean urgent;

        Row(String item, String detail, boolean urgent) {
            this.item = item;
            this.detail = detail;
            this.urgent = urgent;
        }
    }

    /** null이면 등록된 차량이 없음. */
    public final String vehicleId;
    public final String vehicleName;
    /** 예: "46,150 km" */
    public final String odometer;
    public final List<Row> rows;
    /** 보여 줄 교체 항목이 없을 때 대신 보여 줄 글자. */
    public final String emptyText;

    private WidgetSummary(String vehicleId, String vehicleName, String odometer, List<Row> rows, String emptyText) {
        this.vehicleId = vehicleId;
        this.vehicleName = vehicleName;
        this.odometer = odometer;
        this.rows = rows;
        this.emptyText = emptyText;
    }

    /** 차량을 아직 등록하지 않았을 때. */
    public static WidgetSummary noVehicle() {
        return new WidgetSummary(null, "Car Care Log", "", Collections.emptyList(), "앱을 열어 차량을 등록해 주세요.");
    }

    /** 지금 선택된 차량 기준. */
    public static WidgetSummary of(GarageSnapshot g, LocalDate today) {
        Format f = Format.of(g);
        List<Row> rows = new ArrayList<>();
        for (DueCalculator.Due due : DueCalculator.calculate(g.vehicle, g.entries, g.rules, today)) {
            if (due.rule.intervalKm == null && due.rule.intervalMonths == null) continue; // 이름만 있는 항목
            rows.add(row(due, f, today));
            if (rows.size() == DUE_ROWS) break;
        }
        String odometer = f.distance(VehicleStats.currentOdometer(g.vehicle, g.entries));
        return new WidgetSummary(g.vehicle.id, g.vehicle.name, odometer, rows,
                "교체 주기를 정해 두면 여기에 보여요.");
    }

    /**
     * 한 항목의 오른쪽 글자.
     * 예: "1,200 km 남음 · 1월 15일 예상", "30일 남음", "300 km 초과", "정비 기록 없음"
     */
    static Row row(DueCalculator.Due due, Format f, LocalDate today) {
        boolean urgent = due.status == DueCalculator.Status.OVERDUE || due.status == DueCalculator.Status.SOON;
        if (due.lastService == null) return new Row(due.rule.item, "정비 기록 없음", false);

        if (due.status == DueCalculator.Status.OVERDUE) {
            String over;
            if (due.remainingKm != null && due.remainingKm < 0) over = f.distance(-due.remainingKm) + " 초과";
            else if (due.daysRemaining != null && due.daysRemaining < 0) over = (-due.daysRemaining) + "일 지남";
            else over = "교체 시기 지남"; // 오늘이 예정일
            return new Row(due.rule.item, over, true);
        }

        boolean byTime = due.remainingKm == null || due.leadingBasis() == DueCalculator.Basis.TIME;
        if (byTime && due.daysRemaining != null) {
            return new Row(due.rule.item, due.daysRemaining + "일 남음", urgent);
        }
        if (due.remainingKm == null) return new Row(due.rule.item, due.status.label, urgent);
        String text = f.distance(due.remainingKm) + " 남음";
        LocalDate expected = due.expectedDate(today);
        if (expected != null && expected.isAfter(today)) text += " · " + Format.monthDay(expected) + " 예상";
        return new Row(due.rule.item, text, urgent);
    }
}
