package com.carcare.nativeapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.carcare.nativeapp.domain.MaintenanceItems;
import com.carcare.nativeapp.domain.ReceiptParser;
import com.carcare.nativeapp.ui.attach.ReceiptReader;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognizer;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * 영수증 글자 인식 전체 흐름: 영수증 그림을 그려서 ML Kit(한국어)로 읽고 ReceiptParser로 칸을 고릅니다.
 * 실제 사진보다 깨끗한 그림이라 "규칙이 ML Kit 결과 모양과 맞는지" 확인하는 용도입니다.
 */
@RunWith(AndroidJUnit4.class)
public class ReceiptOcrTest {

    /** 흰 바탕에 검은 글씨로 그린 가상의 정비 영수증. 오른쪽 금액은 따로 그려 실제 영수증처럼 두 덩어리가 됨. */
    private static Bitmap receipt() {
        return receipt(0);
    }

    /**
     * @param tilt 휴대폰을 비스듬히 들고 찍은 것처럼 기울이는 각도(도). 기울면 왼쪽 "합계"와 오른쪽 금액의 높이가 달라짐.
     */
    private static Bitmap receipt(float tilt) {
        String[][] rows = {
                {"한빛모터스 정비", ""},
                {"사업자번호 123-45-67890", ""},
                {"일시 2026-12-10 14:32", ""},
                {"주행거리 45,820 km", ""},
                {"엔진오일 교환 5W-30 API SP 4.5L", "68,000"},
                {"와이퍼 블레이드", "25,000"},
                {"부가세", "8,454"},
                {"합계", "93,000"},
        };
        Bitmap bitmap = Bitmap.createBitmap(1000, 90 + rows.length * 90 + 160, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(0, 80);
        canvas.rotate(tilt, 500, bitmap.getHeight() / 2f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(42);
        for (int i = 0; i < rows.length; i++) {
            float y = 90 + i * 90;
            canvas.drawText(rows[i][0], 40, y, paint);
            if (!rows[i][1].isEmpty()) canvas.drawText(rows[i][1], 780, y, paint);
        }
        return bitmap;
    }

    @Test
    public void readsReceiptImage_andFillsFields() throws Exception {
        readsAndFills(0);
    }

    /** 기울어진 사진에서도 "합계"와 그 줄 금액을 한 줄로 이어 붙여야 엉뚱한 금액을 고르지 않음. */
    @Test
    public void tiltedReceipt_stillPairsTotalWithItsAmount() throws Exception {
        readsAndFills(4);
        readsAndFills(-4);
        readsAndFills(8);
        readsAndFills(-8);
    }

    private void readsAndFills(float tilt) throws Exception {
        TextRecognizer recognizer = ReceiptReader.recognizer();
        try {
            Text text = Tasks.await(ReceiptReader.recognize(recognizer, receipt(tilt)), 30, TimeUnit.SECONDS);
            List<String> lines = ReceiptReader.lines(text);
            assertTrue("읽은 줄: " + lines, lines.size() >= 6);

            List<String> items = Arrays.asList(MaintenanceItems.ENGINE_OIL, "와이퍼", "브레이크패드", MaintenanceItems.OTHER);
            ReceiptParser.Result r = ReceiptParser.parse(lines, items, LocalDate.parse("2026-12-14"));
            assertEquals(lines.toString(), "2026-12-10", r.date);
            assertEquals(lines.toString(), 93_000, r.cost);
            assertEquals(lines.toString(), "한빛모터스 정비", r.shop);
            assertEquals(lines.toString(), Arrays.asList(MaintenanceItems.ENGINE_OIL, "와이퍼"), r.items);
            assertEquals(lines.toString(), "5W-30", r.oilViscosity);
            assertEquals(lines.toString(), 45_820, r.odometerKm, 0);
        } finally {
            recognizer.close();
        }
    }
}
