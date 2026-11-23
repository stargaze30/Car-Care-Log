package com.carcare.nativeapp.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Spinner 선택지처럼 순서가 있는 Choice 목록. 위치(index) ↔ 저장값(key) 변환을 맡습니다. */
public final class ChoiceList {
    private final List<Choice> choices;

    public ChoiceList(Choice... choices) {
        this.choices = Collections.unmodifiableList(Arrays.asList(choices));
    }

    /** 저장값과 표시 이름이 같은 목록 (예: 증상 분류 "엔진"). */
    public static ChoiceList sameKeyAndLabel(String... labels) {
        Choice[] result = new Choice[labels.length];
        for (int i = 0; i < labels.length; i++) result[i] = new Choice(labels[i], labels[i]);
        return new ChoiceList(result);
    }

    public int size() { return choices.size(); }

    public Choice get(int index) { return choices.get(index); }

    public String keyAt(int index) { return choices.get(index).key; }

    public boolean contains(String key) { return indexOfOrMinus(key) >= 0; }

    /** key의 위치. 없으면 0(첫 항목)을 돌려줍니다. */
    public int indexOf(String key) {
        int index = indexOfOrMinus(key);
        return index < 0 ? 0 : index;
    }

    public String labelOf(String key) { return choices.get(indexOf(key)).label; }

    public String[] labels() {
        String[] labels = new String[choices.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = choices.get(i).label;
        return labels;
    }

    private int indexOfOrMinus(String key) {
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).key.equals(key)) return i;
        }
        return -1;
    }
}
