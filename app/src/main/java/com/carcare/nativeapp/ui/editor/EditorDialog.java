package com.carcare.nativeapp.ui.editor;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.ui.GarageViewModel;
import java.util.function.Consumer;

/**
 * 입력창 공통 틀: [취소] [저장] (+ 선택적으로 [삭제]).
 *
 * <p>저장을 누르면 {@link #readForm()}이 입력값을 검사합니다. 잘못된 값이면 IllegalArgumentException의
 * 메시지가 창 아래에 빨갛게 보이고 창은 닫히지 않습니다. 저장이 끝나면 창이 닫힙니다.
 * DialogFragment라서 화면을 회전해도 입력 중인 내용이 유지됩니다.
 */
public abstract class EditorDialog extends DialogFragment {
    protected GarageViewModel viewModel;
    /** 창을 열 때의 데이터. */
    protected GarageSnapshot garage;
    private boolean cannotOpen;

    /** 검사를 통과한 입력값을 실제로 저장하는 동작. */
    protected interface SaveAction {
        void start(Runnable onSaved, Consumer<String> onError);
    }

    /** arguments를 읽고 수정할 대상을 찾습니다. 대상이 사라졌으면 false(창을 열지 않음). */
    protected abstract boolean load(@NonNull Bundle args);

    protected abstract String title();

    /** 입력 폼을 만들고 기존 값을 채웁니다. */
    protected abstract View createForm(LayoutInflater inflater);

    /** 오류 메시지를 보여줄 TextView. */
    protected abstract TextView errorView();

    /** 입력값을 읽어 검사하고 저장 동작을 돌려줍니다. 잘못된 값이면 IllegalArgumentException. */
    protected abstract SaveAction readForm();

    /** [삭제] 같은 추가 버튼이 필요하면 덮어쓰세요. */
    protected void addButtons(AlertDialog.Builder builder) {}

    /** 저장 후 창이 닫히기 직전에 호출됩니다. */
    protected void onSaved() {}

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(GarageViewModel.class);
        garage = viewModel.current();
        AlertDialog.Builder builder = new MaterialAlertDialogBuilder(requireContext());
        if (garage == null || !load(requireArguments())) {
            cannotOpen = true;
            return builder.create();
        }

        builder.setTitle(title())
                .setView(createForm(getLayoutInflater()))
                .setNegativeButton("취소", null)
                .setPositiveButton("저장", null); // 리스너는 아래에서 직접 달아 자동으로 닫히지 않게 합니다.
        addButtons(builder);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setOnClickListener(v -> trySave(save));
        });
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (cannotOpen) dismissAllowingStateLoss();
    }

    private void trySave(Button save) {
        errorView().setText("");
        SaveAction action;
        try {
            action = readForm();
        } catch (IllegalArgumentException e) {
            errorView().setText(e.getMessage());
            return;
        }
        save.setEnabled(false);
        action.start(() -> {
            if (!isAdded()) return;
            onSaved();
            dismissAllowingStateLoss();
        }, message -> {
            if (!isAdded()) return;
            save.setEnabled(true);
            errorView().setText(message);
        });
    }

    protected static Bundle args(String key, @Nullable String value) {
        Bundle bundle = new Bundle();
        bundle.putString(key, value);
        return bundle;
    }
}
