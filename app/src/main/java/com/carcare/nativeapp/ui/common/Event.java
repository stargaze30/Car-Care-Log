package com.carcare.nativeapp.ui.common;

/** 한 번만 처리돼야 하는 알림(오류 메시지 등). 화면이 회전해도 같은 메시지를 두 번 띄우지 않습니다. */
public final class Event<T> {
    private final T content;
    private boolean handled;

    public Event(T content) {
        this.content = content;
    }

    /** 처음 호출하면 내용을, 그 뒤로는 null을 돌려줍니다. */
    public T consume() {
        if (handled) return null;
        handled = true;
        return content;
    }
}
