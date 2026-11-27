package com.carcare.nativeapp.notify;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.data.CarDao;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.DrivingPace;
import com.carcare.nativeapp.domain.Reminders;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 하루 한 번(아침 9시쯤) 모든 차량의 교체 시기와 주행거리 기록을 확인해 알림을 보냅니다.
 * 무엇을 보낼지는 domain/Reminders, 알림 모양은 Notifications.
 */
public class ReminderWorker extends Worker {
    private static final String DAILY = "daily-reminder-check";
    private static final String KEY_FORCE = "force";
    private static final LocalTime CHECK_TIME = LocalTime.of(9, 0);

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /** 앱이 켜질 때마다 불러도 이미 예약돼 있으면 그대로 둡니다. */
    public static void scheduleDaily(Context context) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().atTime(CHECK_TIME);
        if (!next.isAfter(now)) next = next.plusDays(1);
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(ReminderWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    /** ⚠️ 개발용: 지금 바로 확인. "이번 주기에 이미 보냄"·"14일에 한 번"을 무시합니다. */
    public static void runNow(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ReminderWorker.class)
                .setInputData(new Data.Builder().putBoolean(KEY_FORCE, true).build())
                .build();
        WorkManager.getInstance(context).enqueue(request);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        boolean force = getInputData().getBoolean(KEY_FORCE, false);
        LocalDate today = LocalDate.now();
        Notifications.ensureChannels(context);

        CarRepository repo = CarCareApp.from(context).repository();
        CarDao dao = repo.dao();
        repo.runInTransaction(() -> {
            Preferences prefs = dao.preferences();
            if (prefs == null) return;
            boolean askedOdometer = false;
            for (Vehicle vehicle : dao.vehicles()) {
                List<Entry> entries = dao.entries(vehicle.id);
                for (Reminders.DueReminder reminder : Reminders.dueReminders(vehicle, entries, dao.rules(vehicle.id), today, force)) {
                    if (Notifications.showDue(context, vehicle, reminder, today)) {
                        reminder.rule.remindedKey = reminder.cycleKey; // 이번 주기엔 다시 보내지 않음
                        dao.saveRule(reminder.rule);
                    }
                }
                if (Reminders.shouldAskOdometer(prefs, entries, today, force)
                        && Notifications.showOdometer(context, vehicle, DrivingPace.estimate(entries),
                        DrivingPace.lastReadingDate(entries), today)) {
                    askedOdometer = true;
                }
            }
            if (askedOdometer) {
                prefs.odometerPromptedOn = today.toString();
                dao.savePreferences(prefs);
            }
        });
        return Result.success();
    }
}
