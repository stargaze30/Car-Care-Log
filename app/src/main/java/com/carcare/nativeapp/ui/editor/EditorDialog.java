package com.carcare.nativeapp.ui.editor;

import android.app.Dialog;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.databinding.EditorSheetBinding;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Ui;
import java.util.function.Consumer;

/**
 * 입력창 공통 틀 (editor_sheet.xml): 위쪽만 조금 비우고 양옆·아래를 꽉 채운 창이 아래에서 올라옵니다.
 * [제목 ······ 삭제 X] / 입력 칸(스크롤) / [취소] [저장]. 저장 버튼은 스크롤과 상관없이 항상 아래에 보입니다.
 * (2026-12 사용자 피드백: 가운데 작은 창은 칸이 좁고 저장하려면 끝까지 스크롤해야 해서 불편함)
 *
 * <p>저장을 누르면 {@link #readForm()}이 입력값을 검사합니다. 잘못된 값이면 IllegalArgumentException의
 * 메시지가 폼 아래에 빨갛게 보이고(그 위치로 스크롤) 창은 닫히지 않습니다. 저장이 끝나면 창이 닫힙니다.
 * DialogFragment라서 화면을 회전해도 입력 중인 내용이 유지됩니다.
 */
public abstract class EditorDialog extends DialogFragment {
    protected GarageViewModel viewModel;
    /** 창을 열 때의 데이터. */
    protected GarageSnapshot garage;
    private boolean cannotOpen;
    private EditorSheetBinding sheet;

    /** 검사를 통과한 입력값을 실제로 저장하는 동작. */
    protected interface SaveAction {
        void start(Runnable onSaved, Consumer<String> onError);
    }

    /** arguments를 읽고 수정할 대상을 찾습니다. 대상이 사라졌으면 false(창을 열지 않음). */
    protected abstract boolean load(@NonNull Bundle args);

    protected abstract String title();

    /** 입력 폼을 만들고 기존 값을 채웁니다. ScrollView가 아니면 ScrollView로 감쌉니다. */
    protected abstract View createForm(LayoutInflater inflater);

    /** 오류 메시지를 보여줄 TextView. */
    protected abstract TextView errorView();

    /** 입력값을 읽어 검사하고 저장 동작을 돌려줍니다. 잘못된 값이면 IllegalArgumentException. */
    protected abstract SaveAction readForm();

    /** 수정 창에서 삭제(휴지통)를 누르면 할 일. null이면 삭제 버튼을 숨깁니다. */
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
        AppCompatDialog dialog = new AppCompatDialog(requireContext(), R.style.EditorSheet);
        if (garage == null || !load(requireArguments())) {
            cannotOpen = true;
            return dialog;
        }

        // 테마(EditorSheet)를 입힌 inflater로 만들어야 버튼·입력 칸 모양이 앱과 같습니다
        LayoutInflater inflater = LayoutInflater.from(dialog.getContext());
        sheet = EditorSheetBinding.inflate(inflater);
        sheet.title.setText(title());
        sheet.formHost.addView(scrollable(createForm(inflater)),
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sheet.close.setOnClickListener(v -> dismiss());
        sheet.cancel.setOnClickListener(v -> dismiss());
        sheet.save.setOnClickListener(v -> trySave(sheet.save));
        Runnable delete = deleteAction();
        Ui.visible(sheet.delete, delete != null);
        if (delete != null) {
            sheet.delete.setOnClickListener(v -> {
                dismiss();
                delete.run();
            });
        }
        dialog.setContentView(sheet.getRoot());
        fillScreen(dialog);
        return dialog;
    }

    /** 폼이 ScrollView가 아니면 감싸서, 칸이 많아도 스크롤되게 합니다. */
    private View scrollable(View form) {
        if (form instanceof ScrollView) return form;
        ScrollView scroll = new ScrollView(requireContext());
        scroll.addView(form, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    /**
     * 창을 화면 전체 크기로 펴고, 위쪽은 상태바 + sheet_top_gap만큼 비워 뒤 화면이 살짝 보이게 합니다.
     * 키보드가 올라오면 아래 여백을 키보드 높이만큼 줘서 [저장]과 입력 칸이 키보드 위에 남게 합니다.
     */
    private void fillScreen(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.4f);
        WindowCompat.setDecorFitsSystemWindows(window, false);
        int gap = getResources().getDimensionPixelSize(R.dimen.sheet_top_gap);
        ViewCompat.setOnApplyWindowInsetsListener(sheet.getRoot(), (root, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) sheet.sheet.getLayoutParams();
            lp.topMargin = bars.top + gap;
            sheet.sheet.setLayoutParams(lp);
            // 바탕은 내비게이션 바 밑까지 칠하고, 내용만 그 위로
            sheet.sheet.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (cannotOpen) dismissAllowingStateLoss();
    }

    /** 폼 안의 다른 버튼에서 [저장]과 똑같이 저장하고 싶을 때 (예: 저장하고 리포트 만들기). */
    protected boolean save() {
        return sheet != null && trySave(sheet.save);
    }

    /** 검사를 통과해 저장을 시작했으면 true. */
    private boolean trySave(Button save) {
        errorView().setText("");
        SaveAction action;
        try {
            action = readForm();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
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
            showError(message);
        });
        return true;
    }

    /** 오류 글은 폼 맨 아래에 있으므로, 보이도록 그 위치까지 스크롤합니다. */
    private void showError(String message) {
        TextView error = errorView();
        error.setText(message);
        error.post(() -> error.requestRectangleOnScreen(new Rect(0, 0, error.getWidth(), error.getHeight())));
    }

    protected static Bundle args(String key, @Nullable String value) {
        Bundle bundle = new Bundle();
        bundle.putString(key, value);
        return bundle;
    }
}
