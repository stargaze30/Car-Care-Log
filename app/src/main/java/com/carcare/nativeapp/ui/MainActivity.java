package com.carcare.nativeapp.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.ActivityMainBinding;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.care.CareFragment;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.editor.Pickers;
import com.carcare.nativeapp.ui.editor.RecordEditorDialog;
import com.carcare.nativeapp.ui.history.HistoryFragment;
import com.carcare.nativeapp.ui.home.HomeFragment;
import com.carcare.nativeapp.ui.onboarding.OnboardingFragment;
import com.carcare.nativeapp.ui.settings.SettingsFragment;
import com.carcare.nativeapp.ui.stats.StatsFragment;

/**
 * 앱의 유일한 Activity. 하는 일은 세 가지뿐입니다:
 * 하단 탭 전환, 차량 선택 버튼, 테마(라이트/다크) 적용. 각 탭의 내용은 ui/&lt;탭&gt;/*Fragment.java 에 있습니다.
 * 알림·앱 바로가기·홈 화면 위젯으로 열리면 해당 차량의 관리 탭이나 입력 창으로 바로 갑니다 ({@link #openIntent}).
 * 앱 바로가기 목록은 res/xml/shortcuts.xml, 위젯은 widget/CarWidget.
 */
public class MainActivity extends AppCompatActivity {
    private static final String EXTRA_VEHICLE_ID = "vehicleId";
    private static final String EXTRA_OPEN = "open";
    /** 알림·바로가기·위젯에서 열 화면: 관리 탭 / 주행거리·주유·정비 입력 창. 바로가기(shortcuts.xml)의 extra 값과 같아야 합니다. */
    public static final String OPEN_CARE = "care";
    public static final String OPEN_ODOMETER = "odometer";
    public static final String OPEN_FUEL = "fuel";
    public static final String OPEN_MAINTENANCE = "maintenance";

    private ActivityMainBinding binding;
    private GarageViewModel viewModel;
    /** 알림으로 열렸을 때 데이터를 읽은 뒤 처리할 요청. */
    @Nullable private String pendingVehicleId;
    @Nullable private String pendingOpen;

    /** 알림·위젯을 눌렀을 때 열 Intent. vehicleId가 null이면 지금 선택된 차량. */
    public static Intent openIntent(Context context, @Nullable String vehicleId, String open) {
        return new Intent(context, MainActivity.class)
                .putExtra(EXTRA_VEHICLE_ID, vehicleId)
                .putExtra(EXTRA_OPEN, open)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarPadding();

        viewModel = new ViewModelProvider(this).get(GarageViewModel.class);
        binding.vehiclePicker.setOnClickListener(v -> Pickers.chooseVehicle(this, viewModel));
        binding.navigation.setOnItemSelectedListener(item -> {
            showTab(item.getItemId());
            return true;
        });
        setMainChromeVisible(false); // 데이터를 읽기 전까지 탭 메뉴 숨김

        viewModel.needsSetup().observe(this, needsSetup -> {
            if (Boolean.TRUE.equals(needsSetup)) showOnboarding();
        });
        viewModel.garage().observe(this, this::onGarageChanged);
        viewModel.errors().observe(this, event -> {
            String message = event.consume();
            if (message != null) Ui.showError(this, message);
        });
        if (savedInstanceState == null) readOpenRequest(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        readOpenRequest(intent);
        GarageSnapshot garage = viewModel.current();
        if (garage != null) handleOpenRequest(garage);
    }

    private void readOpenRequest(Intent intent) {
        if (intent == null || intent.getStringExtra(EXTRA_OPEN) == null) return;
        pendingVehicleId = intent.getStringExtra(EXTRA_VEHICLE_ID);
        pendingOpen = intent.getStringExtra(EXTRA_OPEN);
    }

    /** 알림·바로가기·위젯 요청 처리: 다른 차량이면 먼저 그 차량으로 바꾸고, 바뀐 데이터가 오면 화면을 엽니다. */
    private void handleOpenRequest(GarageSnapshot garage) {
        if (pendingOpen == null) return;
        if (pendingVehicleId != null && !pendingVehicleId.equals(garage.vehicle.id)) {
            boolean exists = false;
            for (com.carcare.nativeapp.data.entity.Vehicle v : garage.vehicles) exists |= v.id.equals(pendingVehicleId);
            String target = pendingVehicleId;
            pendingVehicleId = null;
            if (exists) {
                viewModel.selectVehicle(target); // 바뀐 데이터가 오면 다시 불립니다
                return;
            }
        }
        String open = pendingOpen;
        pendingOpen = null;
        pendingVehicleId = null;
        RecordType editor = editorFor(open);
        if (editor != null) {
            showTab(R.id.tab_home);
            binding.navigation.getMenu().findItem(R.id.tab_home).setChecked(true);
            RecordEditorDialog.open(getSupportFragmentManager(), editor, null);
        } else if (OPEN_CARE.equals(open)) {
            showTab(R.id.tab_care);
            binding.navigation.getMenu().findItem(R.id.tab_care).setChecked(true);
        }
    }

    /** 바로 띄울 입력 창. 입력 창이 아니면 null. */
    @Nullable
    private static RecordType editorFor(String open) {
        if (OPEN_ODOMETER.equals(open)) return RecordType.ODOMETER;
        if (OPEN_FUEL.equals(open)) return RecordType.FUEL;
        if (OPEN_MAINTENANCE.equals(open)) return RecordType.MAINTENANCE;
        return null;
    }

    /** 하단 탭 id → 화면. 탭을 추가하면 menu/bottom_navigation.xml과 여기를 함께 고치세요. */
    private Fragment createTab(int tabId) {
        if (tabId == R.id.tab_history) return new HistoryFragment();
        if (tabId == R.id.tab_care) return new CareFragment();
        if (tabId == R.id.tab_stats) return new StatsFragment();
        if (tabId == R.id.tab_settings) return new SettingsFragment();
        return new HomeFragment();
    }

    private void showTab(int tabId) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.tabContainer, createTab(tabId), "tab-" + tabId)
                .commit();
    }

    @Nullable
    private Fragment currentScreen() {
        return getSupportFragmentManager().findFragmentById(R.id.tabContainer);
    }

    /** 등록된 차량이 없을 때: 탭 메뉴를 숨기고 차량 등록 화면만 보여줍니다. */
    private void showOnboarding() {
        pendingOpen = null; // 바로가기로 열었어도 차량 등록이 먼저
        pendingVehicleId = null;
        Ui.visible(binding.loading, false);
        setMainChromeVisible(false);
        if (!(currentScreen() instanceof OnboardingFragment)) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.tabContainer, new OnboardingFragment(), "onboarding")
                    .commit();
        }
    }

    private void onGarageChanged(GarageSnapshot garage) {
        if (garage == null) return;
        Ui.visible(binding.loading, false);
        setMainChromeVisible(true);
        binding.vehiclePicker.setText(garage.vehicle.name);
        // 첫 데이터를 받았거나 차량 등록을 막 마쳤으면 홈 탭으로
        Fragment current = currentScreen();
        if (current == null || current instanceof OnboardingFragment) {
            showTab(R.id.tab_home);
            binding.navigation.getMenu().findItem(R.id.tab_home).setChecked(true);
        }
        applyTheme(garage.prefs.theme);
        handleOpenRequest(garage);
    }

    /** 하단 탭 메뉴와 차량 선택 버튼. */
    private void setMainChromeVisible(boolean visible) {
        Ui.visible(binding.navigation, visible);
        Ui.visible(binding.vehiclePicker, visible);
    }

    /** 테마가 바뀌면 AppCompat이 Activity를 다시 만들어 색을 적용합니다(데이터는 ViewModel에 남아 있음). */
    private void applyTheme(String theme) {
        int mode;
        if ("dark".equals(theme)) mode = AppCompatDelegate.MODE_NIGHT_YES;
        else if ("light".equals(theme)) mode = AppCompatDelegate.MODE_NIGHT_NO;
        else mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        int current = AppCompatDelegate.getDefaultNightMode();
        if (current == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED) current = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (current != mode) AppCompatDelegate.setDefaultNightMode(mode);
    }

    /** 화면 위아래의 상태바·내비게이션바·키보드에 내용이 가리지 않게 여백을 줍니다. */
    private void applySystemBarPadding() {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), binding.getRoot()).setAppearanceLightStatusBars(!night);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }
}
