package com.carcare.nativeapp.ui.stats.chart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.R;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * 꺾은선그래프 (예: 연비 추이). 점은 순서대로 같은 간격으로 놓입니다.
 * 평균선(점선)을 함께 그릴 수 있고, 누르면 가장 가까운 점이 선택됩니다.
 *
 * <p>모양 규칙: 2dp 선, 8dp 점(바탕색 테두리), 흐린 격자, 선택한 점에 세로 안내선.
 */
public class LineChartView extends View {

    public static final class Point {
        public final String label;
        public final double value;

        public Point(String label, double value) {
            this.label = label;
            this.value = value;
        }
    }

    public interface OnPointSelectedListener {
        void onPointSelected(int index);
    }

    /** 점이 이보다 많으면 선택한 점만 표시해 선이 답답하지 않게 합니다. */
    private static final int MAX_MARKERS = 24;

    private final float dp;
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint averagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF plot = new RectF();

    private List<Point> points = new ArrayList<>();
    @Nullable private Double average;
    private int selected = -1;
    private DoubleFunction<String> axisFormat = Double::toString;
    @Nullable private OnPointSelectedListener listener;

    public LineChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        int muted = ContextCompat.getColor(context, R.color.muted);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2 * dp);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setColor(ContextCompat.getColor(context, R.color.surface));
        gridPaint.setColor(ContextCompat.getColor(context, R.color.divider));
        gridPaint.setStrokeWidth(Math.max(1, dp));
        guidePaint.setColor(muted);
        guidePaint.setStrokeWidth(dp);
        averagePaint.setColor(muted);
        averagePaint.setStyle(Paint.Style.STROKE);
        averagePaint.setStrokeWidth(1.5f * dp);
        averagePaint.setPathEffect(new DashPathEffect(new float[]{6 * dp, 4 * dp}, 0));
        labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11, getResources().getDisplayMetrics()));
        labelPaint.setColor(muted);
        setClickable(true);
    }

    /**
     * @param color   선 색
     * @param average 평균선 값, 없으면 null
     */
    public void setData(List<Point> points, int color, @Nullable Double average, int selected,
                        DoubleFunction<String> axisFormat) {
        this.points = points;
        this.average = average;
        this.selected = selected;
        this.axisFormat = axisFormat;
        linePaint.setColor(color);
        markerPaint.setColor(color);
        invalidate();
    }

    public void setOnPointSelectedListener(@Nullable OnPointSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(Math.round(180 * dp), heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty()) return;

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Point p : points) {
            min = Math.min(min, p.value);
            max = Math.max(max, p.value);
        }
        ChartMath.Axis axis = ChartMath.fitted(min, max, 4);

        float labelWidth = 0;
        for (int i = 0; i < axis.tickCount(); i++) {
            labelWidth = Math.max(labelWidth, labelPaint.measureText(axisFormat.apply(axis.tick(i))));
        }
        Paint.FontMetrics font = labelPaint.getFontMetrics();
        float textHeight = font.descent - font.ascent;
        float inset = 6 * dp; // 맨 끝 점이 잘리지 않게
        plot.set(labelWidth + 8 * dp + inset, textHeight / 2 + 4 * dp, getWidth() - inset, getHeight() - textHeight - 8 * dp);

        // 격자와 왼쪽 눈금
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i < axis.tickCount(); i++) {
            float y = yOf(axis, axis.tick(i));
            canvas.drawLine(plot.left - inset, y, plot.right, y, gridPaint);
            canvas.drawText(axisFormat.apply(axis.tick(i)), plot.left - inset - 6 * dp, y + textHeight / 3, labelPaint);
        }

        // 평균선 (점선). 값은 선·점과 겹치지 않게 그래프 밖 설명 글자에 적습니다(StatsFragment).
        if (average != null) {
            float y = yOf(axis, average);
            path.reset();
            path.moveTo(plot.left - inset, y);
            path.lineTo(plot.right + inset, y);
            canvas.drawPath(path, averagePaint);
        }

        // 선택한 점의 세로 안내선
        if (selected >= 0 && selected < points.size()) {
            float x = xOf(selected);
            canvas.drawLine(x, plot.top, x, plot.bottom, guidePaint);
        }

        // 선
        path.reset();
        for (int i = 0; i < points.size(); i++) {
            float x = xOf(i);
            float y = yOf(axis, points.get(i).value);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        canvas.drawPath(path, linePaint);

        // 점 (바탕색 테두리로 선과 구분)
        for (int i = 0; i < points.size(); i++) {
            boolean isSelected = i == selected;
            if (!isSelected && points.size() > MAX_MARKERS) continue;
            float radius = (isSelected ? 5 : 4) * dp;
            float x = xOf(i);
            float y = yOf(axis, points.get(i).value);
            canvas.drawCircle(x, y, radius + 2 * dp, ringPaint);
            canvas.drawCircle(x, y, radius, markerPaint);
        }

        // 아래: 첫 점과 마지막 점 이름
        float baseline = plot.bottom + 6 * dp - font.ascent;
        labelPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(points.get(0).label, plot.left - inset, baseline, labelPaint);
        if (points.size() > 1) {
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(points.get(points.size() - 1).label, plot.right + inset, baseline, labelPaint);
        }
    }

    private float xOf(int index) {
        if (points.size() == 1) return plot.centerX();
        return plot.left + plot.width() * index / (points.size() - 1);
    }

    private float yOf(ChartMath.Axis axis, double value) {
        return plot.bottom - axis.fraction(value) * plot.height();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (points.isEmpty()) return false;
        if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (event.getAction() == MotionEvent.ACTION_UP) {
            int nearest = 0;
            float best = Float.MAX_VALUE;
            for (int i = 0; i < points.size(); i++) {
                float distance = Math.abs(xOf(i) - event.getX());
                if (distance < best) {
                    best = distance;
                    nearest = i;
                }
            }
            select(nearest);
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
        if (listener != null) listener.onPointSelected(index);
    }
}
