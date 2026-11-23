package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.ItemRecordBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.RecordType;

/**
 * 기록 카드(item_record.xml)를 목록에 추가합니다. 가계부처럼 제목은 왼쪽, 금액은 오른쪽.
 * 카드 전체를 누르면 onEdit(수정·삭제 창)이 실행됩니다.
 */
public final class RecordCards {
    private RecordCards() {}

    public static void add(LinearLayout parent, Entry e, Format format, Runnable onEdit) {
        ItemRecordBinding b = ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        Context context = parent.getContext();
        RecordType type = e.recordType();
        b.getRoot().setTag("entry-" + e.id);
        b.getRoot().setContentDescription(type.label + " " + heading(e) + ", 눌러서 수정");
        b.getRoot().setOnClickListener(v -> onEdit.run());

        b.type.setText(type.label);
        tint(b.type, typeColor(context, type));
        b.title.setText(heading(e));
        Ui.textOrHide(b.amount, amount(e, format));

        String meta = Format.recordDate(e.date);
        if (type.tracksOdometer() && type != RecordType.ODOMETER) meta += " · " + format.distance(e.odometer);
        b.meta.setText(meta);

        bindChips(b, e, context);
        Ui.textOrHide(b.place, e.place.equals(heading(e)) ? "" : e.place); // 메모는 장소가 곧 제목
        Ui.textOrHide(b.address, e.address);
        Ui.textOrHide(b.memo, e.text);
    }

    /** 오른쪽 큰 숫자: 비용이 있는 기록은 금액, 주행거리 기록은 거리. */
    private static String amount(Entry e, Format format) {
        RecordType type = e.recordType();
        if (type.hasCost()) return Format.money(e.cost);
        if (type == RecordType.ODOMETER) return format.distance(e.odometer);
        return "";
    }

    private static void bindChips(ItemRecordBinding b, Entry e, Context context) {
        String first = "";
        String second = "";
        int firstColor = ContextCompat.getColor(context, R.color.chip_neutral);
        if (e.is(RecordType.FUEL)) {
            first = Format.number(e.liters) + " L";
            if (e.liters > 0) second = "리터당 " + Format.money(Math.round(e.cost / e.liters));
        } else if (e.is(RecordType.SYMPTOM)) {
            first = "심각도 " + Catalog.SEVERITIES.labelOf(e.severity);
            firstColor = severityColor(context, e.severity);
            second = e.resolved ? "해결됨" : "미해결";
        }
        Ui.textOrHide(b.chip1, first);
        Ui.textOrHide(b.chip2, second);
        tint(b.chip1, firstColor);
        Ui.visible(b.chips, !first.isEmpty() || !second.isEmpty());
    }

    /** 카드 제목. 항목명이 있으면 항목명, 없으면 종류별 기본 제목. 검색에도 쓰입니다. */
    public static String heading(Entry e) {
        if (!e.item.isEmpty()) return e.item;
        switch (e.recordType()) {
            case FUEL:
                return Catalog.FUEL_TYPES.labelOf(e.fuelType);
            case SYMPTOM:
                return e.category;
            case DRIVE_MEMO:
                return e.place.isEmpty() ? "드라이브 메모" : e.place;
            default:
                return "주행거리 기록";
        }
    }

    /** 종류 칩 색: 통계 그래프와 같은 색(주유 파랑, 정비 주황, 튜닝 초록)을 옅게. 나머지는 회색. */
    private static int typeColor(Context context, RecordType type) {
        int color;
        switch (type) {
            case FUEL:
                color = R.color.chart_fuel;
                break;
            case MAINTENANCE:
                color = R.color.chart_maintenance;
                break;
            case TUNING:
                color = R.color.chart_tuning;
                break;
            default:
                return ContextCompat.getColor(context, R.color.chip_neutral);
        }
        return ColorUtils.setAlphaComponent(ContextCompat.getColor(context, color), 48);
    }

    private static int severityColor(Context context, String severity) {
        int color = "high".equals(severity) ? R.color.status_overdue_bg
                : "medium".equals(severity) ? R.color.status_soon_bg
                : R.color.chip_neutral;
        return ContextCompat.getColor(context, color);
    }

    private static void tint(TextView chip, int color) {
        chip.setBackgroundTintList(ColorStateList.valueOf(color));
    }
}
