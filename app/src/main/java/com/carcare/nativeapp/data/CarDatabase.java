package com.carcare.nativeapp.data;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Preferences;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.data.entity.VehicleSpec;

/**
 * Room DB 정의.
 *
 * <p>테이블 구조를 바꿀 때(필드/테이블 추가):
 * <ol>
 *   <li>entity 클래스를 수정하고 아래 version을 1 올립니다.</li>
 *   <li>{@link Migrations}에 이전 버전 → 새 버전 변경 SQL을 추가합니다.</li>
 *   <li>빌드하면 app/schemas/ 에 새 버전 JSON이 생깁니다. 함께 보관하세요.</li>
 * </ol>
 * Migration 없이 version만 올리면 기존 사용자의 앱이 실행 중 종료됩니다.
 */
@Database(entities = {Vehicle.class, Entry.class, Rule.class, Preferences.class, VehicleSpec.class, Attachment.class},
        version = 6, exportSchema = true)
public abstract class CarDatabase extends RoomDatabase {
    public static final String FILE_NAME = "car-care.db";

    public abstract CarDao carDao();

    /** 기기에 저장되는 실제 DB. */
    public static CarDatabase open(Context context) {
        return Room.databaseBuilder(context.getApplicationContext(), CarDatabase.class, FILE_NAME)
                .addMigrations(Migrations.ALL)
                .build();
    }

    /** 테스트용: 메모리에만 있고 앱을 닫으면 사라지는 DB. 실제 기록에 영향을 주지 않습니다. */
    public static CarDatabase inMemory(Context context) {
        return Room.inMemoryDatabaseBuilder(context.getApplicationContext(), CarDatabase.class).build();
    }
}
