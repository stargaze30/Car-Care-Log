package com.carcare.nativeapp.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.ui.MainActivity;
import java.time.LocalDate;

/**
 * 홈 화면 위젯 (9단계): 선택된 차량의 주행거리와 다음 교체 항목 2개, 주유·정비·주행거리 바로 기록 버튼.
 *
 * <p>위젯은 앱 밖(런처)에 그려지므로 화면 대신 RemoteViews로 "이렇게 그려 달라"고 보냅니다.
 * 갱신 시점: 위젯을 처음 놓을 때(onUpdate), 앱에서 무엇이든 저장할 때(GarageViewModel),
 * 매일 알림 확인 때(ReminderWorker). 글자는 {@link WidgetSummary}, 모양은 layout/widget_car.xml.
 */
public class CarWidget extends AppWidgetProvider {
    private static final String TAG = "CarWidget";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        // 방송 수신기는 메인 스레드에서 짧게 끝나야 하므로 DB 읽기는 백그라운드에서
        PendingResult pending = goAsync();
        CarCareApp.from(context).io().execute(() -> {
            try {
                updateFromDatabase(context);
            } finally {
                pending.finish();
            }
        });
    }

    /** DB를 직접 읽어 모든 위젯을 다시 그립니다. 백그라운드 스레드에서 부르세요. */
    @WorkerThread
    public static void updateFromDatabase(Context context) {
        if (widgetIds(context).length == 0) return;
        try {
            CarRepository repo = CarCareApp.from(context).repository();
            update(context, repo.hasVehicle() ? repo.snapshot() : null);
        } catch (RuntimeException e) {
            Log.w(TAG, "위젯 갱신 실패", e);
        }
    }

    /**
     * 이미 읽어 둔 데이터로 모든 위젯을 다시 그립니다. 놓인 위젯이 없으면 아무것도 하지 않습니다.
     * 위젯 갱신이 실패해도 저장 같은 본래 작업에는 영향이 없게 오류를 삼킵니다.
     */
    public static void update(Context context, @Nullable GarageSnapshot garage) {
        int[] ids = widgetIds(context);
        if (ids.length == 0) return;
        try {
            WidgetSummary summary = garage == null
                    ? WidgetSummary.noVehicle()
                    : WidgetSummary.of(garage, LocalDate.now());
            AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context, summary));
        } catch (RuntimeException e) {
            Log.w(TAG, "위젯 갱신 실패", e);
        }
    }

    private static int[] widgetIds(Context context) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, CarWidget.class));
    }

    private static RemoteViews views(Context context, WidgetSummary s) {
        RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_car);
        v.setTextViewText(R.id.vehicleName, s.vehicleName);
        v.setTextViewText(R.id.odometer, s.odometer);

        int[][] rowIds = {
                {R.id.row1, R.id.row1Item, R.id.row1Detail},
                {R.id.row2, R.id.row2Item, R.id.row2Detail},
        };
        for (int i = 0; i < rowIds.length; i++) {
            boolean shown = i < s.rows.size();
            v.setViewVisibility(rowIds[i][0], shown ? View.VISIBLE : View.GONE);
            if (!shown) continue;
            WidgetSummary.Row row = s.rows.get(i);
            v.setTextViewText(rowIds[i][1], row.item);
            v.setTextViewText(rowIds[i][2], row.detail);
            setTextColor(context, v, rowIds[i][2], row.urgent ? R.color.status_overdue : R.color.muted);
        }
        v.setViewVisibility(R.id.dueEmpty, s.rows.isEmpty() ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.dueEmpty, s.emptyText);

        // 누르면: 바탕 → 앱, 교체 항목 → 관리 탭, 버튼 → 해당 입력 창
        v.setOnClickPendingIntent(android.R.id.background, open(context, 0, null, null));
        boolean hasVehicle = s.vehicleId != null;
        v.setOnClickPendingIntent(R.id.dueRows,
                open(context, 1, s.vehicleId, hasVehicle ? MainActivity.OPEN_CARE : null));
        v.setOnClickPendingIntent(R.id.addFuel,
                open(context, 2, s.vehicleId, hasVehicle ? MainActivity.OPEN_FUEL : null));
        v.setOnClickPendingIntent(R.id.addMaintenance,
                open(context, 3, s.vehicleId, hasVehicle ? MainActivity.OPEN_MAINTENANCE : null));
        v.setOnClickPendingIntent(R.id.recordOdometer,
                open(context, 4, s.vehicleId, hasVehicle ? MainActivity.OPEN_ODOMETER : null));
        return v;
    }

    /**
     * Android 12부터는 색 "리소스"를 넘겨 런처가 라이트/다크에 맞는 색을 고르게 합니다.
     * 그 전에는 지금 앱 설정 기준의 색 값을 넘깁니다 (다크 모드를 바꾸면 다음 갱신 때 맞춰짐).
     */
    private static void setTextColor(Context context, RemoteViews v, int viewId, int colorRes) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            v.setColorStateList(viewId, "setTextColor", colorRes);
        } else {
            v.setTextColor(viewId, ContextCompat.getColor(context, colorRes));
        }
    }

    /** requestCode가 버튼마다 달라야 extra만 다른 PendingIntent가 서로 덮어쓰지 않습니다. */
    private static PendingIntent open(Context context, int requestCode, @Nullable String vehicleId, @Nullable String screen) {
        Intent intent = screen == null
                ? new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                : MainActivity.openIntent(context, vehicleId, screen);
        return PendingIntent.getActivity(context, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
