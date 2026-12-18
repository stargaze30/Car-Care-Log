package com.carcare.nativeapp.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.ReplacementSpan;
import android.text.style.StyleSpan;
import android.util.AttributeSet;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;

/**
 * 입력칸 제목. 글자 끝의 " · 필수" / " · 선택"을 작은 표시로 바꿔 그립니다.
 *
 * <p>XML이나 코드에서는 그냥 {@code "비용 (원) · 필수"}처럼 쓰면 되고, 화면에는
 * "비용 (원)" 뒤에 작은 빨간 "필수"(또는 작은 회색 "선택")가 붙어 보입니다.
 * {@link #setFromReceipt(boolean)}로 영수증에서 채운 칸이면 회색 바탕의 "영수증" 표시를 더 붙입니다.
 */
public class FieldLabel extends AppCompatTextView {
    private static final String REQUIRED = " · 필수";
    private static final String OPTIONAL = " · 선택";

    // 부모 생성자가 XML 글자로 setText를 먼저 부르므로 초기값을 주지 않습니다 (주면 덮어써짐)
    private CharSequence raw;
    private boolean fromReceipt;

    public FieldLabel(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        raw = text;
        super.setText(decorate(getContext(), text, fromReceipt), BufferType.SPANNABLE);
    }

    public boolean isFromReceipt() {
        return fromReceipt;
    }

    /** 영수증에서 읽어 채운 칸이면 true: 제목 뒤에 "영수증" 표시. */
    public void setFromReceipt(boolean value) {
        if (fromReceipt == value) return;
        fromReceipt = value;
        setText(raw);
    }

    private static CharSequence decorate(Context context, CharSequence text, boolean fromReceipt) {
        if (text == null) return null;
        String value = text.toString();
        boolean required = value.endsWith(REQUIRED);
        boolean optional = value.endsWith(OPTIONAL);
        SpannableStringBuilder result;
        if (!required && !optional) {
            result = new SpannableStringBuilder(text);
        } else {
            String name = value.substring(0, value.length() - REQUIRED.length());
            result = new SpannableStringBuilder(name).append("  ");
            int start = result.length();
            result.append(required ? "필수" : "선택");
            int end = result.length();
            int color = ContextCompat.getColor(context, required ? R.color.required : R.color.muted);
            result.setSpan(new RelativeSizeSpan(0.8f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            result.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (required) result.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (fromReceipt) {
            result.append("  ");
            int start = result.length();
            result.append("영수증");
            result.setSpan(new TagSpan(ContextCompat.getColor(context, R.color.chip_neutral),
                            ContextCompat.getColor(context, R.color.muted), context.getResources().getDisplayMetrics().density),
                    start, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }

    /** 작은 회색 바탕 표시 (둥근 사각형 + 작은 글자). */
    private static final class TagSpan extends ReplacementSpan {
        private static final float SCALE = 0.78f;
        private final int background;
        private final int textColor;
        private final float padding;
        private final float radius;

        TagSpan(int background, int textColor, float density) {
            this.background = background;
            this.textColor = textColor;
            this.padding = 5 * density;
            this.radius = 4 * density;
        }

        private Paint small(Paint paint) {
            Paint p = new Paint(paint);
            p.setTextSize(paint.getTextSize() * SCALE);
            p.setTypeface(Typeface.DEFAULT);
            p.setFakeBoldText(false);
            return p;
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            return Math.round(small(paint).measureText(text, start, end) + 2 * padding);
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y,
                         int bottom, @NonNull Paint paint) {
            Paint p = small(paint);
            Paint.FontMetrics m = p.getFontMetrics();
            float width = p.measureText(text, start, end) + 2 * padding;
            p.setColor(background);
            canvas.drawRoundRect(new RectF(x, y + m.ascent - padding / 3, x + width, y + m.descent + padding / 3), radius, radius, p);
            p.setColor(textColor);
            canvas.drawText(text, start, end, x + padding, y, p);
        }
    }
}
