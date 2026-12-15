package com.carcare.nativeapp.ui.attach;

import android.graphics.Bitmap;
import android.graphics.Rect;
import androidx.annotation.NonNull;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 영수증 사진 → 글자 줄 (Google ML Kit 한국어 글자 인식, 휴대폰 안에서 처리·인터넷 불필요).
 * 읽은 줄에서 칸을 고르는 일은 domain/ReceiptParser가 합니다.
 *
 * <p>영수증은 "합계 ········ 105,000"처럼 한 줄이 왼쪽·오른쪽 두 덩어리로 읽히는 경우가 많아,
 * 높이가 같은 덩어리들을 한 줄로 이어 붙여서 돌려줍니다.
 * 사진이 비스듬하면 오른쪽 금액이 왼쪽 글자보다 위·아래로 밀리므로, 글자들의 기울기(ML Kit의 줄 각도)만큼
 * 높이를 바로잡은 뒤 비교합니다. 이걸 안 하면 "합계"와 그 금액이 다른 줄로 갈라져 엉뚱한 금액을 고르게 됩니다.
 */
public final class ReceiptReader {
    private ReceiptReader() {}

    /** 사진 파일을 읽습니다. 결과는 메인 스레드에서 옵니다. */
    public static void read(File photo, Consumer<List<String>> onLines, Consumer<String> onError) {
        Bitmap bitmap = Photos.load(photo, 2048); // 방향(EXIF)까지 바로 세운 사진
        if (bitmap == null) {
            onError.accept("영수증 사진을 읽지 못했어요.");
            return;
        }
        TextRecognizer recognizer = recognizer();
        recognize(recognizer, bitmap)
                .addOnSuccessListener(text -> onLines.accept(lines(text)))
                .addOnFailureListener(e -> onError.accept("영수증 글자를 읽지 못했어요."))
                .addOnCompleteListener(task -> recognizer.close());
    }

    public static TextRecognizer recognizer() {
        return TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
    }

    public static Task<Text> recognize(TextRecognizer recognizer, Bitmap bitmap) {
        return recognizer.process(InputImage.fromBitmap(bitmap, 0));
    }

    /** ML Kit 결과 → 위에서 아래로, 같은 높이는 왼쪽부터 이어 붙인 줄. */
    public static List<String> lines(@NonNull Text text) {
        List<Text.Line> all = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                if (line.getBoundingBox() != null) all.add(line);
            }
        }
        double slope = Math.tan(Math.toRadians(medianAngle(all)));
        all.sort((a, b) -> Double.compare(levelY(a, slope), levelY(b, slope)));

        List<List<Text.Line>> rows = new ArrayList<>();
        for (Text.Line line : all) {
            List<Text.Line> last = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (last != null && sameRow(last.get(0), line, slope)) last.add(line);
            else {
                List<Text.Line> row = new ArrayList<>();
                row.add(line);
                rows.add(row);
            }
        }
        List<String> result = new ArrayList<>();
        for (List<Text.Line> row : rows) {
            row.sort((a, b) -> Integer.compare(a.getBoundingBox().left, b.getBoundingBox().left));
            StringBuilder joined = new StringBuilder();
            for (Text.Line line : row) {
                if (joined.length() > 0) joined.append("  ");
                joined.append(line.getText());
            }
            result.add(joined.toString());
        }
        return result;
    }

    /** 기울기를 바로잡은 세로 가운데가 글자 높이의 절반 안쪽이면 같은 줄. */
    private static boolean sameRow(Text.Line a, Text.Line b, double slope) {
        int height = Math.max(1, Math.min(textHeight(a), textHeight(b)));
        return Math.abs(levelY(a, slope) - levelY(b, slope)) < height / 2.0;
    }

    /** 사진 왼쪽 끝(x = 0)으로 옮겼을 때의 세로 위치: 같은 줄의 글자는 기울어 있어도 같은 값이 됩니다. */
    private static double levelY(Text.Line line, double slope) {
        Rect box = line.getBoundingBox();
        return box.centerY() - box.centerX() * slope;
    }

    /** 기울어진 줄은 상자가 위아래로 커지므로, 네 꼭짓점으로 실제 글자 높이를 구합니다. */
    private static int textHeight(Text.Line line) {
        android.graphics.Point[] p = line.getCornerPoints();
        if (p == null || p.length < 4) return line.getBoundingBox().height();
        return (int) Math.round(Math.hypot(p[3].x - p[0].x, p[3].y - p[0].y)); // 왼쪽 위 → 왼쪽 아래
    }

    /** 글자 줄들의 기울기(도, 시계 방향 +). 한두 줄이 이상해도 흔들리지 않게 가운데 값. */
    private static float medianAngle(List<Text.Line> lines) {
        if (lines.isEmpty()) return 0;
        List<Float> angles = new ArrayList<>();
        for (Text.Line line : lines) angles.add(line.getAngle());
        java.util.Collections.sort(angles);
        float median = angles.get(angles.size() / 2);
        return Math.abs(median) > 30 ? 0 : median; // 옆으로 누운 사진은 바로잡지 않음
    }
}
