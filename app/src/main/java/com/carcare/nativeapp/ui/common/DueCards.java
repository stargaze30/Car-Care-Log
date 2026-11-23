package com.carcare.nativeapp.ui.common;

import android.view.LayoutInflater;
import android.widget.LinearLayout;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.ItemDueBinding;
import com.carcare.nativeapp.domain.DueCalculator;

/**
 * 소모품 교체 시기 카드(item_due.xml)를 목록에 추가합니다.
 * 주행거리 기준과 기간 기준을 한 줄씩 따로 보여주고, 둘 다 있으면 먼저 다가오는 쪽을 알려줍니다.
 */
public final class DueCards {
    private DueCards() {}

    public static void add(LinearLayout parent, DueCalculator.Due due, Format format, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        Rule rule = due.rule;
        b.item.setText(rule.item);
        b.status.setText(statusText(due));
        Ui.textOrHide(b.distanceLine, distanceText(due, format));
        Ui.textOrHide(b.timeLine, timeText(due));
        Ui.visible(b.progress, due.lastService != null);
        b.progress.setProgress((int) due.progress);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    /** "사용 안 함"으로 꺼둔 교체 주기. */
    public static void addDisabled(LinearLayout parent, Rule rule, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        b.item.setText(rule.item + " · 사용 안 함");
        Ui.visible(b.status, false);
        Ui.visible(b.distanceLine, false);
        Ui.visible(b.timeLine, false);
        Ui.visible(b.progress, false);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    /** 예: "교체 임박 · 주행거리 기준이 먼저" */
    private static String statusText(DueCalculator.Due due) {
        DueCalculator.Basis leading = due.leadingBasis();
        if (leading == null) return due.status.label;
        return due.status.label + " · " + (leading == DueCalculator.Basis.DISTANCE ? "주행거리" : "기간") + " 기준이 먼저";
    }

    /** 예: "주행거리  3,200 km 남음 · 8,000 km마다" / 기록이 없으면 "주행거리  8,000 km마다" */
    private static String distanceText(DueCalculator.Due due, Format format) {
        Double interval = due.rule.intervalKm;
        if (interval == null) return "";
        String every = format.distance(interval) + "마다";
        if (due.remainingKm == null) return "주행거리  " + every;
        double remaining = due.remainingKm;
        String state = remaining >= 0
                ? format.distance(remaining) + " 남음"
                : format.distance(-remaining) + " 초과";
        return "주행거리  " + state + " · " + every;
    }

    /** 예: "기간  2027-05-01까지 158일 남음 · 6개월마다" / 기록이 없으면 "기간  6개월마다" */
    private static String timeText(DueCalculator.Due due) {
        Integer months = due.rule.intervalMonths;
        if (months == null) return "";
        String every = months + "개월마다";
        if (due.dueDate == null) return "기간  " + every;
        long days = due.daysRemaining;
        String state = days >= 0 ? due.dueDate + "까지 " + days + "일 남음" : due.dueDate + " · " + (-days) + "일 지남";
        return "기간  " + state + " · " + every;
    }

    private static ItemDueBinding inflate(LinearLayout parent) {
        return ItemDueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
    }
}
