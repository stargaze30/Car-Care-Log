package com.carcare.nativeapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.SymptomReport;
import com.carcare.nativeapp.ui.report.ReportPdf;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 증상 사진·녹음 저장과 증상 리포트 PDF. 임시 폴더와 메모리 DB만 씁니다(기기의 실제 기록·파일은 그대로). */
@RunWith(AndroidJUnit4.class)
public class AttachmentTest {
    private CarDatabase db;
    private CarRepository repo;
    private AttachmentFiles files;
    private File dir;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        dir = new File(context.getCacheDir(), "attachment-test-" + Ids.newId());
        files = new AttachmentFiles(dir);
        db = CarDatabase.inMemory(context);
        repo = new CarRepository(db, files);
        repo.initialize();
        repo.saveVehicle(RepositoryTest.vehicle("아반떼", 30000), true);
    }

    @After
    public void tearDown() {
        db.close();
        delete(dir);
    }

    private Entry symptom() {
        Entry e = new Entry();
        e.id = Ids.newId();
        e.vehicleId = repo.snapshot().vehicle.id;
        e.type = RecordType.SYMPTOM.key;
        e.date = "2026-11-22";
        e.odometer = 31000;
        e.category = "소음";
        e.severity = "medium";
        e.text = "저속에서 브레이크 밟을 때 끼익 소리";
        return e;
    }

    /** pending/에 가짜 사진(단색 JPG)이나 녹음 파일을 만들고 첨부 한 개를 돌려줍니다. */
    private Attachment pending(String kind) throws Exception {
        Attachment a = new Attachment();
        a.id = Ids.newId();
        a.kind = kind;
        a.fileName = a.id + (Attachment.PHOTO.equals(kind) ? ".jpg" : ".m4a");
        File f = files.newPending(a.fileName);
        try (FileOutputStream out = new FileOutputStream(f)) {
            if (Attachment.PHOTO.equals(kind)) {
                Bitmap bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.rgb(200, 80, 40));
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out);
            } else {
                out.write(new byte[]{1, 2, 3});
                a.durationMs = 12_000;
            }
        }
        return a;
    }

    @Test
    public void savingMovesFilesOutOfPending_andRemovingDeletesThem() throws Exception {
        Entry e = symptom();
        Attachment photo = pending(Attachment.PHOTO);
        Attachment audio = pending(Attachment.AUDIO);
        repo.saveEntryWithAttachments(e, List.of(photo, audio), Collections.emptyList());

        GarageSnapshot g = repo.snapshot();
        assertEquals(2, g.attachmentsOf(e.id).size());
        assertTrue(files.file(photo.fileName).exists());
        assertFalse(files.pendingFile(photo.fileName).exists());

        // 입력창에서 사진을 빼고 저장 → 행과 파일 모두 삭제
        repo.saveEntryWithAttachments(e, Collections.emptyList(), List.of(photo.id));
        assertEquals(1, repo.snapshot().attachmentsOf(e.id).size());
        assertFalse(files.file(photo.fileName).exists());
        assertTrue(files.file(audio.fileName).exists());
    }

    @Test
    public void deletingRecord_deletesItsFiles_andStartupClearsLeftoverPending() throws Exception {
        Entry e = symptom();
        Attachment photo = pending(Attachment.PHOTO);
        repo.saveEntryWithAttachments(e, List.of(photo), Collections.emptyList());
        Attachment abandoned = pending(Attachment.PHOTO); // 저장하지 않고 닫은 입력창의 사진

        repo.deleteEntry(e);
        assertTrue(repo.snapshot().attachments.isEmpty()); // CASCADE
        assertFalse(files.file(photo.fileName).exists());
        assertTrue(files.pendingFile(abandoned.fileName).exists()); // 입력 중일 수 있어 평소엔 남겨 둠

        repo.cleanUpFiles(true); // 앱 시작 때
        assertFalse(files.pendingFile(abandoned.fileName).exists());
    }

    @Test
    public void symptomReportPdf_isWritten() throws Exception {
        Entry e = symptom();
        repo.saveEntryWithAttachments(e, List.of(pending(Attachment.PHOTO), pending(Attachment.PHOTO),
                pending(Attachment.PHOTO), pending(Attachment.AUDIO)), Collections.emptyList());
        GarageSnapshot g = repo.snapshot();
        SymptomReport report = SymptomReport.build(g.vehicle, "현대 아반떼", 31000, e, g.entries, g.attachments,
                LocalDate.parse("2026-11-29"), km -> Math.round(km) + " km");
        assertEquals(3, report.photos.size());
        assertEquals(1, report.audios.size());

        File pdf = new File(dir, "report.pdf");
        int pages = ReportPdf.write(report, a -> files.file(a.fileName), pdf);
        assertTrue(pages >= 1);
        byte[] head = new byte[4];
        try (FileInputStream in = new FileInputStream(pdf)) {
            assertEquals(4, in.read(head));
        }
        assertEquals("%PDF", new String(head));
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) delete(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
