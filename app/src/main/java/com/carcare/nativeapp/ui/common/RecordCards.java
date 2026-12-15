package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.ItemRecordBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.CostComparison;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.Places;
import com.carcare.nativeapp.domain.RecordType;
import java.util.List;

/**
 * 기록 카드(item_record.xml)에 기록 하나를 채웁니다. 가계부처럼 제목은 왼쪽, 금액은 오른쪽.
 * 카드 전체를 누르면 onEdit(수정·삭제 창)이 실행됩니다.
 * 기록 탭은 RecyclerView(ui/history/RecordAdapter)가 {@link #bind}를, 홈의 최근 기록 3개는 {@link #add}를 씁니다.
 */
public final class RecordCards {
    private RecordCards() {}

    /**
     * @param allEntries 같은 차량의 전체 기록 (정비 비용을 지난번과 비교할 때 씀)
     */
    public static void add(LinearLayout parent, Entry e, List<Entry> allEntries, List<Attachment> attachments,
                           Format format, Runnable onEdit) {
        ItemRecordBinding b = ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        bind(b, e, allEntries, attachments, format, onEdit);
    }

    /**
     * 이미 만들어진 카드에 기록 내용을 채웁니다. RecyclerView가 카드를 재사용하므로,
     * 이전 기록의 내용이 남지 않게 모든 칸을 매번 다시 설정합니다(숨김 포함).
     */
    /** @param attachments 이 차량 기록들의 사진·녹음 (증상 카드에 "사진 2", "녹음 1" 칩) */
    public static void bind(ItemRecordBinding b, Entry e, List<Entry> allEntries, List<Attachment> attachments,
                            Format format, Runnable onEdit) {
        Context context = b.getRoot().getContext();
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

        if (e.is(RecordType.MAINTENANCE) && !e.partInfo.isEmpty()) {
            boolean oil = MaintenanceItems.ENGINE_OIL.equals(MaintenanceItems.normalize(e.item));
            b.part.setText((oil ? "오일 · " : "부품 · ") + e.partInfo);
            Ui.visible(b.part, true);
        } else {
            Ui.visible(b.part, false);
        }
        bindChips(b, e, allEntries, attachments, context);
        Ui.textOrHide(b.place, e.place.equals(heading(e)) ? "" : e.place); // 메모는 장소가 곧 제목
        Ui.textOrHide(b.address, e.address);
        // 지도: 주소나 위치가 있거나, 주유·정비·튜닝의 장소명(가게 이름)이 있을 때
        boolean placeIsShop = type.hasCost() && !e.place.isEmpty();
        String mapUri = type.hasLocation()
                && (!e.address.isEmpty() || Places.coordinates(e.extraJson) != null || placeIsShop)
                ? Places.mapUri(e) : "";
        Ui.visible(b.openMap, !mapUri.isEmpty());
        b.openMap.setOnClickListener(v -> MapLink.open(context, mapUri));
        Ui.textOrHide(b.memo, e.text);
    }

    /** 오른쪽 큰 숫자: 비용이 있는 기록은 금액, 주행거리 기록은 거리. */
    private static String amount(Entry e, Format format) {
        RecordType type = e.recordType();
        if (type.hasCost()) return Format.money(e.cost);
        if (type == RecordType.ODOMETER) return format.distance(e.odometer);
        return "";
    }

    private static void bindChips(ItemRecordBinding b, Entry e, List<Entry> allEntries, List<Attachment> attachments,
                                  Context context) {
        b.chips.removeAllViews();
        int neutral = ContextCompat.getColor(context, R.color.chip_neutral);
        if (e.is(RecordType.FUEL)) {
            addChip(b, Format.number(e.liters) + " L", neutral);
            if (e.liters > 0) addChip(b, "리터당 " + Format.money(Math.round(e.cost / e.liters)), neutral);
        } else if (e.is(RecordType.MAINTENANCE)) {
            // 같은 항목의 지난번 정비와 비용 비교 (차별점 E)
            CostComparison.Result compare = CostComparison.forEntry(allEntries, e);
            if (compare != null) {
                int p = compare.percent;
                String text = p == 0 ? "지난번과 같음" : "지난번보다 " + Math.abs(p) + "% " + (p > 0 ? "↑" : "↓");
                int color = p > 0 ? R.color.status_overdue_bg : p < 0 ? R.color.status_ok_bg : R.color.chip_neutral;
                addChip(b, text, ContextCompat.getColor(context, color));
            }
            for (Attachment a : attachments) {
                if (a.entryId.equals(e.id) && a.isReceipt()) {
                    addChip(b, "영수증", neutral);
                    break;
                }
            }
            if (!e.oilViscosity.isEmpty()) addChip(b, e.oilViscosity, neutral);
            if (!e.oilSpec.isEmpty()) addChip(b, e.oilSpec, neutral);
            if (e.oilLiters > 0) addChip(b, Format.number(e.oilLiters) + " L", neutral);
        } else if (e.is(RecordType.SYMPTOM)) {
            addChip(b, "심각도 " + Catalog.SEVERITIES.labelOf(e.severity), severityColor(context, e.severity));
            addChip(b, e.resolved ? "해결됨" : "미해결", neutral);
            int photos = 0;
            int audios = 0;
            for (Attachment a : attachments) {
                if (!a.entryId.equals(e.id)) continue;
                if (a.isPhoto()) photos++;
                else if (a.isAudio()) audios++;
            }
            if (photos > 0) addChip(b, "사진 " + photos, neutral);
            if (audios > 0) addChip(b, "녹음 " + audios, neutral);
        }
        Ui.visible(b.chips, b.chips.getChildCount() > 0);
    }

    private static void addChip(ItemRecordBinding b, String text, int color) {
        TextView chip = (TextView) LayoutInflater.from(b.chips.getContext()).inflate(R.layout.item_chip, b.chips, false);
        chip.setText(text);
        tint(chip, color);
        b.chips.addView(chip);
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
