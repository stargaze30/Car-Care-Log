package com.carcare.nativeapp.ui.common;

import android.view.LayoutInflater;
import android.widget.LinearLayout;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.ItemRecordBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.RecordType;

/** 기록 카드(item_record.xml)를 목록에 추가합니다. */
public final class RecordCards {
    private RecordCards() {}

    public static void add(LinearLayout parent, Entry e, Format format, Runnable onEdit) {
        ItemRecordBinding b = ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        RecordType type = e.recordType();
        b.getRoot().setTag("entry-" + e.id);
        b.title.setText(type.label + " · " + heading(e));

        String subtitle = e.date;
        if (type.tracksOdometer()) subtitle += " · " + format.distance(e.odometer);
        if (type.hasCost()) subtitle += " · " + Format.money(e.cost);
        b.subtitle.setText(subtitle);

        String fuelDetail = "";
        if (type == RecordType.FUEL) {
            long perLiter = e.liters > 0 ? Math.round(e.cost / e.liters) : 0;
            fuelDetail = Format.number(e.liters) + " L · 리터당 " + Format.money(perLiter);
        }
        Ui.textOrHide(b.fuelDetail, fuelDetail);
        Ui.textOrHide(b.place, e.place);
        Ui.textOrHide(b.address, e.address);
        Ui.textOrHide(b.memo, e.text);
        Ui.textOrHide(b.severity, type == RecordType.SYMPTOM
                ? "심각도: " + Catalog.SEVERITIES.labelOf(e.severity) : "");
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    /** 카드 제목. 항목명이 있으면 항목명, 없으면 종류별 기본 제목. 검색에도 쓰입니다. */
    public static String heading(Entry e) {
        if (!e.item.isEmpty()) return e.item;
        switch (e.recordType()) {
            case FUEL:
                return Catalog.FUEL_TYPES.labelOf(e.fuelType);
            case SYMPTOM:
                return e.category + (e.resolved ? " · 해결됨" : " · 미해결");
            case DRIVE_MEMO:
                return e.place.isEmpty() ? "드라이브 메모" : e.place;
            default:
                return "주행거리 기록";
        }
    }
}
