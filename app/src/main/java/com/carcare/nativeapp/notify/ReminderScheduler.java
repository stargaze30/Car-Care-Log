package com.carcare.nativeapp.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.work.WorkManager;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.domain.Reminders;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * 매일 설정한 시각(기본 오전 9시)에 알림 확인을 예약합니다.
 * AlarmManager가 그 시각에 ReminderReceiver를 깨우고, 받는 쪽이 ReminderWorker를 실행한 뒤 다음 날을 다시 예약합니다.
 * 정확한 알람(USE_EXACT_ALARM)을 써서 정한 시각에 맞춰 실행됩니다. 막혀 있으면 10분 안에 실행됩니다.
 */
public final class ReminderScheduler {
    private ReminderScheduler() {}

    static final String ACTION_CHECK = "com.carcare.nativeapp.action.REMINDER_CHECK";

    /** 다음 hh:mm(오늘 지났으면 내일)으로 예약. 이전 예약은 바뀝니다. */
    public static void schedule(Context context, String time) {
        LocalTime at = Reminders.parseTime(time);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().atTime(at);
        if (!next.isAfter(now)) next = next.plusDays(1);
        long triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();

        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        PendingIntent check = checkIntent(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            // 정확한 알람이 막혀 있으면 10분 안에 실행되도록
            alarms.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 10 * 60 * 1000L, check);
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, check);
        }
    }

    /** DB에 저장된 시각으로 예약 (앱 시작·재부팅 때). 백그라운드 스레드에서 부르세요. */
    public static void scheduleFromSettings(Context context) {
        Preferences prefs = CarCareApp.from(context).repository().dao().preferences();
        schedule(context, prefs == null ? "09:00" : prefs.reminderTime);
        // 5단계 첫 버전의 하루 주기 WorkManager 작업은 더 쓰지 않으므로 정리
        WorkManager.getInstance(context).cancelUniqueWork("daily-reminder-check");
    }

    private static PendingIntent checkIntent(Context context) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(ACTION_CHECK);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
