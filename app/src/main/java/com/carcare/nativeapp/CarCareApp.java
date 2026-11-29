package com.carcare.nativeapp;

import android.app.Application;
import android.content.Context;
import androidx.annotation.VisibleForTesting;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.notify.ReminderScheduler;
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
        // 매일 설정한 시각에 교체 시기·주행거리를 확인하도록 예약 (DB를 읽으므로 백그라운드에서)
        io.execute(() -> ReminderScheduler.scheduleFromSettings(this));
        // 지난번에 저장하지 않고 닫은 입력창의 사진·녹음 같은 남은 파일 정리
        io.execute(() -> repository().cleanUpFiles(true));
    }

    public static CarCareApp from(Context context) {
        return (CarCareApp) context.getApplicationContext();
    }

    public synchronized CarRepository repository() {
        if (repository == null) {
            repository = new CarRepository(CarDatabase.open(this), new AttachmentFiles(getFilesDir()));
        }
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
