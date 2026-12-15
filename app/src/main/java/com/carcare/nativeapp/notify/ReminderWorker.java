package com.carcare.nativeapp.notify;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.OneTimeWorkRequest;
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
import com.carcare.nativeapp.widget.CarWidget;
import java.time.LocalDate;
import java.util.List;

/**
 * 모든 차량의 교체 시기와 주행거리 기록을 확인해 알림을 보냅니다.
 * 매일 설정한 시각(ReminderScheduler)에 실행되고, 끝나면 다음 날을 예약합니다.
 * 무엇을 보낼지는 domain/Reminders, 알림 모양은 Notifications.
 */
public class ReminderWorker extends Worker {
    private static final String KEY_FORCE = "force";

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /** 지금 한 번 확인 (예약한 시각이 됐을 때 ReminderReceiver가 부름). */
    static void runOnce(Context context) {
        WorkManager.getInstance(context).enqueue(new OneTimeWorkRequest.Builder(ReminderWorker.class).build());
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
        CarWidget.updateFromDatabase(context); // 날짜가 바뀌어 남은 일수·예상일도 바뀜
        if (!force) ReminderScheduler.scheduleFromSettings(context); // 내일 같은 시각
        return Result.success();
    }
}
