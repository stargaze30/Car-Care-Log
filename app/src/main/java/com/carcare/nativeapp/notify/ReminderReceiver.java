package com.carcare.nativeapp.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.carcare.nativeapp.CarCareApp;

/**
 * 예약한 시각이 되면(또는 휴대폰을 다시 켜거나 앱이 업데이트되면) 불립니다.
 * 알림 확인은 ReminderWorker에 맡기고, 재부팅·업데이트 때는 예약만 다시 합니다.
 */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (ReminderScheduler.ACTION_CHECK.equals(intent.getAction())) {
            ReminderWorker.runOnce(context); // 다 끝나면 Worker가 다음 날을 예약
            return;
        }
        // BOOT_COMPLETED / MY_PACKAGE_REPLACED: 알람은 재부팅하면 사라지므로 다시 예약
        PendingResult pending = goAsync();
        CarCareApp.from(context).io().execute(() -> {
            try {
                ReminderScheduler.scheduleFromSettings(context);
            } finally {
                pending.finish();
            }
        });
    }
}
