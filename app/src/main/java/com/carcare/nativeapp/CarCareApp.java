package com.carcare.nativeapp;

import android.app.Application;
import android.content.Context;
import androidx.annotation.VisibleForTesting;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.notify.ReminderWorker;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 앱 전체에서 하나만 있는 객체(DB 저장소, 백그라운드 스레드)를 보관합니다.
 * 알림 예약처럼 화면 없이 돌아가는 기능도 여기서 저장소를 가져다 쓰면 됩니다.
 */
public class CarCareApp extends Application {
    /** DB 작업은 모두 이 스레드 하나에서 순서대로 실행됩니다. */
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private CarRepository repository;

    @Override
    public void onCreate() {
        super.onCreate();
        // 하루 한 번 교체 시기·주행거리를 확인하는 작업 (이미 예약돼 있으면 그대로)
        ReminderWorker.scheduleDaily(this);
    }

    public static CarCareApp from(Context context) {
        return (CarCareApp) context.getApplicationContext();
    }

    public synchronized CarRepository repository() {
        if (repository == null) repository = new CarRepository(CarDatabase.open(this));
        return repository;
    }

    public ExecutorService io() {
        return io;
    }

    /** 테스트에서 실제 기록 대신 메모리 DB를 쓰도록 바꿉니다. 화면을 띄우기 전에 호출하세요. */
    @VisibleForTesting
    public synchronized void useRepositoryForTest(CarRepository testRepository) {
        repository = testRepository;
    }
}
