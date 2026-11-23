package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.carcare.nativeapp.domain.MaintenanceItems;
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

    /** 정비 항목 자동완성. 칸을 누르면 전체 목록이 펼쳐집니다. */
    public static void showMaintenanceSuggestions(AutoCompleteTextView field) {
        field.setAdapter(new ArrayAdapter<>(field.getContext(),
                android.R.layout.simple_dropdown_item_1line, MaintenanceItems.NAMES));
        field.setThreshold(0);
        field.setOnClickListener(v -> field.showDropDown());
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
