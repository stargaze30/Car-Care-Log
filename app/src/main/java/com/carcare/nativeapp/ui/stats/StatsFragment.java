package com.carcare.nativeapp.ui.stats;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.DialogMonthRangeBinding;
import com.carcare.nativeapp.databinding.FragmentStatsBinding;
import com.carcare.nativeapp.databinding.ItemCostBarBinding;
import com.carcare.nativeapp.databinding.ItemLabelValueBinding;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.stats.chart.LineChartView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.carcare.nativeapp.ui.stats.chart.StackedBarChartView;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 통계 탭: 월별 지출(누적 막대, 3·6개월·직접 선택), 연비 추이(꺾은선), 정비 항목별 비용,
 * 지출 요약(올해·연도별·전체), 월별 내역 표.
 * 레이아웃: fragment_stats.xml / 그래프: ui/stats/chart/
 */
public class StatsFragment extends GarageFragment {
    /** 월별 지출 기간 메뉴. 순서대로 최근 3개월, 최근 6개월, 직접 선택. */
    private static final String[] MONTH_PERIODS = {"최근 3개월", "최근 6개월", "직접 선택…"};
    private static final int CUSTOM_MONTHS = 0;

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
    /** 지출 요약 기간: 연도("2026") 또는 ALL_PERIOD. null이면 올해(없으면 가장 최근 해). */
    @Nullable private String selectedPeriod;
    private List<String> periodKeys = new ArrayList<>();
    /** 월별 지출에 보여줄 개월 수(3, 6) 또는 CUSTOM_MONTHS(직접 고른 기간). */
    private int monthCount = 6;
    @Nullable private YearMonth customStart;
    @Nullable private YearMonth customEnd;
    private GarageSnapshot garage;
    private static final String ALL_PERIOD = "all";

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
        b.monthPeriod.setOnClickListener(v -> Ui.showMenu(v, MONTH_PERIODS, index -> {
            if (index == 2) {
                chooseCustomMonths();
            } else {
                monthCount = index == 0 ? 3 : 6;
                renderMonthChart();
            }
        }));
        b.summaryPeriod.setOnClickListener(v -> {
            String[] labels = new String[periodKeys.size()];
            for (int i = 0; i < labels.length; i++) labels[i] = periodLabel(periodKeys.get(i));
            Ui.showMenu(v, labels, index -> {
                selectedPeriod = periodKeys.get(index);
                renderSummary();
            });
        });
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        garage = g;
        format = Format.of(g);
        summary = VehicleStats.summarize(g.vehicle, g.entries); // 그래프·표는 전체 기간
        trend = VehicleStats.efficiencyTrend(g.entries);
        averageEfficiency = summary.averageEfficiency;

        renderMonthChart();
        renderEfficiencyChart();
        renderMaintenanceItems();
        renderPeriodOptions();
        renderSummary();
        renderMonthTable();
    }

    // ================================================================ 월별 지출

    private void renderMonthChart() {
        YearMonth thisMonth = thisMonth();
        if (monthCount == CUSTOM_MONTHS && customStart != null && customEnd != null) {
            shownMonths = VehicleStats.monthsBetween(customStart, customEnd);
            b.monthPeriod.setText(shortMonth(shownMonths.get(0)) + " ~ " + shortMonth(shownMonths.get(shownMonths.size() - 1)));
        } else {
            shownMonths = VehicleStats.lastMonths(thisMonth, monthCount);
            b.monthPeriod.setText(MONTH_PERIODS[monthCount == 3 ? 0 : 1]);
        }

        long shownTotal = 0;
        for (YearMonth month : shownMonths) shownTotal += costOf(month).total();
        boolean empty = shownTotal == 0;
        Ui.visible(b.monthChart, !empty);
        Ui.visible(b.monthLegend, !empty);
        Ui.visible(b.monthDetail, !empty);
        Ui.visible(b.monthEmpty, empty);
        b.monthEmpty.setText(summary.months.isEmpty() ? "기록이 쌓이면 월별 비용을 볼 수 있어요." : "이 기간에는 지출 기록이 없어요.");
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
        b.monthChart.setContentDescription("월별 지출 그래프, " + shownMonths.size() + "개월. 가장 많이 쓴 달은 "
                + monthName(biggestMonth) + " " + Format.money(biggest));
        showMonthDetail(shownMonths.get(selected));
    }

    /** "직접 선택": 시작 달과 끝 달을 고르는 창. 고를 수 있는 달은 첫 기록이 있는 달(최소 1년 전)부터 이번 달까지. */
    private void chooseCustomMonths() {
        YearMonth now = thisMonth();
        YearMonth earliest = now.minusMonths(11);
        if (!summary.months.isEmpty()) {
            YearMonth first = YearMonth.parse(summary.months.firstKey());
            if (first.isBefore(earliest)) earliest = first;
        }
        List<YearMonth> choices = VehicleStats.monthsBetween(earliest, now);
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = monthName(choices.get(i));

        DialogMonthRangeBinding form = DialogMonthRangeBinding.inflate(getLayoutInflater());
        Ui.setOptions(form.startMonth, labels, Math.max(0, choices.indexOf(shownMonths.get(0))));
        Ui.setOptions(form.endMonth, labels, Math.max(0, choices.indexOf(shownMonths.get(shownMonths.size() - 1))));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("기간 직접 선택")
                .setView(form.getRoot())
                .setNegativeButton("취소", null)
                .setPositiveButton("확인", (dialog, which) -> {
                    customStart = choices.get(form.startMonth.getSelectedItemPosition());
                    customEnd = choices.get(form.endMonth.getSelectedItemPosition());
                    monthCount = CUSTOM_MONTHS;
                    renderMonthChart();
                })
                .show();
    }

    private static YearMonth thisMonth() {
        return YearMonth.parse(Ids.today().substring(0, 7));
    }

    /** 예: 26.03 */
    private static String shortMonth(YearMonth month) {
        return String.format(java.util.Locale.KOREA, "%02d.%02d", month.getYear() % 100, month.getMonthValue());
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

        // 기록이 해를 넘기면 "25.11.16", 한 해 안이면 "11.16"
        boolean spansYears = !trend.get(0).date.substring(0, 4).equals(trend.get(trend.size() - 1).date.substring(0, 4));
        List<LineChartView.Point> points = new ArrayList<>();
        for (VehicleStats.EfficiencyPoint p : trend) {
            String label = (spansYears ? p.date.substring(2) : p.date.substring(5)).replace('-', '.');
            points.add(new LineChartView.Point(label, format.toDisplay(p.kmPerLiter)));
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

    // ================================================================ 지출 요약 (기간 선택)

    /** 기간 선택지: 기록이 있는 연도(최근 먼저) + "전체 기간". 바뀔 때만 다시 채웁니다. */
    private void renderPeriodOptions() {
        List<String> keys = new ArrayList<>(VehicleStats.yearsWithRecords(garage.entries));
        keys.add(ALL_PERIOD);
        if (selectedPeriod == null || !keys.contains(selectedPeriod)) {
            String thisYear = Ids.today().substring(0, 4);
            selectedPeriod = keys.contains(thisYear) ? thisYear : keys.get(0);
        }
        periodKeys = keys;
        Ui.visible(b.summaryCard, !garage.entries.isEmpty());
    }

    private void renderSummary() {
        if (garage == null || selectedPeriod == null) return;
        String year = ALL_PERIOD.equals(selectedPeriod) ? null : selectedPeriod;
        VehicleStats.Summary s = VehicleStats.summarize(garage.vehicle, garage.entries, year);
        b.summaryPeriod.setText(periodLabel(selectedPeriod));

        b.summaryTotal.setText(Format.money(s.totalCost()));
        setRatio(b.ratioFuel, s.fuelCost, R.color.chart_fuel);
        setRatio(b.ratioMaintenance, s.maintenanceCost, R.color.chart_maintenance);
        setRatio(b.ratioTuning, s.tuningCost, R.color.chart_tuning);
        Ui.visible(b.ratioBar, s.totalCost() > 0);

        b.summaryCosts.removeAllViews();
        addRow(b.summaryCosts, dotLabel("주유", R.color.chart_fuel), Format.money(s.fuelCost));
        addRow(b.summaryCosts, dotLabel("정비", R.color.chart_maintenance), Format.money(s.maintenanceCost));
        addRow(b.summaryCosts, dotLabel("튜닝", R.color.chart_tuning), Format.money(s.tuningCost));

        b.summaryFacts.removeAllViews();
        addRow(b.summaryFacts, "주유량", Format.number(s.liters) + " L");
        addRow(b.summaryFacts, "평균 연비", format.efficiency(s.averageEfficiency));
        Double perKm = s.upkeepCostPerKm();
        addRow(b.summaryFacts, "거리당 유지비 (주유+정비)", perKm == null ? "—" : format.costPerDistance(perKm));
    }

    /** 비율 막대 한 칸: 금액만큼 weight를 줘서 폭을 나눕니다. */
    private void setRatio(View segment, long value, int colorRes) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) segment.getLayoutParams();
        params.weight = value;
        segment.setLayoutParams(params);
        Ui.visible(segment, value > 0);
        segment.setBackgroundTintList(ColorStateList.valueOf(color(colorRes)));
    }

    private void addRow(LinearLayout parent, CharSequence label, String value) {
        ItemLabelValueBinding row = ItemLabelValueBinding.inflate(getLayoutInflater(), parent, true);
        row.label.setText(label);
        row.value.setText(value);
    }

    private CharSequence dotLabel(String name, int colorRes) {
        SpannableStringBuilder text = new SpannableStringBuilder("● ");
        text.setSpan(new ForegroundColorSpan(color(colorRes)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text.append(name);
    }

    private static String periodLabel(String key) {
        if (ALL_PERIOD.equals(key)) return "전체 기간";
        return key.equals(Ids.today().substring(0, 4)) ? "올해 (" + key + ")" : key + "년";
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
