package com.carcare.nativeapp.ui.history;

import android.view.View;
import androidx.annotation.NonNull;
import com.carcare.nativeapp.R;
import com.carcare.nativeapp.data.GarageSnapshot;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.databinding.FragmentHistoryBinding;
import com.carcare.nativeapp.domain.RecordType;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Format;
import com.carcare.nativeapp.ui.common.GarageFragment;
import com.carcare.nativeapp.ui.common.RecordCards;
import com.carcare.nativeapp.ui.common.Ui;
import com.carcare.nativeapp.ui.editor.Pickers;
import java.util.Locale;

/** 기록 탭: 전체 기록을 유형별로 거르고 검색합니다. 레이아웃: fragment_history.xml */
public class HistoryFragment extends GarageFragment {
    private FragmentHistoryBinding b;

    public HistoryFragment() {
        super(R.layout.fragment_history);
    }

    @Override
    protected void bindViews(@NonNull View view) {
        b = FragmentHistoryBinding.bind(view);
        b.newRecord.setOnClickListener(v -> Pickers.chooseRecordType(requireContext(), type -> openRecordEditor(type, null)));

        // 필터 선택지: 0번은 "전체", 그 뒤는 RecordType 순서
        String[] labels = new String[RecordType.values().length + 1];
        labels[0] = "전체";
        System.arraycopy(RecordType.labels(), 0, labels, 1, RecordType.values().length);
        int selected = GarageViewModel.ALL_TYPES.equals(viewModel.historyFilter)
                ? 0 : RecordType.fromKey(viewModel.historyFilter).ordinal() + 1;
        Ui.setOptions(b.typeFilter, labels, selected);
        Ui.onSelected(b.typeFilter, position -> {
            viewModel.historyFilter = position == 0 ? GarageViewModel.ALL_TYPES : RecordType.values()[position - 1].key;
            refreshList();
        });

        b.search.setText(viewModel.historySearch);
        Ui.onTextChanged(b.search, text -> {
            viewModel.historySearch = text;
            refreshList();
        });
    }

    @Override
    protected void render(@NonNull GarageSnapshot garage) {
        refreshList();
    }

    private void refreshList() {
        GarageSnapshot g = viewModel.current();
        if (b == null || g == null) return;
        Format f = Format.of(g);
        String query = viewModel.historySearch.toLowerCase(Locale.ROOT);

        b.results.removeAllViews();
        int count = 0;
        for (Entry e : g.entries) {
            if (!matchesFilter(e) || !searchableText(e).contains(query)) continue;
            RecordCards.add(b.results, e, g.entries, f, () -> openRecordEditor(e.recordType(), e));
            count++;
        }
        Ui.visible(b.empty, count == 0);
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
