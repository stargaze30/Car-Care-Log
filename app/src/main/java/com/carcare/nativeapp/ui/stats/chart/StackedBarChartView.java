package com.carcare.nativeapp.ui.stats.chart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

/**
 * 누적 막대그래프 (예: 월별 지출 = 주유 + 정비 + 튜닝). 막대를 누르면 선택되고 리스너가 호출됩니다.
 *
 * <p>모양 규칙: 얇은 막대, 맨 위 끝만 4dp 둥글게, 구간 사이 2dp 틈, 흐린 격자, 선택 안 된 막대는 흐리게.
 */
public class StackedBarChartView extends View {

    /** 막대 하나. values의 순서는 계열(색) 순서와 같습니다. */
    public static final class Bar {
        public final String label;
        public final long[] values;

        public Bar(String label, long... values) {
            this.label = label;
            this.values = values;
        }

        long total() {
            long sum = 0;
            for (long v : values) sum += v;
            return sum;
        }
    }

    public interface OnBarSelectedListener {
        void onBarSelected(int index);
    }

    private static final int UNSELECTED_ALPHA = 90;

    private final float dp;
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF plot = new RectF();
    private final RectF rect = new RectF();

    private List<Bar> bars = new ArrayList<>();
    private int[] colors = new int[0];
    private int selected = -1;
    private LongFunction<String> axisFormat = Long::toString;
    @Nullable private OnBarSelectedListener listener;
    private final int textColor;
    private final int strongTextColor;

    public StackedBarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        textColor = ContextCompat.getColor(context, R.color.muted);
        strongTextColor = ContextCompat.getColor(context, R.color.ink);
        gridPaint.setColor(ContextCompat.getColor(context, R.color.divider));
        gridPaint.setStrokeWidth(Math.max(1, dp));
        labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11, getResources().getDisplayMetrics()));
        labelPaint.setColor(textColor);
        setClickable(true);
    }

    /**
     * @param colors   계열별 색 (values 순서)
     * @param selected 처음에 선택할 막대 위치, 없으면 -1
     */
    public void setData(List<Bar> bars, int[] colors, int selected, LongFunction<String> axisFormat) {
        this.bars = bars;
        this.colors = colors;
        this.selected = selected;
        this.axisFormat = axisFormat;
        invalidate();
    }

    public void setOnBarSelectedListener(@Nullable OnBarSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = resolveSize(Math.round(200 * dp), heightSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;

        long max = 0;
        for (Bar bar : bars) max = Math.max(max, bar.total());
        ChartMath.Axis axis = ChartMath.zeroBased(max, 4);

        // 왼쪽 눈금 글자 폭만큼 그림 영역을 비웁니다.
        float labelWidth = 0;
        for (int i = 0; i < axis.tickCount(); i++) {
            labelWidth = Math.max(labelWidth, labelPaint.measureText(axisFormat.apply((long) axis.tick(i))));
        }
        Paint.FontMetrics font = labelPaint.getFontMetrics();
        float textHeight = font.descent - font.ascent;
        plot.set(labelWidth + 8 * dp, textHeight / 2 + 4 * dp, getWidth() - 4 * dp, getHeight() - textHeight - 8 * dp);

        drawGrid(canvas, axis, textHeight);
        drawBars(canvas, axis);
        drawXLabels(canvas, font);
    }

    private void drawGrid(Canvas canvas, ChartMath.Axis axis, float textHeight) {
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        labelPaint.setColor(textColor);
        labelPaint.setTypeface(Typeface.DEFAULT);
        for (int i = 0; i < axis.tickCount(); i++) {
            float y = plot.bottom - axis.fraction(axis.tick(i)) * plot.height();
            canvas.drawLine(plot.left, y, plot.right, y, gridPaint);
            canvas.drawText(axisFormat.apply((long) axis.tick(i)), plot.left - 6 * dp, y + textHeight / 3, labelPaint);
        }
    }

    private void drawBars(Canvas canvas, ChartMath.Axis axis) {
        float slot = plot.width() / bars.size();
        float barWidth = Math.min(28 * dp, slot * 0.6f);
        float gap = 2 * dp;
        float corner = 4 * dp;

        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            float centerX = plot.left + slot * (i + 0.5f);
            int topSegment = -1;
            for (int s = 0; s < bar.values.length; s++) if (bar.values[s] > 0) topSegment = s;

            float y = plot.bottom;
            for (int s = 0; s < bar.values.length; s++) {
                if (bar.values[s] <= 0) continue;
                float height = axis.fraction(bar.values[s]) * plot.height();
                float top = y - height;
                barPaint.setColor(colors[s % colors.length]);
                barPaint.setAlpha(selected < 0 || selected == i ? 255 : UNSELECTED_ALPHA);
                if (s == topSegment) {
                    // 맨 위 구간: 윗모서리만 둥글게
                    float r = Math.min(corner, height / 2);
                    rect.set(centerX - barWidth / 2, top, centerX + barWidth / 2, y);
                    path.reset();
                    path.addRoundRect(rect, new float[]{r, r, r, r, 0, 0, 0, 0}, Path.Direction.CW);
                    canvas.drawPath(path, barPaint);
                } else {
                    // 아래 구간: 위쪽에 2dp 틈을 남겨 구간을 구분
                    float segmentTop = Math.min(top + gap, y);
                    canvas.drawRect(centerX - barWidth / 2, segmentTop, centerX + barWidth / 2, y, barPaint);
                }
                y = top;
            }
        }
    }

    /** 글자가 겹치지 않을 만큼 건너뛰며 아래 이름을 그립니다. 선택된 막대 이름은 진하게. */
    private void drawXLabels(Canvas canvas, Paint.FontMetrics font) {
        float slot = plot.width() / bars.size();
        float widest = 0;
        for (Bar bar : bars) widest = Math.max(widest, labelPaint.measureText(bar.label));
        int every = Math.max(1, (int) Math.ceil((widest + 6 * dp) / slot));
        float baseline = plot.bottom + 6 * dp - font.ascent;

        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < bars.size(); i++) {
            boolean isSelected = i == selected;
            if (!isSelected && (bars.size() - 1 - i) % every != 0) continue; // 최근 달 기준으로 건너뜀
            labelPaint.setColor(isSelected ? strongTextColor : textColor);
            labelPaint.setTypeface(isSelected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            canvas.drawText(bars.get(i).label, plot.left + slot * (i + 0.5f), baseline, labelPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (bars.isEmpty()) return false;
        if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (event.getAction() == MotionEvent.ACTION_UP) {
            // 막대보다 넓은 칸 전체를 누를 수 있게 합니다.
            float slot = plot.width() / bars.size();
            int index = (int) ((event.getX() - plot.left) / slot);
            select(Math.max(0, Math.min(bars.size() - 1, index)));
            performClick();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    public void select(int index) {
        selected = index;
        invalidate();
        if (listener != null) listener.onBarSelected(index);
    }
}
