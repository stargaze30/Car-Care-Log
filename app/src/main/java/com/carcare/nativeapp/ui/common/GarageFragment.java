package com.carcare.nativeapp.ui.common;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.data.entity.Rule;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.editor.RecordEditorDialog;
import com.carcare.nativeapp.ui.editor.RuleEditorDialog;

/**
 * 탭 화면의 공통 부모. 데이터가 바뀔 때마다 {@link #render}가 호출됩니다.
 *
 * <p>새 탭을 만들 때: 이 클래스를 상속하고 → onViewCreated에서 버튼 연결 → render에서 데이터 표시.
 */
public abstract class GarageFragment extends Fragment {
    protected GarageViewModel viewModel;

    protected GarageFragment(@LayoutRes int layout) {
        super(layout);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GarageViewModel.class);
        bindViews(view);
        viewModel.garage().observe(getViewLifecycleOwner(), garage -> {
            if (garage != null) render(garage);
        });
    }

    /** 화면이 만들어질 때 한 번: Binding 연결, 버튼 리스너 등록. */
    protected abstract void bindViews(@NonNull View view);

    /** 데이터가 바뀔 때마다: 화면 내용을 다시 채웁니다. */
    protected abstract void render(@NonNull GarageSnapshot garage);

    // ---- 여러 탭에서 쓰는 입력창 열기 ----

    protected void openRecordEditor(RecordType type, @Nullable Entry existing) {
        RecordEditorDialog.open(getParentFragmentManager(), type, existing == null ? null : existing.id);
    }

    protected void openRuleEditor(@Nullable Rule existing) {
        RuleEditorDialog.open(getParentFragmentManager(), existing == null ? null : existing.id);
    }
}
