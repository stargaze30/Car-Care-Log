package com.carcare.nativeapp.ui.stats;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.FragmentStatsBinding;
import com.carcare.nativeapp.databinding.ItemCostBarBinding;
import com.carcare.nativeapp.databinding.ItemLabelValueBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.stats.chart.LineChartView;
import com.carcare.nativeapp.ui.stats.chart.StackedBarChartView;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 통계 탭: 요약, 월별 지출(누적 막대), 연비 추이(꺾은선), 정비 항목별 비용, 월별 내역 표.
 * 레이아웃: fragment_stats.xml / 그래프: ui/stats/chart/
 */
public class StatsFragment extends GarageFragment {
    private static final int MONTHS_SHOWN = 12;

    private FragmentStatsBinding b;
    private Format format;
    private VehicleStats.Summary summary;
    private List<YearMonth> shownMonths = new ArrayList<>();
    private List<VehicleStats.EfficiencyPoint> trend = new ArrayList<>();
    private Double averageEfficiency;
    /** 사용자가 고른 달("YYYY-MM"). null이면 가장 최근 달. 데이터가 바뀌어도 유지합니다. */
    @Nullable private String selectedMonth;
    /** 사용자가 고른 연비 점. null이면 가장 최근 점. */
    @Nullable private Integer selectedPoint;

    public StatsFragment() {
        super(R.layout.fragment_stats);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentStatsBinding.bind(view);
        b.monthLegend.setText(legend());
        b.monthChart.setOnBarSelectedListener(index -> {
            selectedMonth = shownMonths.get(index).toString();
            showMonthDetail(shownMonths.get(index));
        });
        b.efficiencyChart.setOnPointSelectedListener(index -> {
            selectedPoint = index;
            showEfficiencyDetail(index);
        });
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        format = Format.of(g);
        summary = VehicleStats.summarize(g.vehicle, g.entries);
        trend = VehicleStats.efficiencyTrend(g.entries);
        averageEfficiency = summary.averageEfficiency;

        renderSummary();
        renderMonthChart();
        renderEfficiencyChart();
        renderMaintenanceItems();
        renderMonthTable();
    }

    // ================================================================ 요약

    private void renderSummary() {
        b.totalCost.setText("총 차량 지출  " + Format.money(summary.totalCost()));
        b.fuelAndMaintenance.setText("주유  " + Format.money(summary.fuelCost) + " / 정비  " + Format.money(summary.maintenanceCost));
        b.tuningCost.setText("튜닝  " + Format.money(summary.tuningCost));
        b.totalLiters.setText("누적 주유량  " + Format.number(summary.liters) + " L");
        b.efficiency.setText("평균 연비  " + format.efficiency(averageEfficiency));
        Double perKm = summary.upkeepCostPerKm();
        Ui.textOrHide(b.costPerDistance, perKm == null ? "" : "거리당 유지비  " + format.costPerDistance(perKm));
    }

    // ================================================================ 월별 지출

    private void renderMonthChart() {
        YearMonth thisMonth = YearMonth.parse(Ids.today().substring(0, 7));
        shownMonths = VehicleStats.monthRange(summary.months.keySet(), thisMonth, MONTHS_SHOWN);
        boolean empty = shownMonths.isEmpty();
        Ui.visible(b.monthChart, !empty);
        Ui.visible(b.monthLegend, !empty);
        Ui.visible(b.monthDetail, !empty);
        Ui.visible(b.monthEmpty, empty);
        if (empty) return;

        List<StackedBarChartView.Bar> bars = new ArrayList<>();
        int selected = shownMonths.size() - 1;
        long biggest = -1;
        YearMonth biggestMonth = null;
        for (int i = 0; i < shownMonths.size(); i++) {
            YearMonth month = shownMonths.get(i);
            VehicleStats.MonthCost cost = costOf(month);
            bars.add(new StackedBarChartView.Bar(month.getMonthValue() + "월", cost.fuel, cost.maintenance, cost.tuning));
            if (month.toString().equals(selectedMonth)) selected = i;
            if (cost.total() > biggest) {
                biggest = cost.total();
                biggestMonth = month;
            }
        }
        b.monthChart.setData(bars, seriesColors(), selected, Format::shortMoney);
        b.monthChart.setContentDescription("월별 지출 그래프, 최근 " + shownMonths.size() + "개월. 가장 많이 쓴 달은 "
                + monthName(biggestMonth) + " " + Format.money(biggest));
        showMonthDetail(shownMonths.get(selected));
    }

    private void showMonthDetail(YearMonth month) {
        VehicleStats.MonthCost cost = costOf(month);
        SpannableStringBuilder text = new SpannableStringBuilder();
        appendBold(text, monthName(month) + " · " + Format.money(cost.total()));
        text.append("\n주유 ").append(Format.money(cost.fuel))
                .append(" · 정비 ").append(Format.money(cost.maintenance))
                .append(" · 튜닝 ").append(Format.money(cost.tuning));
        b.monthDetail.setText(text);
    }

    private VehicleStats.MonthCost costOf(YearMonth month) {
        VehicleStats.MonthCost cost = summary.months.get(month.toString());
        return cost == null ? new VehicleStats.MonthCost() : cost;
    }

    // ================================================================ 연비 추이

    private void renderEfficiencyChart() {
        boolean empty = trend.isEmpty();
        Ui.visible(b.efficiencyChart, !empty);
        Ui.visible(b.efficiencyDetail, !empty);
        Ui.visible(b.efficiencyLegend, !empty);
        Ui.visible(b.efficiencyEmpty, empty);
        if (empty) return;

        List<LineChartView.Point> points = new ArrayList<>();
        for (VehicleStats.EfficiencyPoint p : trend) {
            points.add(new LineChartView.Point(p.date.substring(5).replace('-', '.'), format.toDisplay(p.kmPerLiter)));
        }
        int selected = selectedPoint != null && selectedPoint < points.size() ? selectedPoint : points.size() - 1;
        b.efficiencyChart.setData(points, color(R.color.chart_fuel), format.toDisplay(averageEfficiency), selected,
                Format::trimDecimal);
        b.efficiencyLegend.setText(efficiencyLegend());
        b.efficiencyChart.setContentDescription("연비 추이 그래프, 주유 구간 " + points.size() + "개, 평균 "
                + format.efficiency(averageEfficiency));
        showEfficiencyDetail(selected);
    }

    private void showEfficiencyDetail(int index) {
        VehicleStats.EfficiencyPoint p = trend.get(index);
        double difference = format.toDisplay(p.kmPerLiter) - format.toDisplay(averageEfficiency);
        String compare = Math.abs(difference) < 0.05
                ? "평균과 같음"
                : "평균보다 " + Format.trimDecimal(Math.abs(difference)) + (difference > 0 ? " 높음" : " 낮음");
        SpannableStringBuilder text = new SpannableStringBuilder();
        appendBold(text, p.date + " 주유 · " + format.efficiency(p.kmPerLiter));
        text.append("\n").append(compare);
        b.efficiencyDetail.setText(text);
    }

    // ================================================================ 정비 항목별 비용

    private void renderMaintenanceItems() {
        b.itemList.removeAllViews();
        List<Map.Entry<String, Long>> items = summary.maintenanceByItem;
        Ui.visible(b.itemEmpty, items.isEmpty());
        if (items.isEmpty()) return;

        long max = Math.max(1, items.get(0).getValue()); // 비싼 순으로 정렬돼 있음
        LayoutInflater inflater = getLayoutInflater();
        for (Map.Entry<String, Long> item : items) {
            ItemCostBarBinding row = ItemCostBarBinding.inflate(inflater, b.itemList, true);
            row.label.setText(item.getKey());
            row.value.setText(Format.money(item.getValue()));
            row.bar.setProgress((int) (1000.0 * item.getValue() / max));
        }
    }

    // ================================================================ 월별 내역 표

    private void renderMonthTable() {
        b.monthTable.removeAllViews();
        Ui.visible(b.monthTableCard, !summary.months.isEmpty());
        LayoutInflater inflater = getLayoutInflater();
        for (Map.Entry<String, VehicleStats.MonthCost> month : summary.months.descendingMap().entrySet()) {
            ItemLabelValueBinding row = ItemLabelValueBinding.inflate(inflater, b.monthTable, true);
            row.label.setText(monthName(YearMonth.parse(month.getKey())));
            row.value.setText(Format.money(month.getValue().total()));
        }
    }

    // ================================================================ 도우미

    /** "● 주유   ● 정비   ● 튜닝" — 점만 계열 색, 글자는 기본 글자색. */
    private CharSequence legend() {
        String[] names = {"주유", "정비", "튜닝"};
        int[] colors = seriesColors();
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (i > 0) text.append("     ");
            int start = text.length();
            text.append("●");
            text.setSpan(new ForegroundColorSpan(colors[i]), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append(" ").append(names[i]);
        }
        return text;
    }

    /** "● 구간 연비     ┄ 평균 13.3 km/L" */
    private CharSequence efficiencyLegend() {
        SpannableStringBuilder text = new SpannableStringBuilder();
        int start = text.length();
        text.append("●");
        text.setSpan(new ForegroundColorSpan(color(R.color.chart_fuel)), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append(" 구간 연비     ┄ 평균 ").append(format.efficiency(averageEfficiency));
        return text;
    }

    /** 순서: 주유, 정비, 튜닝 (MonthCost와 같은 순서) */
    private int[] seriesColors() {
        return new int[]{color(R.color.chart_fuel), color(R.color.chart_maintenance), color(R.color.chart_tuning)};
    }

    private int color(int resId) {
        return ContextCompat.getColor(requireContext(), resId);
    }

    private static String monthName(YearMonth month) {
        return month.getYear() + "년 " + month.getMonthValue() + "월";
    }

    private static void appendBold(SpannableStringBuilder text, String value) {
        int start = text.length();
        text.append(value);
        text.setSpan(new StyleSpan(Typeface.BOLD), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
