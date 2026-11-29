package com.carcare.nativeapp.ui.editor;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.EditorButtonsBinding;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.function.Consumer;

/**
 * 입력창 공통 틀: 입력 칸 아래에 [삭제] ······ [취소] [저장] 한 줄 (editor_buttons.xml).
 * 버튼 줄은 입력 칸과 같은 스크롤 안에 붙여서, 창 아래에 따로 떠 있거나 세로로 쌓이지 않게 합니다.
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
    private EditorButtonsBinding buttons;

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

    /** 수정 창에서 [삭제]를 누르면 할 일. null이면 [삭제] 버튼을 숨깁니다. */
    @Nullable
    protected Runnable deleteAction() {
        return null;
    }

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

        View form = createForm(getLayoutInflater());
        buttons = EditorButtonsBinding.inflate(getLayoutInflater());
        buttons.cancel.setOnClickListener(v -> dismiss());
        buttons.save.setOnClickListener(v -> trySave(buttons.save));
        Runnable delete = deleteAction();
        Ui.visible(buttons.delete, delete != null);
        if (delete != null) {
            buttons.delete.setOnClickListener(v -> {
                dismiss();
                delete.run();
            });
        }
        return builder.setTitle(title()).setView(withButtons(form, buttons.getRoot())).create();
    }

    /** 폼이 ScrollView면 그 안의 내용 아래에 버튼 줄을 붙여 함께 스크롤되게 합니다. */
    private View withButtons(View form, View buttonRow) {
        LinearLayout column = new LinearLayout(requireContext());
        column.setOrientation(LinearLayout.VERTICAL);
        if (form instanceof ScrollView && ((ScrollView) form).getChildCount() == 1) {
            ScrollView scroll = (ScrollView) form;
            View content = scroll.getChildAt(0);
            scroll.removeView(content);
            column.addView(content);
            column.addView(buttonRow);
            scroll.addView(column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            return scroll;
        }
        column.addView(form);
        column.addView(buttonRow);
        return column;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (cannotOpen) dismissAllowingStateLoss();
    }

    /** 폼 안의 다른 버튼에서 [저장]과 똑같이 저장하고 싶을 때 (예: 저장하고 리포트 만들기). */
    protected boolean save() {
        return buttons != null && trySave(buttons.save);
    }

    /** 검사를 통과해 저장을 시작했으면 true. */
    private boolean trySave(Button save) {
        errorView().setText("");
        SaveAction action;
        try {
            action = readForm();
        } catch (IllegalArgumentException e) {
            errorView().setText(e.getMessage());
            return false;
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
        return true;
    }

    protected static Bundle args(String key, @Nullable String value) {
        Bundle bundle = new Bundle();
        bundle.putString(key, value);
        return bundle;
    }
}
