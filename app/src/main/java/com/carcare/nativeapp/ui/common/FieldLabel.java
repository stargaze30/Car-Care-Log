package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.AttributeSet;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;

/**
 * 입력칸 제목. 글자 끝의 " · 필수" / " · 선택"을 작은 표시로 바꿔 그립니다.
 *
 * <p>XML이나 코드에서는 그냥 {@code "비용 (원) · 필수"}처럼 쓰면 되고, 화면에는
 * "비용 (원)" 뒤에 작은 빨간 "필수"(또는 작은 회색 "선택")가 붙어 보입니다.
 */
public class FieldLabel extends AppCompatTextView {
    private static final String REQUIRED = " · 필수";
    private static final String OPTIONAL = " · 선택";

    public FieldLabel(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(decorate(getContext(), text), BufferType.SPANNABLE);
    }

    private static CharSequence decorate(Context context, CharSequence text) {
        if (text == null) return null;
        String value = text.toString();
        boolean required = value.endsWith(REQUIRED);
        boolean optional = value.endsWith(OPTIONAL);
        if (!required && !optional) return text;

        String name = value.substring(0, value.length() - REQUIRED.length());
        SpannableStringBuilder result = new SpannableStringBuilder(name).append("  ");
        int start = result.length();
        result.append(required ? "필수" : "선택");
        int end = result.length();
        int color = ContextCompat.getColor(context, required ? R.color.required : R.color.muted);
        result.setSpan(new RelativeSizeSpan(0.8f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        result.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (required) result.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }
}
