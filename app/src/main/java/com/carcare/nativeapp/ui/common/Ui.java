package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 여러 화면에서 반복되는 View 처리 모음. */
public final class Ui {
    private Ui() {}

    public static void visible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** 내용이 비어 있으면 숨깁니다. */
    public static void textOrHide(TextView view, String text) {
        view.setText(text);
        visible(view, text != null && !text.isEmpty());
    }

    /** 앞뒤 공백을 뺀 입력값. */
    public static String text(EditText field) {
        return field.getText().toString().trim();
    }

    public static void setOptions(Spinner spinner, String[] labels, int selected) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(spinner.getContext(),
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
    }

    public static void onSelected(Spinner spinner, IntConsumer listener) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                listener.accept(position);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    public static void onTextChanged(EditText field, Consumer<String> listener) {
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                listener.accept(s.toString());
            }

            @Override public void afterTextChanged(Editable s) {}
        });
    }

    /** anchor 아래에 선택지 목록을 띄웁니다. 같은 항목을 다시 눌러도 onPick이 호출됩니다. */
    public static void showMenu(View anchor, String[] labels, IntConsumer onPick) {
        androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(anchor.getContext(), anchor);
        for (int i = 0; i < labels.length; i++) menu.getMenu().add(0, i, i, labels[i]);
        menu.setOnMenuItemClickListener(item -> {
            onPick.accept(item.getItemId());
            return true;
        });
        menu.show();
    }

    public static void confirm(Context context, String title, String message, String positive, Runnable onConfirm) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("취소", null)
                .setPositiveButton(positive, (dialog, which) -> onConfirm.run())
                .show();
    }

    public static void showError(Context context, String message) {
        new MaterialAlertDialogBuilder(context)
                .setTitle("저장 내용을 확인해 주세요")
                .setMessage(message)
                .setPositiveButton("확인", null)
                .show();
    }
}
