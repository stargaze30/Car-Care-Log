package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.databinding.ItemDueBasisBinding;
import com.carcare.nativeapp.databinding.ItemDueBinding;
import com.carcare.nativeapp.domain.DueCalculator;
import java.time.LocalDate;

/**
 * 소모품 교체 시기 카드(item_due.xml)를 목록에 추가합니다.
 *
 * <pre>
 * 엔진오일 및 오일필터                [수정]
 * [관리 중]
 * 주행거리 [우선]            7,300 km 남음
 * ███░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░
 *          8,000 km마다 · 3월 2일쯤 도달 예상
 * 기간                         181일 남음
 * █░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░
 *                    2027-05-23까지 · 6개월마다
 * </pre>
 * 막대 색: 진행률 90% 미만 검정(accent), 90% 이상(임박·지남) 빨강. 상태는 항상 글자 칩으로도 표시합니다.
 */
public final class DueCards {
    private DueCards() {}

    public static void add(LinearLayout parent, DueCalculator.Due due, Format format, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        Context context = parent.getContext();
        b.item.setText(due.rule.item);
        if (due.rule.intervalKm == null && due.rule.intervalMonths == null) {
            b.status.setText("주기 없음"); // 이름만 추가한 정비 항목
        } else {
            showStatus(b.status, due.status);
        }

        DueCalculator.Basis leading = due.leadingBasis();
        bindDistance(b.distance, due, format, leading == DueCalculator.Basis.DISTANCE, context);
        bindTime(b.time, due, leading == DueCalculator.Basis.TIME, context);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    /** "사용 안 함"으로 꺼둔 교체 주기. */
    public static void addDisabled(LinearLayout parent, Rule rule, Runnable onEdit) {
        ItemDueBinding b = inflate(parent);
        b.item.setText(rule.item);
        b.status.setText("사용 안 함");
        Ui.visible(b.distance.getRoot(), false);
        Ui.visible(b.time.getRoot(), false);
        b.edit.setOnClickListener(v -> onEdit.run());
    }

    private static void bindDistance(ItemDueBasisBinding row, DueCalculator.Due due, Format format,
                                     boolean isFirst, Context context) {
        Double interval = due.rule.intervalKm;
        Ui.visible(row.getRoot(), interval != null);
        if (interval == null) return;
        row.label.setText("주행거리");
        Ui.visible(row.first, isFirst);
        String every = format.distance(interval) + "마다";
        if (due.remainingKm == null) { // 정비 기록 없음: 주기만
            row.value.setText(every);
            Ui.visible(row.bar, false);
            Ui.visible(row.note, false);
            return;
        }
        double remaining = due.remainingKm;
        row.value.setText(remaining >= 0 ? format.distance(remaining) + " 남음" : format.distance(-remaining) + " 초과");
        row.note.setText(every + predictionNote(due));
        showProgress(row, due.distancePercent, context);
    }

    /** 주행 패턴 예측(DrivingPace)으로 구한 거리 기준 도달 예상일. 예측할 수 없으면 빈 문자열. */
    private static String predictionNote(DueCalculator.Due due) {
        if (due.predictedDate == null) return "";
        if (!due.predictedDate.isAfter(LocalDate.now())) return " · 지금쯤 도달했을 수 있어요";
        return " · " + Format.monthDay(due.predictedDate) + "쯤 도달 예상";
    }

    private static void bindTime(ItemDueBasisBinding row, DueCalculator.Due due, boolean isFirst, Context context) {
        Integer months = due.rule.intervalMonths;
        Ui.visible(row.getRoot(), months != null);
        if (months == null) return;
        row.label.setText("기간");
        Ui.visible(row.first, isFirst);
        String every = months + "개월마다";
        if (due.dueDate == null) {
            row.value.setText(every);
            Ui.visible(row.bar, false);
            Ui.visible(row.note, false);
            return;
        }
        long days = due.daysRemaining;
        row.value.setText(days >= 0 ? days + "일 남음" : (-days) + "일 지남");
        row.note.setText(due.dueDate + (days >= 0 ? "까지 · " : " · ") + every);
        showProgress(row, due.timePercent, context);
    }

    private static void showProgress(ItemDueBasisBinding row, double percent, Context context) {
        int color = percent >= DueCalculator.SOON_THRESHOLD_PERCENT ? R.color.status_overdue_bar : R.color.accent;
        row.bar.setIndicatorColor(ContextCompat.getColor(context, color));
        row.bar.setProgress((int) Math.max(0, Math.min(100, percent)));
    }

    private static void showStatus(TextView chip, DueCalculator.Status status) {
        int text;
        int background;
        switch (status) {
            case OVERDUE:
            case SOON: // 90%부터는 지남과 같은 빨강
                text = R.color.status_overdue;
                background = R.color.status_overdue_bg;
                break;
            case OK:
                text = R.color.status_ok;
                background = R.color.status_ok_bg;
                break;
            default:
                text = R.color.muted;
                background = R.color.chip_neutral;
        }
        Context context = chip.getContext();
        chip.setText(status.label);
        chip.setTextColor(ContextCompat.getColor(context, text));
        chip.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, background)));
    }

    private static ItemDueBinding inflate(LinearLayout parent) {
        return ItemDueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
    }
}
