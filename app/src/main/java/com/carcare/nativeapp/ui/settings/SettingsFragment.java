package com.carcare.nativeapp.ui.settings;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.BuildConfig;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.FragmentSettingsBinding;
import com.carcare.nativeapp.domain.Catalog;
import com.carcare.nativeapp.domain.Ids;
import com.carcare.nativeapp.domain.Reminders;
import com.carcare.nativeapp.notify.Notifications;
import com.carcare.nativeapp.notify.ReminderWorker;
import com.carcare.nativeapp.ui.common.BackupPrompts;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.editor.VehicleEditorDialog;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

/** 설정 탭: 차량 정보, 단위·테마, 백업/복원, 차량 삭제. 레이아웃: fragment_settings.xml */
public class SettingsFragment extends GarageFragment {
    private FragmentSettingsBinding b;
    /** render() 중에 스위치 값을 바꿀 때 저장 이벤트가 생기지 않게. */
    private boolean rendering;

    // 시스템 파일 선택기. 결과(Uri)를 받으면 실제 저장/읽기를 합니다.
    private final ActivityResultLauncher<String> saveJson = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), this::writePendingExport);
    private final ActivityResultLauncher<String> saveCsv = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"), this::writePendingExport);
    private final ActivityResultLauncher<String[]> openBackup = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::readBackup);

    public SettingsFragment() {
        super(R.layout.fragment_settings);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentSettingsBinding.bind(view);
        Ui.setOptions(b.unitSpinner, Catalog.DISTANCE_UNITS.labels(), 0);
        Ui.setOptions(b.themeSpinner, Catalog.THEMES.labels(), 0);

        b.editVehicle.setOnClickListener(v -> {
            GarageSnapshot g = viewModel.current();
            if (g != null) VehicleEditorDialog.open(getParentFragmentManager(), g.vehicle.id);
        });
        b.saveDisplay.setOnClickListener(v -> saveDisplaySettings());
        b.exportJson.setOnClickListener(v -> exportJson());
        b.exportCsv.setOnClickListener(v -> exportCsv());
        b.importJson.setOnClickListener(v -> openBackup.launch(new String[]{"*/*"}));
        b.deleteVehicle.setOnClickListener(v -> confirmDeleteVehicle());
        b.reminderTime.setOnClickListener(v -> pickReminderTime());
        b.odometerReminder.setOnCheckedChangeListener((button, checked) -> {
            if (!rendering) viewModel.setOdometerReminder(checked);
        });
        b.openNotificationSettings.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().getPackageName())));

        // ⚠️ 개발용 샘플 데이터 (디버그 빌드에서만). 제출 전에 이 블록과 레이아웃의 devCard를 지우세요.
        Ui.visible(b.devCard, BuildConfig.DEBUG);
        b.fillSample.setOnClickListener(v -> viewModel.fillSampleData());
        b.removeSample.setOnClickListener(v -> viewModel.removeSampleData());
        b.checkRemindersNow.setOnClickListener(v -> {
            Notifications.requestPermissionIfNeeded(requireActivity());
            ReminderWorker.runNow(requireContext());
            Toast.makeText(requireContext(), "알림 조건을 확인했어요.", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        // 안드로이드 설정에서 알림을 켜고 돌아오면 안내 버튼을 숨깁니다.
        if (b != null) Ui.visible(b.openNotificationSettings, !Notifications.canPost(requireContext()));
    }

    @Override
    protected void render(@NonNull GarageSnapshot g) {
        b.unitSpinner.setSelection(Catalog.DISTANCE_UNITS.indexOf(g.prefs.unit));
        b.themeSpinner.setSelection(Catalog.THEMES.indexOf(g.prefs.theme));
        Ui.visible(b.deleteVehicle, g.vehicles.size() > 1);
        b.reminderTime.setText(Reminders.timeLabel(g.prefs.reminderTime));
        rendering = true; // 화면에 값을 넣는 동안은 저장하지 않음
        b.odometerReminder.setChecked(g.prefs.odometerReminder);
        rendering = false;
    }

    /** 알림 시간 고르기 (시계 모양 선택기). */
    private void pickReminderTime() {
        GarageSnapshot g = viewModel.current();
        if (g == null) return;
        java.time.LocalTime current = Reminders.parseTime(g.prefs.reminderTime);
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText("알림 시간")
                .setPositiveButtonText("확인")
                .setNegativeButtonText("취소")
                .build();
        picker.addOnPositiveButtonClickListener(v -> viewModel.setReminderTime(
                String.format(java.util.Locale.ROOT, "%02d:%02d", picker.getHour(), picker.getMinute())));
        picker.show(getParentFragmentManager(), "reminder-time");
    }

    private void saveDisplaySettings() {
        GarageSnapshot g = viewModel.current();
        if (g == null) return;
        String unit = Catalog.DISTANCE_UNITS.keyAt(b.unitSpinner.getSelectedItemPosition());
        String theme = Catalog.THEMES.keyAt(b.themeSpinner.getSelectedItemPosition());
        viewModel.saveDisplaySettings(g.vehicle.id, unit, theme);
    }

    private void confirmDeleteVehicle() {
        GarageSnapshot g = viewModel.current();
        if (g == null) return;
        String id = g.vehicle.id;
        Ui.confirm(requireContext(), "차량 기록 삭제", g.vehicle.name + "의 모든 기록과 교체 주기를 삭제합니다.", "삭제",
                () -> viewModel.removeVehicle(id));
    }

    // ================================================================ 백업

    private void exportJson() {
        if (isExportInProgress()) return;
        viewModel.buildJsonExport(text -> {
            viewModel.pendingExport = text;
            saveJson.launch("Car-Care-" + Ids.today() + ".json");
        });
    }

    private void exportCsv() {
        GarageSnapshot g = viewModel.current();
        if (g == null || isExportInProgress()) return;
        viewModel.buildCsvExport(g.vehicle.id, text -> {
            viewModel.pendingExport = text;
            saveCsv.launch("Car-Care-" + Ids.today() + ".csv");
        });
    }

    private boolean isExportInProgress() {
        if (viewModel.pendingExport == null) return false;
        Toast.makeText(requireContext(), "파일 저장을 먼저 마쳐 주세요.", Toast.LENGTH_SHORT).show();
        return true;
    }

    /** 사용자가 저장 위치를 고르면 호출됩니다. 취소하면 uri가 null. */
    private void writePendingExport(Uri uri) {
        String text = viewModel.pendingExport;
        viewModel.pendingExport = null;
        if (uri == null) return;
        if (text == null) {
            Ui.showError(requireContext(), "내보내기를 다시 눌러 주세요.");
            return;
        }
        viewModel.writeFile(uri, text, () -> {
            if (isAdded()) Toast.makeText(requireContext(), "백업을 저장했습니다.", Toast.LENGTH_LONG).show();
        });
    }

    private void readBackup(Uri uri) {
        if (uri == null) return;
        viewModel.readBackup(uri, plan -> {
            if (!isAdded()) return;
            BackupPrompts.confirmImport(requireContext(), plan, true, () -> viewModel.importBackup(plan));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
