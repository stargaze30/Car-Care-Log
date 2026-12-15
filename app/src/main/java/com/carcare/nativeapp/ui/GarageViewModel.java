package com.carcare.nativeapp.ui;

import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.backup.BackupCodec;
import com.carcare.nativeapp.data.backup.BackupFiles;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.dev.SampleData;
import com.carcare.nativeapp.domain.SymptomReport;
import com.carcare.nativeapp.domain.VehicleStats;
import com.carcare.nativeapp.notify.ReminderScheduler;
import com.carcare.nativeapp.ui.common.Event;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.report.ReportPdf;
import com.carcare.nativeapp.widget.CarWidget;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * 모든 화면(탭·입력창)이 함께 쓰는 상태와 작업 목록.
 *
 * <p>흐름: 화면 → 여기 메서드 호출 → 백그라운드에서 저장 → 새 스냅샷을 {@link #garage()}로 발행
 * → 화면들이 observe 해서 다시 그림. 새 기능의 저장 작업도 여기에 메서드로 추가하세요.
 */
public class GarageViewModel extends AndroidViewModel {
    public static final String ALL_TYPES = "all";

    private final CarRepository repo;
    private final Executor io;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<GarageSnapshot> garage = new MutableLiveData<>();
    private final MutableLiveData<Event<String>> errors = new MutableLiveData<>();
    private final MutableLiveData<Boolean> needsSetup = new MutableLiveData<>(false);

    /** 기록 탭의 필터·검색어. 탭을 옮겨도 유지됩니다. */
    public String historyFilter = ALL_TYPES;
    public String historySearch = "";

    /** 파일 저장 위치를 고르는 동안 보관하는 내보내기 내용. */
    @Nullable public String pendingExport;

    public GarageViewModel(@NonNull Application application) {
        super(application);
        CarCareApp app = (CarCareApp) application;
        repo = app.repository();
        io = app.io();
        run(() -> {
            repo.initialize();
            GarageSnapshot snapshot = repo.hasVehicle() ? repo.snapshot() : null;
            CarWidget.update(application, snapshot); // 날짜가 바뀌었을 수 있으니 앱을 열 때마다 위젯도 새로
            return snapshot;
        }, snapshot -> {
            if (snapshot == null) needsSetup.setValue(true);
            else publish(snapshot);
        }, null);
    }

    /** 현재 데이터. 저장이 끝날 때마다 새 값이 들어옵니다. */
    public LiveData<GarageSnapshot> garage() { return garage; }

    /** true면 등록된 차량이 없어 첫 실행 등록 화면을 보여줘야 합니다. */
    public LiveData<Boolean> needsSetup() { return needsSetup; }

    private void publish(GarageSnapshot snapshot) {
        needsSetup.setValue(false);
        garage.setValue(snapshot);
    }

    /** 아직 불러오는 중이면 null. */
    @Nullable public GarageSnapshot current() { return garage.getValue(); }

    /** 콜백을 따로 주지 않은 작업의 오류. MainActivity가 대화상자로 보여줍니다. */
    public LiveData<Event<String>> errors() { return errors; }

    // ================================================================ 기록

    public void saveEntry(Entry entry, Runnable onSaved, Consumer<String> onError) {
        change(() -> repo.saveEntry(entry), onSaved, onError);
    }

    /**
     * 기록 + 첨부(사진·녹음·영수증) + 다음 교체 알림을 한 번에 저장합니다.
     * @param ruleId 알림 설정을 바꿀 정비 항목. 바꾸지 않으면 null.
     */
    public void saveEntryAll(Entry entry, java.util.List<Attachment> added, java.util.List<String> removedIds,
                             @Nullable String ruleId, int remindDays, Runnable onSaved, Consumer<String> onError) {
        change(() -> repo.saveEntryAll(entry, added, removedIds, ruleId, remindDays), onSaved, onError);
    }

    /** 알림 시각을 저장하고 매일 예약도 그 시각으로 바꿉니다. */
    public void setReminderTime(String time) {
        change(() -> {
            repo.setReminderTime(time);
            ReminderScheduler.schedule(getApplication(), time);
        }, null, null);
    }

    public void setOdometerReminder(boolean enabled) {
        change(() -> repo.setOdometerReminder(enabled), null, null);
    }

    public void deleteEntry(Entry entry) {
        change(() -> repo.deleteEntry(entry), null, null);
    }

    // ================================================================ 차량

    public void saveVehicle(Vehicle vehicle, boolean isNew, Runnable onSaved, Consumer<String> onError) {
        change(() -> repo.saveVehicle(vehicle, isNew), onSaved, onError);
    }

    public void selectVehicle(String vehicleId) {
        change(() -> repo.selectVehicle(vehicleId), null, null);
    }

    public void removeVehicle(String vehicleId) {
        change(() -> repo.removeVehicle(vehicleId), null, null);
    }

    public void saveDisplaySettings(String vehicleId, String unit, String theme) {
        change(() -> repo.saveDisplaySettings(vehicleId, unit, theme), null, null);
    }

    // ================================================================ 교체 주기

    public void saveRule(Rule rule, Runnable onSaved, Consumer<String> onError) {
        change(() -> repo.saveRule(rule), onSaved, onError);
    }

    public void deleteRule(Rule rule) {
        change(() -> repo.deleteRule(rule), null, null);
    }

    // ================================================================ 내 차 정보

    public void saveSpecs(String vehicleId, java.util.List<com.carcare.nativeapp.data.entity.VehicleSpec> specs,
                          Runnable onSaved, Consumer<String> onError) {
        change(() -> repo.saveSpecs(vehicleId, specs), onSaved, onError);
    }

    // ================================================================ 증상 리포트

    /** 만든 증상 리포트 PDF와 함께 보낼 녹음 파일. */
    public static final class ReportFile {
        public final File pdf;
        public final java.util.List<File> audios;
        /** 저장할 때 기본 파일 이름. 예: 증상리포트_샘플아반떼_2026-11-22.pdf */
        public final String fileName;
        /** 공유 제목. 예: 샘플 아반떼 증상 리포트 · 소음 (2026-11-22) */
        public final String subject;
        public final int pages;

        ReportFile(File pdf, java.util.List<File> audios, String fileName, String subject, int pages) {
            this.pdf = pdf;
            this.audios = audios;
            this.fileName = fileName;
            this.subject = subject;
            this.pages = pages;
        }
    }

    /** 증상 기록 하나로 PDF를 만듭니다 (cache/reports/, 이전 리포트는 지움). */
    public void buildSymptomReport(String entryId, Consumer<ReportFile> onReady, Consumer<String> onError) {
        run(() -> {
            GarageSnapshot g = repo.snapshot();
            Entry e = g.findEntry(entryId);
            AttachmentFiles files = repo.files();
            if (e == null || files == null) throw new IllegalArgumentException("기록을 찾을 수 없습니다.");
            Format f = Format.of(g);
            SymptomReport report = SymptomReport.build(g.vehicle, Format.vehicleDescription(g.vehicle),
                    VehicleStats.currentOdometer(g.vehicle, g.entries), e, g.entries, g.attachments,
                    java.time.LocalDate.now(), f::distance);
            File dir = new File(getApplication().getCacheDir(), "reports");
            File[] old = dir.listFiles();
            if (old != null) for (File file : old) //noinspection ResultOfMethodCallIgnored
                file.delete();
            File pdf = new File(dir, report.fileBaseName + ".pdf");
            int pages = ReportPdf.write(report, a -> files.file(a.fileName), pdf);
            java.util.List<File> audios = new java.util.ArrayList<>();
            for (Attachment a : report.audios) audios.add(files.file(a.fileName));
            String subject = g.vehicle.name + " 증상 리포트 · " + e.category + " (" + e.date + ")";
            return new ReportFile(pdf, audios, pdf.getName(), subject, pages);
        }, onReady, onError);
    }

    /** 파일을 사용자가 고른 곳(uri)에 복사 (PDF 파일로 저장). */
    public void copyFile(File source, Uri target, Runnable onDone) {
        run(() -> {
            try (java.io.InputStream in = new java.io.FileInputStream(source);
                 java.io.OutputStream out = getApplication().getContentResolver().openOutputStream(target)) {
                if (out == null) throw new java.io.IOException("파일을 저장하지 못했습니다.");
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            return true;
        }, ok -> onDone.run(), null);
    }

    // ================================================================ 백업

    public void buildJsonExport(Consumer<String> onReady) {
        run(() -> BackupCodec.exportJson(repo), onReady, null);
    }

    public void buildCsvExport(String vehicleId, Consumer<String> onReady) {
        run(() -> BackupCodec.csv(repo.entries(vehicleId)), onReady, null);
    }

    public void writeFile(Uri uri, String text, Runnable onWritten) {
        run(() -> {
            BackupFiles.writeText(getApplication().getContentResolver(), uri, text);
            return true;
        }, ok -> onWritten.run(), null);
    }

    /** 파일을 읽고 검사만 합니다. 실제 반영은 사용자가 확인한 뒤 {@link #importBackup}. */
    public void readBackup(Uri uri, Consumer<BackupCodec.ImportPlan> onParsed) {
        run(() -> BackupCodec.parse(BackupFiles.readText(getApplication().getContentResolver(), uri)), onParsed, null);
    }

    public void importBackup(BackupCodec.ImportPlan plan) {
        change(() -> {
            BackupCodec.apply(repo, plan);
            repo.cleanUpFiles(false); // 바뀐 차량·기록의 사진·녹음 파일 정리 (백업에는 첨부 파일이 없음)
        }, null, null);
    }

    // ================================================================ 개발용 (제출 전 삭제)

    /** ⚠️ 개발용: 샘플 차량과 1년치 기록을 만듭니다(dev/SampleData). */
    public void fillSampleData() {
        change(() -> SampleData.replace(repo), null, null);
    }

    public void removeSampleData() {
        change(() -> repo.removeVehicle(SampleData.VEHICLE_ID), null, null);
    }

    // ================================================================ 실행 도우미

    /** 저장 같은 변경 작업. 성공하면 스냅샷을 새로 읽어 모든 화면을 갱신합니다. */
    private void change(ThrowingRunnable work, @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        run(() -> {
            work.run();
            GarageSnapshot snapshot = repo.snapshot();
            CarWidget.update(getApplication(), snapshot); // 홈 화면 위젯도 같은 데이터로
            return snapshot;
        }, snapshot -> {
            publish(snapshot);
            if (onSuccess != null) onSuccess.run();
        }, onError);
    }

    /**
     * work를 백그라운드에서 실행하고 결과를 메인 스레드로 돌려줍니다.
     * onError가 null이면 오류를 {@link #errors()}로 보냅니다.
     */
    private <T> void run(Callable<T> work, Consumer<T> onSuccess, @Nullable Consumer<String> onError) {
        io.execute(() -> {
            try {
                T result = work.call();
                main.post(() -> onSuccess.accept(result));
            } catch (Throwable e) {
                String message = messageOf(e);
                main.post(() -> {
                    if (onError != null) onError.accept(message);
                    else errors.setValue(new Event<>(message));
                });
            }
        });
    }

    private static String messageOf(Throwable e) {
        return e.getMessage() == null ? "작업을 완료하지 못했습니다." : e.getMessage();
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
