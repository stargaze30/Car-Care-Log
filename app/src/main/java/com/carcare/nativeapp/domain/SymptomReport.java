package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Vehicle;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;

/**
 * 증상 리포트(차별점 A)에 들어갈 내용. 정비소에 보여주거나 보내는 용도입니다.
 * 여기서는 글만 정하고, PDF로 그리는 일은 ui/report/ReportPdf가 합니다(단위 테스트: SymptomReportTest).
 *
 * <pre>
 * 증상 리포트                              2026. 11. 29. 작성
 * 차량  샘플 아반떼 · 현대 아반떼 · 2022년식 · 현재 45,800 km
 * [증상] 발생일 · 분류 · 심각도 · 상태 · 당시 주행거리 · 내용
 * [사진] 2열 격자
 * [녹음] 녹음 1 · 0:12 … (파일은 공유할 때 함께 첨부)
 * [참고] 같은 분류의 지난 증상 3건, 최근 정비 5건
 * </pre>
 */
public final class SymptomReport {
    /** 같은 분류의 지난 증상은 최근 몇 건까지. */
    static final int PREVIOUS_SYMPTOMS = 3;
    /** 최근 정비는 몇 건까지. */
    static final int RECENT_MAINTENANCE = 5;

    public String title;
    /** 예: "2026. 11. 29. 작성" */
    public String createdLine;
    /** 예: "샘플 아반떼 · 현대 아반떼 · 2022년식" */
    public String vehicleLine;
    /** 예: "현재 45,800 km" */
    public String odometerLine;
    /** 증상 표: {이름, 값} */
    public final List<String[]> symptomRows = new ArrayList<>();
    /** 증상 내용 (사용자가 적은 글) */
    public String description;
    public final List<Attachment> photos = new ArrayList<>();
    public final List<Attachment> audios = new ArrayList<>();
    /** 같은 분류의 지난 증상 한 줄씩 */
    public final List<String> previousSymptoms = new ArrayList<>();
    /** 최근 정비 한 줄씩 */
    public final List<String> recentMaintenance = new ArrayList<>();
    /** 파일 이름에 쓸 짧은 이름. 예: "증상리포트_샘플아반떼_2026-11-22" */
    public String fileBaseName;

    /**
     * @param vehicleDescription 예: "현대 아반떼 · 2022년식" (화면 표시용 문구는 ui에서 만듦)
     * @param distance           km → 화면 단위 문구 (예: 45800 → "45,800 km")
     */
    public static SymptomReport build(Vehicle vehicle, String vehicleDescription, double currentOdometerKm,
                                      Entry symptom, List<Entry> entries, List<Attachment> attachments,
                                      LocalDate today, DoubleFunction<String> distance) {
        SymptomReport r = new SymptomReport();
        r.title = "증상 리포트 · " + symptom.category;
        r.createdLine = dotted(today) + " 작성";
        r.vehicleLine = vehicle.name + (vehicleDescription.isEmpty() ? "" : " · " + vehicleDescription);
        r.odometerLine = "현재 " + distance.apply(currentOdometerKm);

        r.symptomRows.add(new String[]{"발생일", dated(LocalDate.parse(symptom.date))});
        r.symptomRows.add(new String[]{"분류", symptom.category});
        r.symptomRows.add(new String[]{"심각도", Catalog.SEVERITIES.labelOf(symptom.severity)});
        r.symptomRows.add(new String[]{"상태", symptom.resolved ? "해결됨" : "미해결"});
        if (symptom.odometer > 0) r.symptomRows.add(new String[]{"당시 주행거리", distance.apply(symptom.odometer)});
        if (!symptom.place.isEmpty()) r.symptomRows.add(new String[]{"장소", symptom.place});
        r.description = symptom.text;

        for (Attachment a : attachments) {
            if (!a.entryId.equals(symptom.id)) continue;
            if (a.isPhoto()) r.photos.add(a);
            else if (a.isAudio()) r.audios.add(a);
        }

        // 참고 이력: 최신 기록부터 (entries는 최신순)
        for (Entry e : entries) {
            if (e.id.equals(symptom.id) || e.date.compareTo(symptom.date) > 0) continue;
            if (e.is(RecordType.SYMPTOM) && e.category.equals(symptom.category)
                    && r.previousSymptoms.size() < PREVIOUS_SYMPTOMS) {
                String text = e.text.isEmpty() ? "" : " · " + oneLine(e.text);
                r.previousSymptoms.add(dotted(LocalDate.parse(e.date)) + text + (e.resolved ? " (해결됨)" : " (미해결)"));
            } else if (e.is(RecordType.MAINTENANCE) && r.recentMaintenance.size() < RECENT_MAINTENANCE) {
                StringBuilder line = new StringBuilder(dotted(LocalDate.parse(e.date))).append(" · ").append(e.item);
                if (e.odometer > 0) line.append(" · ").append(distance.apply(e.odometer));
                if (e.cost > 0) line.append(" · ").append(NumberFormat.getIntegerInstance(Locale.KOREA).format(e.cost)).append("원");
                if (!e.place.isEmpty()) line.append(" · ").append(e.place);
                r.recentMaintenance.add(line.toString());
            }
        }
        r.fileBaseName = "증상리포트_" + vehicle.name.replaceAll("[^0-9A-Za-z가-힣]", "") + "_" + symptom.date;
        return r;
    }

    /** "2026. 11. 22." */
    static String dotted(LocalDate date) {
        return date.getYear() + ". " + date.getMonthValue() + ". " + date.getDayOfMonth() + ".";
    }

    /** "2026. 11. 22. (일)" */
    static String dated(LocalDate date) {
        return dotted(date) + " (" + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")";
    }

    private static String oneLine(String text) {
        String line = text.replace('\n', ' ').trim();
        return line.length() > 40 ? line.substring(0, 40) + "…" : line;
    }
}
