package com.carcare.nativeapp.domain;

/** 저장값(key)과 화면 표시 이름(label) 한 쌍. 예: "premium" / "고급유". */
public final class Choice {
    public final String key;
    public final String label;

    public Choice(String key, String label) {
        this.key = key;
        this.label = label;
    }
}
