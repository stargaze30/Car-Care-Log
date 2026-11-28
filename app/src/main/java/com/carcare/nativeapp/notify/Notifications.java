package com.carcare.nativeapp.notify;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.domain.DrivingPace;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.ui.MainActivity;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 안드로이드 알림을 만들고 보냅니다. 언제 보낼지는 domain/Reminders가 정하고, ReminderWorker가 하루 한 번 부릅니다.
 * 알림을 누르면 MainActivity가 열리고, 관리 탭 또는 주행거리 입력 창으로 바로 갑니다.
 */
public final class Notifications {
    private Notifications() {}

    private static final String CHANNEL_DUE = "due";
    private static final String CHANNEL_ODOMETER = "odometer";

    /** 알림 채널(안드로이드 설정 → 알림에 보이는 분류). 여러 번 불러도 괜찮습니다. */
    public static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL_DUE, "소모품 교체 알림",
                NotificationManager.IMPORTANCE_DEFAULT));
        manager.createNotificationChannel(new NotificationChannel(CHANNEL_ODOMETER, "주행거리 입력 요청",
                NotificationManager.IMPORTANCE_LOW));
    }

    /** 알림을 보낼 수 있는지 (Android 13부터는 권한, 그 전에는 사용자 설정). */
    public static boolean canPost(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /** 알림 권한이 없으면 물어봅니다 (Android 13 이상). 사용자가 알림을 고를 때 부릅니다. */
    public static void requestPermissionIfNeeded(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        ActivityCompat.requestPermissions(activity, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    /** 교체 알림. 보냈으면 true. */
    public static boolean showDue(Context context, Vehicle vehicle, Reminders.DueReminder reminder, LocalDate today) {
        if (!canPost(context)) return false;
        String title = reminder.title(vehicle.name);
        String text = reminder.message(vehicle.name, today);
        Intent open = MainActivity.openIntent(context, vehicle.id, MainActivity.OPEN_CARE);
        post(context, CHANNEL_DUE, (vehicle.id + "/" + reminder.rule.id).hashCode(), title, text, open);
        return true;
    }

    /** 지금 주행거리를 묻는 알림. 보냈으면 true. */
    public static boolean showOdometer(Context context, Vehicle vehicle, DrivingPace pace, LocalDate lastReading,
                                       LocalDate today) {
        if (!canPost(context)) return false;
        long days = ChronoUnit.DAYS.between(lastReading, today);
        String text = vehicle.name + "의 마지막 주행거리 기록이 " + days + "일 전이에요.";
        if (pace != null) {
            text += " 현재 " + String.format(java.util.Locale.KOREA, "%,d", Math.round(pace.estimatedOdometer(today) / 10.0) * 10)
                    + " km 정도로 예상돼요.";
        }
        text += " 현재 주행거리를 기록하면 교체 예상일이 더 정확해져요.";
        Intent open = MainActivity.openIntent(context, vehicle.id, MainActivity.OPEN_ODOMETER);
        post(context, CHANNEL_ODOMETER, (vehicle.id + "/odometer").hashCode(), vehicle.name + " · 주행거리를 알려 주세요", text, open);
        return true;
    }

    @SuppressWarnings("MissingPermission") // canPost에서 확인
    private static void post(Context context, String channel, int id, String title, String text, Intent open) {
        PendingIntent tap = PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_tab_care)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true);
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build());
        } catch (SecurityException ignored) {
            // 권한이 막 꺼진 경우: 조용히 넘어갑니다.
        }
    }
}
