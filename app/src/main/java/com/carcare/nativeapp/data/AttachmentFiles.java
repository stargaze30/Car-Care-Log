package com.carcare.nativeapp.data;

import java.io.File;
import java.io.IOException;
import java.util.Set;

/**
 * 사진·녹음 파일을 두는 곳 (앱 전용 저장소, 다른 앱은 못 봄 · W5 내부 저장소).
 *
 * <ul>
 *   <li>pending/: 입력창에서 막 찍거나 녹음한 파일. 저장을 누르면 attachments/로 옮기고, 취소하면 지웁니다.</li>
 *   <li>attachments/: 저장된 기록의 파일. DB(attachments 표)에 이름이 있는 파일만 남깁니다.</li>
 * </ul>
 */
public class AttachmentFiles {
    private final File root;
    private final File pending;

    public AttachmentFiles(File filesDir) {
        this.root = new File(filesDir, "attachments");
        this.pending = new File(filesDir, "attachments-pending");
    }

    /** 저장된 첨부 파일. */
    public File file(String fileName) {
        return new File(root, fileName);
    }

    /** 입력창에서 새로 만들 파일 자리. 예: newPending("abc.jpg") */
    public File newPending(String fileName) {
        //noinspection ResultOfMethodCallIgnored
        pending.mkdirs();
        return new File(pending, fileName);
    }

    public File pendingFile(String fileName) {
        return new File(pending, fileName);
    }

    /** 저장할 때: pending/의 파일을 attachments/로 옮깁니다. */
    public void commit(String fileName) throws IOException {
        //noinspection ResultOfMethodCallIgnored
        root.mkdirs();
        File from = pendingFile(fileName);
        File to = file(fileName);
        if (to.exists()) return; // 이미 옮김 (같은 저장을 다시 시도한 경우)
        if (!from.exists() || !from.renameTo(to)) throw new IOException("첨부 파일을 저장하지 못했습니다.");
    }

    /** 입력창을 취소했을 때 그 창에서 만든 파일 지우기. */
    public void discardPending(String fileName) {
        //noinspection ResultOfMethodCallIgnored
        pendingFile(fileName).delete();
    }

    /** DB에 없는 파일(지운 기록·차량의 첨부, 남은 임시 파일)을 지웁니다. */
    public void cleanUp(Set<String> referencedFileNames, boolean includingPending) {
        File[] files = root.listFiles();
        if (files != null) {
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                if (!referencedFileNames.contains(f.getName())) f.delete();
            }
        }
        if (!includingPending) return;
        File[] temp = pending.listFiles();
        if (temp == null) return;
        //noinspection ResultOfMethodCallIgnored
        for (File f : temp) f.delete();
    }
}
