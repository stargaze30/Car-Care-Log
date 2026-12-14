package com.carcare.nativeapp.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

/**
 * 기록에 붙인 사진·녹음 한 개. DB 테이블 "attachments" (DB v6).
 * 실제 파일은 앱 전용 저장소(files/attachments/fileName)에 있고, DB에는 파일 이름만 적습니다.
 * 기록을 지우면 이 행도 함께 지워지고(CASCADE), 남은 파일은 AttachmentFiles.cleanUp이 정리합니다.
 */
@Entity(tableName = "attachments", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Entry.class, parentColumns = {"vehicleId", "id"},
                childColumns = {"vehicleId", "entryId"}, onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"vehicleId", "entryId"}))
public class Attachment {
    public static final String PHOTO = "photo";
    public static final String AUDIO = "audio";
    /** 정비 영수증 사진 (영수증으로 채우기). kind 값만 추가라 DB 구조는 그대로 */
    public static final String RECEIPT = "receipt";

    @NonNull public String vehicleId = "";
    @NonNull public String id = "";
    /** 붙어 있는 기록(Entry.id). */
    @NonNull public String entryId = "";
    /** PHOTO, AUDIO 또는 RECEIPT */
    @NonNull public String kind = PHOTO;
    /** files/attachments/ 안의 파일 이름. 예: 3f2c….jpg */
    @NonNull public String fileName = "";
    /** 녹음 길이(밀리초). 사진은 0. */
    @ColumnInfo(defaultValue = "0")
    public long durationMs;
    public int orderIndex;

    public boolean isPhoto() { return PHOTO.equals(kind); }

    public boolean isAudio() { return AUDIO.equals(kind); }

    public boolean isReceipt() { return RECEIPT.equals(kind); }
}
