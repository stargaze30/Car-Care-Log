package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.ui.attach.AttachmentEditor;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SymptomReportTest {

    private static Entry symptom(String date, String category, String text, boolean resolved) {
        Entry e = TestData.entry(RecordType.SYMPTOM, date, 30000);
        e.category = category;
        e.severity = "medium";
        e.text = text;
        e.resolved = resolved;
        return e;
    }

    private static Attachment attachment(String entryId, String kind) {
        Attachment a = new Attachment();
        a.id = entryId + kind + Math.random();
        a.entryId = entryId;
        a.kind = kind;
        return a;
    }

    @Test
    public void buildsRowsAttachmentsAndRelatedHistory() {
        Entry now = symptom("2026-11-22", "소음", "끼익 소리", false);
        Entry earlierNoise = symptom("2026-08-01", "소음", "덜컹 소리", true);
        Entry otherCategory = symptom("2026-09-01", "진동", "핸들 떨림", true);
        Entry future = symptom("2026-12-01", "소음", "아직 안 생긴 일", false); // 리포트 날짜 뒤 → 제외
        List<Entry> entries = new ArrayList<>(Arrays.asList(future, now, otherCategory, earlierNoise));
        for (int i = 0; i < 7; i++) {
            entries.add(TestData.maintenance("2026-0" + (i + 1) + "-10", 20000 + i * 1000, "와이퍼", 30000));
        }
        entries.sort((a, b) -> b.date.compareTo(a.date)); // 앱처럼 최신순

        List<Attachment> attachments = Arrays.asList(attachment(now.id, Attachment.PHOTO),
                attachment(now.id, Attachment.AUDIO), attachment(earlierNoise.id, Attachment.PHOTO));
        SymptomReport r = SymptomReport.build(TestData.vehicle(31000), "현대 아반떼 · 2022년식", 31000, now, entries,
                attachments, LocalDate.parse("2026-11-29"), km -> Math.round(km) + " km");

        assertEquals("증상 리포트 · 소음", r.title);
        assertEquals("2026. 11. 29. 작성", r.createdLine);
        assertEquals("테스트 차량 · 현대 아반떼 · 2022년식", r.vehicleLine);
        assertEquals("2026. 11. 22. (일)", r.symptomRows.get(0)[1]);
        assertEquals("미해결", r.symptomRows.get(3)[1]);
        assertEquals(1, r.photos.size()); // 다른 기록의 사진은 빼고
        assertEquals(1, r.audios.size());
        assertEquals(1, r.previousSymptoms.size()); // 같은 분류만, 이후 날짜는 제외
        assertEquals("2026. 8. 1. · 덜컹 소리 (해결됨)", r.previousSymptoms.get(0));
        assertEquals(SymptomReport.RECENT_MAINTENANCE, r.recentMaintenance.size());
        assertTrue(r.recentMaintenance.get(0).startsWith("2026. 7. 10. · 와이퍼 · 26000 km · 30,000원"));
        assertEquals("증상리포트_테스트차량_2026-11-22", r.fileBaseName);
    }

    @Test
    public void recordingDuration_label() {
        assertEquals("0:07", AttachmentEditor.duration(7_200));
        assertEquals("1:00", AttachmentEditor.duration(60_000));
    }
}
