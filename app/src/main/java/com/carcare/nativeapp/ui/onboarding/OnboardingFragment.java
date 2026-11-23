package com.carcare.nativeapp.ui.onboarding;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.entity.Vehicle;
import com.carcare.nativeapp.databinding.FragmentOnboardingBinding;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.BackupPrompts;
import com.carcare.nativeapp.ui.editor.VehicleForm;

/**
 * 첫 실행 차량 등록 화면. 등록된 차량이 없을 때만 MainActivity가 보여줍니다.
 * 등록이 끝나면 ViewModel이 새 데이터를 발행하고, MainActivity가 홈 탭으로 바꿉니다.
 */
public class OnboardingFragment extends Fragment {
    private GarageViewModel viewModel;
    private FragmentOnboardingBinding b;
    private VehicleForm form;

    private final ActivityResultLauncher<String[]> openBackup = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::readBackup);

    public OnboardingFragment() {
        super(R.layout.fragment_onboarding);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GarageViewModel.class);
        b = FragmentOnboardingBinding.bind(view);
        form = new VehicleForm(b.form, getChildFragmentManager());

        b.start.setOnClickListener(v -> register());
        b.restore.setOnClickListener(v -> openBackup.launch(new String[]{"*/*"}));
    }

    private void register() {
        form.errorView().setText("");
        Vehicle vehicle;
        try {
            vehicle = form.read(null);
        } catch (IllegalArgumentException e) {
            form.errorView().setText(e.getMessage());
            return;
        }
        b.start.setEnabled(false);
        viewModel.saveVehicle(vehicle, true, () -> { /* MainActivity가 홈으로 전환 */ }, message -> {
            if (b == null) return;
            b.start.setEnabled(true);
            form.errorView().setText(message);
        });
    }

    private void readBackup(Uri uri) {
        if (uri == null) return;
        viewModel.readBackup(uri, plan -> {
            if (!isAdded()) return;
            BackupPrompts.confirmImport(requireContext(), plan, false, () -> viewModel.importBackup(plan));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
