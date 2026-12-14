package com.carcare.nativeapp.data;

import androidx.annotation.Nullable;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.domain.Validation;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * 데이터 저장·조회 창구. 검증과 트랜잭션을 여기서 처리합니다.
 * DB 작업이라 반드시 백그라운드 스레드에서 호출해야 합니다(GarageViewModel이 처리).
 */
public class CarRepository {
    private final CarDatabase db;
    private final CarDao dao;
    /** 사진·녹음 파일 저장소. 파일이 필요 없는 테스트에서는 null. */
    @Nullable private final AttachmentFiles files;

    public CarRepository(CarDatabase db) {
        this(db, null);
    }

    public CarRepository(CarDatabase db, @Nullable AttachmentFiles files) {
        this.db = db;
        this.dao = db.carDao();
        this.files = files;
    }

    @Nullable
    public AttachmentFiles files() { return files; }

    public CarDao dao() { return dao; }

    public void runInTransaction(Runnable work) { db.runInTransaction(work); }

    public <T> T runInTransaction(Callable<T> work) { return db.runInTransaction(work); }

    /**
     * 처음 실행이면 설정 행만 만듭니다. 차량은 첫 실행 등록 화면(OnboardingFragment)에서
     * 사용자가 직접 등록합니다.
     */
    public void initialize() {
        db.runInTransaction(() -> {
            if (dao.preferences() == null) dao.savePreferences(new Preferences());
        });
    }

    /** 등록된 차량이 한 대라도 있는지. 없으면 첫 실행 등록 화면을 보여줍니다. */
    public boolean hasVehicle() {
        return !dao.vehicles().isEmpty();
    }

    /** 현재 선택된 차량 기준으로 화면용 데이터를 읽습니다. 차량이 없으면 IllegalStateException. */
    public GarageSnapshot snapshot() {
        return db.runInTransaction(() -> {
            GarageSnapshot s = new GarageSnapshot();
            s.prefs = dao.preferences();
            s.vehicles = dao.vehicles();
            s.vehicle = s.findVehicle(s.prefs.currentVehicleId);
            if (s.vehicle == null) throw new IllegalStateException("선택한 차량이 없습니다.");
            s.entries = dao.entries(s.vehicle.id);
            s.rules = dao.rules(s.vehicle.id);
            s.specs = dao.specs(s.vehicle.id);
            s.attachments = dao.attachments(s.vehicle.id);
            return s;
        });
    }

    // ---------------------------------------------------------------- 기록

    public void saveEntry(Entry entry) {
        Validation.entry(entry);
        db.runInTransaction(() -> {
            Vehicle vehicle = dao.vehicle(entry.vehicleId);
            if (vehicle == null) throw new IllegalArgumentException("차량이 없습니다.");
            if (!entry.maintenanceId.isEmpty() && !isMaintenance(entry.vehicleId, entry.maintenanceId)) {
                throw new IllegalArgumentException("연결된 정비 기록이 없습니다.");
            }
            dao.saveEntry(entry);
            // 기록의 주행거리가 더 크면 차량의 현재 주행거리도 올립니다.
            if (entry.recordType().tracksOdometer() && entry.odometer > vehicle.odometer) {
                vehicle.odometer = entry.odometer;
                dao.saveVehicle(vehicle);
            }
        });
    }

    /**
     * 기록과 사진·녹음을 함께 저장합니다.
     * added: 입력창에서 새로 붙인 첨부(파일은 아직 pending/에 있음), removedIds: 입력창에서 뺀 첨부.
     */
    public void saveEntryWithAttachments(Entry entry, List<Attachment> added, List<String> removedIds) {
        saveEntryAll(entry, added, removedIds, null, Reminders.OFF);
    }

    /**
     * 기록 + 첨부 + (정비라면) 다음 교체 알림 설정을 한 트랜잭션으로 저장합니다.
     * @param ruleId 알림 설정을 바꿀 정비 항목. 바꾸지 않으면 null.
     */
    public void saveEntryAll(Entry entry, List<Attachment> added, List<String> removedIds,
                             @Nullable String ruleId, int remindDays) {
        db.runInTransaction(() -> {
            saveEntry(entry);
            if (ruleId != null) setReminder(entry.vehicleId, ruleId, remindDays);
            for (String id : removedIds) dao.deleteAttachment(entry.vehicleId, id);
            for (Attachment a : added) {
                a.vehicleId = entry.vehicleId;
                a.entryId = entry.id;
                dao.saveAttachment(a);
            }
            // DB에 다 넣은 뒤 파일을 옮깁니다. 옮기다 실패하면 예외 → DB 변경도 취소됩니다.
            for (Attachment a : added) commitFile(a.fileName);
        });
        cleanUpFiles(false); // 뺀 첨부의 파일 지우기
    }

    private void commitFile(String fileName) {
        if (files == null) return;
        try {
            files.commit(fileName);
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    /** DB에 없는 첨부 파일을 지웁니다. includingPending이면 입력 중이던 임시 파일까지 (앱 시작 때). */
    public void cleanUpFiles(boolean includingPending) {
        if (files == null) return;
        files.cleanUp(new HashSet<>(dao.allAttachmentFileNames()), includingPending);
    }

    public void deleteEntry(Entry entry) {
        db.runInTransaction(() -> {
            dao.detachMaintenance(entry.vehicleId, entry.id);
            dao.deleteEntry(entry.vehicleId, entry.id); // 첨부 행은 CASCADE로 함께 삭제
        });
        cleanUpFiles(false);
    }

    private boolean isMaintenance(String vehicleId, String entryId) {
        for (Entry e : dao.entries(vehicleId)) {
            if (e.id.equals(entryId) && e.is(RecordType.MAINTENANCE)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- 차량

    /** isNew가 true면 기본 교체 주기를 넣고 그 차량을 선택합니다. */
    public void saveVehicle(Vehicle vehicle, boolean isNew) {
        Validation.vehicle(vehicle);
        db.runInTransaction(() -> {
            dao.saveVehicle(vehicle);
            if (!isNew) return;
            for (Rule rule : MaintenanceItems.defaultRules(vehicle.id)) dao.saveRule(rule);
            selectVehicle(vehicle.id);
        });
    }

    /** 선택 차량을 바꾸고, 그 차량의 단위·테마 설정을 적용합니다. */
    public void selectVehicle(String id) {
        Vehicle found = dao.vehicle(id);
        if (found == null) throw new IllegalArgumentException("차량이 없습니다.");
        Preferences prefs = dao.preferences();
        prefs.currentVehicleId = id;
        prefs.unit = found.unit;
        prefs.theme = found.theme;
        dao.savePreferences(prefs);
    }

    public void removeVehicle(String id) {
        db.runInTransaction(() -> {
            if (dao.vehicles().size() < 2) throw new IllegalArgumentException("차량은 최소 한 대 있어야 합니다.");
            dao.deleteVehicle(id);
            if (dao.preferences().currentVehicleId.equals(id)) selectVehicle(dao.vehicles().get(0).id);
        });
        cleanUpFiles(false);
    }

    /** 거리 단위·테마는 차량별로 저장됩니다. */
    public void saveDisplaySettings(String vehicleId, String unit, String theme) {
        db.runInTransaction(() -> {
            Vehicle vehicle = dao.vehicle(vehicleId);
            if (vehicle == null) throw new IllegalArgumentException("차량이 없습니다.");
            vehicle.unit = unit;
            vehicle.theme = theme;
            saveVehicle(vehicle, false);
            selectVehicle(vehicleId);
        });
    }

    // ---------------------------------------------------------------- 교체 주기

    public void saveRule(Rule rule) {
        Validation.rule(rule);
        dao.saveRule(rule);
    }

    /** 정비 항목의 다음 교체 알림(며칠 전, -1은 끔)만 바꿉니다. */
    public void setReminder(String vehicleId, String ruleId, int remindDays) {
        if (!Reminders.isValidOption(remindDays)) throw new IllegalArgumentException("알림 설정을 확인해 주세요.");
        db.runInTransaction(() -> {
            for (Rule rule : dao.rules(vehicleId)) {
                if (!rule.id.equals(ruleId)) continue;
                rule.remindDays = remindDays;
                dao.saveRule(rule);
            }
        });
    }

    /** 알림 시각 (HH:mm). */
    public void setReminderTime(String time) {
        Reminders.parseTime(time); // 형식 검사
        db.runInTransaction(() -> {
            Preferences prefs = dao.preferences();
            prefs.reminderTime = time;
            dao.savePreferences(prefs);
        });
    }

    /** 주행거리 기록이 오래되면 묻는 알림 켜기/끄기. */
    public void setOdometerReminder(boolean enabled) {
        db.runInTransaction(() -> {
            Preferences prefs = dao.preferences();
            prefs.odometerReminder = enabled;
            dao.savePreferences(prefs);
        });
    }

    public void deleteRule(Rule rule) {
        dao.deleteRule(rule.vehicleId, rule.id);
    }

    // ---------------------------------------------------------------- 내 차 정보

    /** 차량의 내 차 정보를 통째로 바꿉니다. 값이 빈 줄은 저장하지 않습니다. */
    public void saveSpecs(String vehicleId, List<VehicleSpec> specs) {
        for (VehicleSpec spec : specs) Validation.spec(spec);
        db.runInTransaction(() -> {
            if (dao.vehicle(vehicleId) == null) throw new IllegalArgumentException("차량이 없습니다.");
            dao.deleteSpecs(vehicleId);
            int order = 0;
            for (VehicleSpec spec : specs) {
                if (spec.value.isEmpty()) continue;
                spec.vehicleId = vehicleId;
                spec.orderIndex = order++;
                dao.saveSpec(spec);
            }
        });
    }

    public List<Entry> entries(String vehicleId) {
        return dao.entries(vehicleId);
    }
}
