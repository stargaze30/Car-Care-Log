package com.carcare.nativeapp.ui.history;

import android.view.View;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.FragmentHistoryBinding;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.RecordCards;
import com.carcare.nativeapp.ui.editor.Pickers;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 기록 탭: 전체 기록을 유형별로 거르고 검색합니다. 레이아웃: fragment_history.xml
 * 목록은 RecyclerView(W10)로, 맨 위 줄(HistoryHeaderAdapter) + 기록 카드(RecordAdapter)를 ConcatAdapter로 이어 붙입니다.
 */
public class HistoryFragment extends GarageFragment {
    private FragmentHistoryBinding b;
    private HistoryHeaderAdapter header;
    private RecordAdapter records;

    public HistoryFragment() {
        super(R.layout.fragment_history);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentHistoryBinding.bind(view);

        // 필터 선택지: 0번은 "전체", 그 뒤는 RecordType 순서
        String[] labels = new String[RecordType.values().length + 1];
        labels[0] = "전체";
        System.arraycopy(RecordType.labels(), 0, labels, 1, RecordType.values().length);
        int selected = GarageViewModel.ALL_TYPES.equals(viewModel.historyFilter)
                ? 0 : RecordType.fromKey(viewModel.historyFilter).ordinal() + 1;

        header = new HistoryHeaderAdapter(labels, selected, viewModel.historySearch, new HistoryHeaderAdapter.Listener() {
            @Override
            public void onNewRecord() {
                Pickers.chooseRecordType(requireContext(), type -> openRecordEditor(type, null));
            }

            @Override
            public void onFilter(int position) {
                viewModel.historyFilter = position == 0 ? GarageViewModel.ALL_TYPES : RecordType.values()[position - 1].key;
                refreshList();
            }

            @Override
            public void onSearch(String text) {
                viewModel.historySearch = text;
                refreshList();
            }
        });
        records = new RecordAdapter(e -> openRecordEditor(e.recordType(), e));
        b.results.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.results.setAdapter(new ConcatAdapter(header, records));
    }

    @Override
    protected void render(@NonNull GarageSnapshot garage) {
        refreshList();
    }

    /** 필터·검색에 맞는 기록만 골라 목록에 넘깁니다. */
    private void refreshList() {
        GarageSnapshot g = viewModel.current();
        if (b == null || g == null) return;
        String query = viewModel.historySearch.toLowerCase(Locale.ROOT);

        List<Entry> shown = new ArrayList<>();
        for (Entry e : g.entries) {
            if (matchesFilter(e) && searchableText(e).contains(query)) shown.add(e);
        }
        records.submit(shown, g.entries, g.attachments, Format.of(g));
        header.setEmpty(shown.isEmpty());
    }

    private boolean matchesFilter(Entry e) {
        return GarageViewModel.ALL_TYPES.equals(viewModel.historyFilter) || viewModel.historyFilter.equals(e.type);
    }

    private static String searchableText(Entry e) {
        return (RecordCards.heading(e) + " " + e.date + " " + e.place + " " + e.address + " " + e.text)
                .toLowerCase(Locale.ROOT);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
