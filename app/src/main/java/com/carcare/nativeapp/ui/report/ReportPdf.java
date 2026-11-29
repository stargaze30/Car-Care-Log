package com.carcare.nativeapp.ui.report;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.domain.SymptomReport;
import com.carcare.nativeapp.ui.attach.AttachmentEditor;
import com.carcare.nativeapp.ui.attach.Photos;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.function.Function;

/**
 * 증상 리포트를 A4 PDF로 그립니다 (android.graphics.pdf.PdfDocument).
 * 페이지마다 Canvas에 글과 사진을 직접 그리고(그래프 View와 같은 방식), 자리가 모자라면 다음 쪽으로 넘깁니다.
 * 내용은 domain/SymptomReport가 정합니다.
 */
public final class ReportPdf {
    // A4 크기(포인트, 1pt = 1/72인치)와 여백
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 40;
    private static final int CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2;
    private static final int FOOTER_HEIGHT = 28;

    private static final int INK = Color.rgb(0x18, 0x18, 0x1B);
    private static final int MUTED = Color.rgb(0x67, 0x67, 0x6F);
    private static final int LINE = Color.rgb(0xE4, 0xE4, 0xE7);
    private static final int BOX = Color.rgb(0xF4, 0xF4, 0xF5);

    private final PdfDocument document = new PdfDocument();
    private final TextPaint title = paint(20, true, INK);
    private final TextPaint heading = paint(13, true, INK);
    private final TextPaint body = paint(10.5f, false, INK);
    private final TextPaint muted = paint(9.5f, false, MUTED);
    /** 표의 이름 칸: 값과 같은 크기라 줄이 맞음 */
    private final TextPaint label = paint(10.5f, false, MUTED);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private PdfDocument.Page page;
    private Canvas canvas;
    private float y;
    private int pageNumber;

    private ReportPdf() {}

    /**
     * PDF 파일을 만들고 쪽 수를 돌려줍니다.
     * @param fileOf 첨부 → 실제 파일 (사진 읽기용)
     */
    public static int write(SymptomReport report, Function<Attachment, File> fileOf, File out) throws IOException {
        ReportPdf pdf = new ReportPdf();
        try {
            pdf.draw(report, fileOf);
            //noinspection ResultOfMethodCallIgnored
            out.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(out)) {
                pdf.document.writeTo(fos);
            }
            return pdf.pageNumber;
        } finally {
            pdf.document.close();
        }
    }

    private void draw(SymptomReport r, Function<Attachment, File> fileOf) {
        newPage();
        // 머리말
        text(r.title, title, CONTENT_WIDTH);
        y += 2;
        text(r.createdLine + " · Car Care Log", muted, CONTENT_WIDTH);
        y += 10;
        divider();

        // 차량
        section("차량");
        text(r.vehicleLine, body, CONTENT_WIDTH);
        text(r.odometerLine, muted, CONTENT_WIDTH);

        // 증상 표
        section("증상");
        for (String[] row : r.symptomRows) labelValue(row[0], row[1]);
        if (!r.description.isEmpty()) {
            y += 6;
            StaticLayout layout = layout(r.description, body, CONTENT_WIDTH - 20);
            ensureSpace(layout.getHeight() + 20);
            fill.setColor(BOX);
            canvas.drawRoundRect(new RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + layout.getHeight() + 20), 6, 6, fill);
            y += 10;
            drawLayout(layout, MARGIN + 10);
            y += 10;
        }

        // 사진: 2열, 4:3 칸에 가운데 맞춤
        if (!r.photos.isEmpty()) {
            section("사진 " + r.photos.size() + "장");
            float gap = 10;
            float cellWidth = (CONTENT_WIDTH - gap) / 2f;
            float cellHeight = cellWidth * 3 / 4;
            for (int i = 0; i < r.photos.size(); i++) {
                int column = i % 2;
                if (column == 0) ensureSpace(cellHeight + gap);
                float left = MARGIN + column * (cellWidth + gap);
                drawPhoto(fileOf.apply(r.photos.get(i)), new RectF(left, y, left + cellWidth, y + cellHeight));
                if (column == 1 || i == r.photos.size() - 1) y += cellHeight + gap;
            }
        }

        // 녹음: PDF에는 소리를 넣을 수 없어 목록만
        if (!r.audios.isEmpty()) {
            section("녹음 " + r.audios.size() + "개");
            for (int i = 0; i < r.audios.size(); i++) {
                text("녹음 " + (i + 1) + " · " + AttachmentEditor.duration(r.audios.get(i).durationMs), body, CONTENT_WIDTH);
            }
            text("녹음 파일은 이 리포트를 공유할 때 함께 보내져요.", muted, CONTENT_WIDTH);
        }

        // 참고 이력
        if (!r.previousSymptoms.isEmpty()) {
            section("같은 분류의 지난 증상");
            for (String line : r.previousSymptoms) bullet(line);
        }
        if (!r.recentMaintenance.isEmpty()) {
            section("최근 정비 이력");
            for (String line : r.recentMaintenance) bullet(line);
        }
        finishPage();
    }

    // ---------------------------------------------------------------- 그리기 도구

    private void section(String name) {
        y += 16;
        ensureSpace(40);
        text(name, heading, CONTENT_WIDTH);
        y += 4;
    }

    private void labelValue(String name, String value) {
        StaticLayout nameLayout = layout(name, label, 96);
        StaticLayout valueLayout = layout(value, body, CONTENT_WIDTH - 100);
        ensureSpace(valueLayout.getHeight() + 4);
        canvas.save();
        canvas.translate(MARGIN, y);
        nameLayout.draw(canvas);
        canvas.translate(100, 0);
        valueLayout.draw(canvas);
        canvas.restore();
        y += Math.max(nameLayout.getHeight(), valueLayout.getHeight()) + 4;
    }

    private void bullet(String line) {
        StaticLayout layout = layout(line, body, CONTENT_WIDTH - 12);
        ensureSpace(layout.getHeight() + 3);
        canvas.save();
        canvas.translate(MARGIN, y);
        layout("•", body, 12).draw(canvas); // 글과 같은 줄 높이로
        canvas.restore();
        drawLayout(layout, MARGIN + 12);
        y += 3;
    }

    private void text(String value, TextPaint paint, int width) {
        StaticLayout layout = layout(value, paint, width);
        ensureSpace(layout.getHeight());
        drawLayout(layout, MARGIN);
    }

    private void drawLayout(StaticLayout layout, float x) {
        canvas.save();
        canvas.translate(x, y);
        layout.draw(canvas);
        canvas.restore();
        y += layout.getHeight();
    }

    private void divider() {
        fill.setColor(LINE);
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 1, fill);
        y += 1;
    }

    private void drawPhoto(File file, RectF cell) {
        fill.setColor(BOX);
        canvas.drawRoundRect(cell, 6, 6, fill);
        Bitmap bitmap = Photos.load(file, 1200);
        if (bitmap == null) return;
        float scale = Math.min(cell.width() / bitmap.getWidth(), cell.height() / bitmap.getHeight());
        float w = bitmap.getWidth() * scale;
        float h = bitmap.getHeight() * scale;
        RectF target = new RectF(cell.centerX() - w / 2, cell.centerY() - h / 2, cell.centerX() + w / 2, cell.centerY() + h / 2);
        canvas.drawBitmap(bitmap, null, target, new Paint(Paint.FILTER_BITMAP_FLAG));
        bitmap.recycle();
    }

    /** 남은 자리가 모자라면 다음 쪽으로. */
    private void ensureSpace(float height) {
        if (y + height <= PAGE_HEIGHT - MARGIN - FOOTER_HEIGHT) return;
        finishPage();
        newPage();
    }

    private void newPage() {
        pageNumber++;
        page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create());
        canvas = page.getCanvas();
        y = MARGIN;
    }

    private void finishPage() {
        String footer = "Car Care Log 증상 리포트 · " + pageNumber + "쪽";
        canvas.drawText(footer, MARGIN, PAGE_HEIGHT - MARGIN + 10, muted);
        document.finishPage(page);
    }

    private static StaticLayout layout(String value, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(value, 0, value.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2, 1)
                .build();
    }

    private static TextPaint paint(float size, boolean bold, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(size);
        p.setColor(color);
        if (bold) p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return p;
    }
}
