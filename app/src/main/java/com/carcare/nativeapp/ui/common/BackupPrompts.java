package com.carcare.nativeapp.ui.common;

import android.content.Context;
import com.carcare.nativeapp.data.backup.BackupCodec;

/** 백업 가져오기 전 확인 창 (설정 화면, 첫 실행 등록 화면 공용). */
public final class BackupPrompts {
    private BackupPrompts() {}

    /**
     * @param hasExistingRecords 이미 차량이 등록돼 있는지 (전체 백업이면 기존 기록이 교체됨을 경고)
     */
    public static void confirmImport(Context context, BackupCodec.ImportPlan plan, boolean hasExistingRecords,
                                     Runnable onConfirm) {
        String message;
        if (!plan.replacesAllVehicles) {
            message = "기존 기록을 유지하고 새 차량으로 가져옵니다.";
        } else if (hasExistingRecords) {
            message = "현재 기록 전체를 백업의 " + plan.vehicles.size()
                    + "대 차량으로 교체합니다. 기존 기록을 먼저 내보냈는지 확인해 주세요.";
        } else {
            message = "백업의 " + plan.vehicles.size() + "대 차량과 기록을 가져옵니다.";
        }
        Ui.confirm(context, "JSON 백업 가져오기", message, "가져오기", onConfirm);
    }
}
