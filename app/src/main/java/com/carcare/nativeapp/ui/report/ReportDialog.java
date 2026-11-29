package com.carcare.nativeapp.ui.report;

import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import com.carcare.nativeapp.databinding.DialogReportBinding;
import com.carcare.nativeapp.ui.GarageViewModel;
import com.carcare.nativeapp.ui.common.Ui;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.util.ArrayList;

/**
 * 증상 리포트 PDF 창: 열리면 PDF를 만들고, [공유하기](PDF + 녹음 파일)나 [파일로 저장]을 고릅니다.
 * 공유는 FileProvider 주소(content://…)로 다른 앱에 잠깐 읽기 권한만 줍니다.
 */
public class ReportDialog extends DialogFragment {
    private static final String TAG = "symptom-report";
    private static final String ARG_ENTRY_ID = "entryId";

    private GarageViewModel viewModel;
    private DialogReportBinding b;
    @Nullable private GarageViewModel.ReportFile report;

    /** 파일로 저장: 저장할 곳을 사용자가 고름 (백업 내보내기와 같은 방식). */
    private final ActivityResultLauncher<String> saveLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/pdf"), uri -> {
                if (uri == null || report == null) return;
                Context app = requireContext().getApplicationContext();
                viewModel.copyFile(report.pdf, uri,
                        () -> Toast.makeText(app, "PDF를 저장했어요.", Toast.LENGTH_SHORT).show());
            });

    public static void open(FragmentManager fm, String entryId) {
        ReportDialog dialog = new ReportDialog();
        Bundle args = new Bundle();
        args.putString(ARG_ENTRY_ID, entryId);
        dialog.setArguments(args);
        dialog.show(fm, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(GarageViewModel.class);
        b = DialogReportBinding.inflate(getLayoutInflater());
        b.close.setOnClickListener(v -> dismiss());
        b.share.setOnClickListener(v -> share());
        b.saveFile.setOnClickListener(v -> {
            if (report != null) saveLauncher.launch(report.fileName);
        });
        viewModel.buildSymptomReport(requireArguments().getString(ARG_ENTRY_ID, ""), this::onReady, this::onFailed);
        return new MaterialAlertDialogBuilder(requireContext())
                .setTitle("증상 리포트")
                .setView(b.getRoot())
                .create();
    }

    private void onReady(GarageViewModel.ReportFile result) {
        if (!isAdded()) return;
        report = result;
        Ui.visible(b.progress, false);
        b.status.setText("PDF를 만들었어요. 정비소에 보내거나 저장해 두세요.");
        String detail = result.pages + "쪽";
        if (!result.audios.isEmpty()) detail += " · 녹음 " + result.audios.size() + "개는 공유할 때 함께 보내져요";
        Ui.textOrHide(b.detail, detail);
        b.share.setEnabled(true);
        b.saveFile.setEnabled(true);
    }

    private void onFailed(String message) {
        if (!isAdded()) return;
        Ui.visible(b.progress, false);
        b.status.setText("PDF를 만들지 못했어요. " + message);
    }

    /** PDF + 녹음 파일을 카카오톡·메일 등으로 보내기. */
    private void share() {
        if (report == null) return;
        Context context = requireContext();
        String authority = context.getPackageName() + ".files";
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(FileProvider.getUriForFile(context, authority, report.pdf));
        for (File audio : report.audios) uris.add(FileProvider.getUriForFile(context, authority, audio));

        Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE)
                .setType(uris.size() == 1 ? "application/pdf" : "*/*")
                .putExtra(Intent.EXTRA_SUBJECT, report.subject)
                .putExtra(Intent.EXTRA_TEXT, report.subject)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (uris.size() == 1) send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        // 받는 앱이 모든 파일을 읽을 수 있게 ClipData에도 넣음
        ClipData clip = ClipData.newRawUri(report.subject, uris.get(0));
        for (int i = 1; i < uris.size(); i++) clip.addItem(new ClipData.Item(uris.get(i)));
        send.setClipData(clip);
        startActivity(Intent.createChooser(send, "증상 리포트 보내기"));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
