package com.carcare.nativeapp.domain;

import java.time.LocalDate;
import java.util.UUID;

/** 새 ID와 오늘 날짜를 만드는 작은 도우미. */
public final class Ids {
    private Ids() {}

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    /** 오늘 날짜를 YYYY-MM-DD 문자열로. */
    public static String today() {
        return LocalDate.now().toString();
    }
}
