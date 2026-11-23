package com.carcare.nativeapp.ui.stats.chart;

import static org.junit.Assert.assertEquals;

import com.carcare.nativeapp.ui.common.Format;
import org.junit.Test;

public class ChartMathTest {

    @Test
    public void niceStep_roundsUpToReadableNumbers() {
        assertEquals(1, ChartMath.niceStep(0.8), 0);
        assertEquals(2, ChartMath.niceStep(1.3), 0);
        assertEquals(2.5, ChartMath.niceStep(2.2), 0);
        assertEquals(50_000, ChartMath.niceStep(41_000), 0);
        assertEquals(100_000, ChartMath.niceStep(76_000), 0);
        assertEquals(1, ChartMath.niceStep(0), 0); // 데이터가 0이어도 축이 깨지지 않음
    }

    @Test
    public void zeroBased_coversMaxWithRoundTicks() {
        ChartMath.Axis axis = ChartMath.zeroBased(260_000, 4);
        assertEquals(0, axis.low, 0);
        assertEquals(100_000, axis.step, 0);
        assertEquals(300_000, axis.high, 0);
        assertEquals(4, axis.tickCount());

        ChartMath.Axis allZero = ChartMath.zeroBased(0, 4);
        assertEquals(1, allZero.high, 0);
    }

    @Test
    public void fitted_wrapsMinAndMax_evenForSingleValue() {
        ChartMath.Axis axis = ChartMath.fitted(9.6, 12.3, 4);
        assertEquals(true, axis.low <= 9.6 && axis.high >= 12.3);
        ChartMath.Axis flat = ChartMath.fitted(10, 10, 4);
        assertEquals(true, flat.low < 10 && flat.high > 10);
    }

    @Test
    public void shortMoney_forAxisLabels() {
        assertEquals("0", Format.shortMoney(0));
        assertEquals("5,000", Format.shortMoney(5_000));
        assertEquals("2.5만", Format.shortMoney(25_000));
        assertEquals("30만", Format.shortMoney(300_000));
        assertEquals("1.2억", Format.shortMoney(120_000_000));
    }
}
