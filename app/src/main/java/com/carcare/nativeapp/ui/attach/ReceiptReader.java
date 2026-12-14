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
        all.sort((a, b) -> Integer.compare(a.getBoundingBox().centerY(), b.getBoundingBox().centerY()));

        List<List<Text.Line>> rows = new ArrayList<>();
        for (Text.Line line : all) {
            Rect box = line.getBoundingBox();
            List<Text.Line> last = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (last != null && sameRow(last.get(0).getBoundingBox(), box)) last.add(line);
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

    /** 세로 가운데가 글자 높이의 절반 안쪽이면 같은 줄. */
    private static boolean sameRow(Rect a, Rect b) {
        int height = Math.max(1, Math.min(a.height(), b.height()));
        return Math.abs(a.centerY() - b.centerY()) < height / 2;
    }
}
