package com.carcare.nativeapp.ui.history;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import com.carcare.nativeapp.databinding.HistoryHeaderBinding;
import com.carcare.nativeapp.ui.common.Ui;

/**
 * 기록 탭 맨 위 한 줄 (history_header.xml): 제목, 새 기록, 유형 필터, 검색, 빈 목록 안내.
 * 목록과 함께 스크롤되도록 ConcatAdapter로 RecordAdapter 앞에 붙입니다.
 *
 * <p>검색어를 입력하는 동안 키보드가 닫히지 않게, 목록이 바뀌어도 이 줄은 다시 그리지 않습니다
 * (빈 목록 안내만 {@link #setEmpty}로 바로 바꿈).
 */
class HistoryHeaderAdapter extends RecyclerView.Adapter<HistoryHeaderAdapter.Holder> {
    interface Listener {
        void onNewRecord();

        /** 필터 선택: 0은 "전체", 그 뒤는 RecordType 순서. */
        void onFilter(int position);

        void onSearch(String text);
    }

    private final Listener listener;
    private final String[] filterLabels;
    private int filterPosition;
    private final String initialSearch;
    private boolean empty;
    @Nullable private HistoryHeaderBinding shown;

    HistoryHeaderAdapter(String[] filterLabels, int filterPosition, String search, Listener listener) {
        this.filterLabels = filterLabels;
        this.filterPosition = filterPosition;
        this.initialSearch = search;
        this.listener = listener;
    }

    /** 검색·필터 결과가 없을 때 "해당하는 기록이 없어요." */
    void setEmpty(boolean empty) {
        this.empty = empty;
        if (shown != null) Ui.visible(shown.empty, empty);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final HistoryHeaderBinding b;

        Holder(HistoryHeaderBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        HistoryHeaderBinding b = HistoryHeaderBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        b.newRecord.setOnClickListener(v -> listener.onNewRecord());
        Ui.setOptions(b.typeFilter, filterLabels, filterPosition);
        Ui.onSelected(b.typeFilter, position -> {
            if (position == filterPosition) return; // 처음 그릴 때의 선택 이벤트는 무시
            filterPosition = position;
            listener.onFilter(position);
        });
        b.search.setText(initialSearch);
        Ui.onTextChanged(b.search, listener::onSearch);
        return new Holder(b);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        shown = holder.b;
        Ui.visible(holder.b.empty, empty);
    }

    @Override
    public int getItemCount() {
        return 1;
    }
}
