package com.carcare.nativeapp.ui.common;

import android.view.LayoutInflater;
import android.widget.LinearLayout;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.ItemDueBinding;
import com.carcare.nativeapp.domain.DueCalculator;

/** 소모품 교체 시기 카드(item_due.xml)를 목록에 추가합니다. */
public final class DueCards {
    private DueCards() {}

    public static void add(LinearLayout parent, DueCalculator.Due due, Format format, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        b.item.setText(due.rule.item);
        b.status.setText(due.status.label);
        Ui.textOrHide(b.remaining, due.remainingKm == null ? "" : "남은 거리 " + format.distance(due.remainingKm));
        Ui.textOrHide(b.dueDate, due.dueDate == null ? "" : "예정일 " + due.dueDate);
        b.progress.setProgress((int) due.progress);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    /** "사용 안 함"으로 꺼둔 교체 주기. */
    public static void addDisabled(LinearLayout parent, Rule rule, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        b.item.setText(rule.item + " · 사용 안 함");
        Ui.visible(b.status, false);
        Ui.visible(b.remaining, false);
        Ui.visible(b.dueDate, false);
        Ui.visible(b.progress, false);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    private static ItemDueBinding inflate(LinearLayout parent) {
        return ItemDueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
    }
}
