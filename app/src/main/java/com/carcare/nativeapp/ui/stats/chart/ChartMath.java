package com.carcare.nativeapp.ui.stats.chart;

/** 그래프 눈금 계산. Android에 의존하지 않아 JVM 단위 테스트가 가능합니다. */
public final class ChartMath {
    private ChartMath() {}

    /** 사람이 읽기 좋은 눈금 간격: 1, 2, 2.5, 5 × 10^n 중 raw 이상인 가장 작은 값. */
    public static double niceStep(double raw) {
        if (!(raw > 0)) return 1;
        double magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
        double fraction = raw / magnitude;
        double nice;
        if (fraction <= 1) nice = 1;
        else if (fraction <= 2) nice = 2;
        else if (fraction <= 2.5) nice = 2.5;
        else if (fraction <= 5) nice = 5;
        else nice = 10;
        return nice * magnitude;
    }

    /** 축 범위 [low, high]와 눈금 간격. */
    public static final class Axis {
        public final double low;
        public final double high;
        public final double step;

        Axis(double low, double high, double step) {
            this.low = low;
            this.high = high;
            this.step = step;
        }

        public int tickCount() {
            return (int) Math.round((high - low) / step) + 1;
        }

        public double tick(int i) {
            return low + step * i;
        }

        /** value가 축에서 차지하는 비율 0~1 (아래가 0). */
        public float fraction(double value) {
            return (float) ((value - low) / (high - low));
        }
    }

    /** 0부터 시작하는 축 (막대그래프). 약 targetTicks칸으로 나눕니다. */
    public static Axis zeroBased(double max, int targetTicks) {
        double step = niceStep(max / targetTicks);
        double high = Math.max(step, Math.ceil(max / step) * step);
        return new Axis(0, high, step);
    }

    /** 값 범위에 맞춘 축 (꺾은선그래프). 위아래로 약간 여유를 둡니다. */
    public static Axis fitted(double min, double max, int targetTicks) {
        if (max - min < 1e-9) {
            min -= 1;
            max += 1;
        }
        double step = niceStep((max - min) / targetTicks);
        double low = Math.floor(min / step) * step;
        double high = Math.ceil(max / step) * step;
        if (high - low < step) high = low + step;
        return new Axis(low, high, step);
    }
}
