package com.carcare.nativeapp.ui.common;

import android.widget.EditText;
import androidx.fragment.app.FragmentManager;
import com.google.android.material.datepicker.MaterialDatePicker;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * 날짜 칸을 누르면 달력(MaterialDatePicker)이 열리게 합니다. 고른 날짜는 YYYY-MM-DD로 들어갑니다.
 * 달력의 연필 아이콘을 누르면 키보드로 입력할 수도 있습니다.
 */
public final class DateFields {
    private DateFields() {}

    private static final String PICKER_TAG = "date-picker";

    /**
     * @param fragments 달력을 띄울 FragmentManager. DialogFragment 안에서는 getChildFragmentManager().
     */
    public static void attach(EditText field, FragmentManager fragments, String title) {
        // 키보드 대신 달력으로만 입력
        field.setFocusable(false);
        field.setCursorVisible(false);
        field.setOnClickListener(v -> open(field, fragments, title));
    }

    private static void open(EditText field, FragmentManager fragments, String title) {
        if (fragments.isStateSaved() || fragments.findFragmentByTag(PICKER_TAG) != null) return;
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(title)
                .setPositiveButtonText("확인")
                .setNegativeButtonText("취소")
                .setSelection(toPickerMillis(parseOrToday(field.getText().toString())))
                .build();
        picker.addOnPositiveButtonClickListener(millis -> field.setText(fromPickerMillis(millis).toString()));
        picker.show(fragments, PICKER_TAG);
    }

    private static LocalDate parseOrToday(String text) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return LocalDate.now();
        }
    }

    // MaterialDatePicker는 날짜를 "UTC 자정의 밀리초"로 주고받습니다.
    private static long toPickerMillis(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    private static LocalDate fromPickerMillis(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate();
    }
}
