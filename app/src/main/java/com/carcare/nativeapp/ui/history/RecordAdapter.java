package com.carcare.nativeapp.ui.history;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.carcare.nativeapp.data.entity.Attachment;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.ItemRecordBinding;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.RecordCards;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 기록 탭의 기록 카드 목록 (RecyclerView.Adapter, W10).
 *
 * <p>기록이 수백 개여도 화면에 보이는 카드 몇 장만 만들고(onCreateViewHolder),
 * 스크롤하면 화면 밖으로 나간 카드에 새 기록을 채워 다시 씁니다(onBindViewHolder).
 * 카드 내용을 채우는 코드는 홈 화면과 같은 RecordCards.bind입니다.
 */
public class RecordAdapter extends RecyclerView.Adapter<RecordAdapter.Holder> {
    private final Consumer<Entry> onEdit;
    private List<Entry> items = new ArrayList<>();
    /** 같은 차량의 전체 기록 (정비 비용을 지난번과 비교할 때 씀). */
    private List<Entry> allEntries = new ArrayList<>();
    /** 증상 카드의 "사진 2 · 녹음 1" 칩용. */
    private List<Attachment> attachments = new ArrayList<>();
    private Format format;

    /** @param onEdit 카드를 눌렀을 때 (수정·삭제 창 열기) */
    public RecordAdapter(Consumer<Entry> onEdit) {
        this.onEdit = onEdit;
    }

    /**
     * 보여줄 기록(필터·검색 결과)을 바꾸고 목록을 다시 그립니다.
     * 필터·검색·저장 때마다 목록이 통째로 바뀌므로 수업(W11)처럼 notifyDataSetChanged()를 씁니다.
     */
    @SuppressLint("NotifyDataSetChanged")
    public void submit(List<Entry> items, List<Entry> allEntries, List<Attachment> attachments, Format format) {
        this.items = items;
        this.allEntries = allEntries;
        this.attachments = attachments;
        this.format = format;
        notifyDataSetChanged();
    }

    /** 카드 하나를 담는 그릇. 재사용할 때 다시 찾지 않도록 Binding을 들고 있습니다. */
    static class Holder extends RecyclerView.ViewHolder {
        final ItemRecordBinding b;

        Holder(ItemRecordBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Entry e = items.get(position);
        RecordCards.bind(holder.b, e, allEntries, attachments, format, () -> onEdit.accept(e));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}
