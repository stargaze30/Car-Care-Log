package com.carcare.nativeapp.ui.attach;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Size;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.view.LifecycleCameraController;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.carcare.nativeapp.CarCareApp;
import com.carcare.nativeapp.data.AttachmentFiles;
import com.carcare.nativeapp.databinding.ActivityCameraBinding;
import java.io.File;

/**
 * 증상 사진 촬영 화면 (W9 CameraX 예제와 같은 방식).
 *
 * <ol>
 *   <li>CAMERA 권한이 있는지 확인하고, 없으면 사용자에게 요청 (ActivityCompat.requestPermissions).</li>
 *   <li>LifecycleCameraController를 이 화면의 생명주기에 묶고 PreviewView에 연결 → 미리보기.</li>
 *   <li>[촬영]을 누르면 takePicture로 입력창 임시 폴더(pending/)에 JPG 저장.</li>
 *   <li>setResult(RESULT_OK, 파일 이름)으로 결과를 돌려주고 finish() (W3-1 결과 돌려받기).</li>
 * </ol>
 */
public class CameraActivity extends AppCompatActivity {
    /** 저장할 파일 이름 (부르는 쪽이 정해서 넘김). 결과 Intent에도 같은 키로 돌려줍니다. */
    public static final String EXTRA_FILE_NAME = "fileName";
    private static final int REQUEST_CAMERA = 10;

    private ActivityCameraBinding b;
    private LifecycleCameraController controller;
    private String fileName;

    public static Intent intent(Context context, String fileName) {
        return new Intent(context, CameraActivity.class).putExtra(EXTRA_FILE_NAME, fileName);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityCameraBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        fileName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        // 아래 버튼 줄이 내비게이션 바에 가리지 않게
        int basePadding = b.controls.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.controls, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), basePadding + bars.bottom);
            return insets;
        });
        // 미리보기 = 저장되는 사진 영역. 세로 3:4 (일반 사진 비율)
        b.previewView.post(() -> {
            b.previewView.getLayoutParams().height = b.previewView.getWidth() * 4 / 3;
            b.previewView.requestLayout();
        });
        b.cancel.setOnClickListener(v -> finish());
        b.capture.setOnClickListener(v -> capture());

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            Toast.makeText(this, "카메라 권한이 있어야 사진을 찍을 수 있어요.", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void startCamera() {
        controller = new LifecycleCameraController(this);
        controller.bindToLifecycle(this); // 화면이 멈추면 카메라도 멈추고, 닫히면 놓아줌
        controller.setCameraSelector(CameraSelector.DEFAULT_BACK_CAMERA);
        // 일반 사진 비율(4:3)로, 정비소에 보여주기엔 1600×1200 정도면 충분 (파일 크기 줄이기)
        controller.setImageCaptureResolutionSelector(new ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(new ResolutionStrategy(new Size(1600, 1200),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build());
        b.previewView.setController(controller);
    }

    private void capture() {
        if (controller == null || fileName == null) return;
        b.capture.setEnabled(false);
        AttachmentFiles files = CarCareApp.from(this).repository().files();
        if (files == null) return;
        File out = files.newPending(fileName);
        ImageCapture.OutputFileOptions options = new ImageCapture.OutputFileOptions.Builder(out).build();
        controller.takePicture(options, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults results) {
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_FILE_NAME, fileName));
                finish();
            }

            @Override
            public void onError(@NonNull ImageCaptureException e) {
                b.capture.setEnabled(true);
                Toast.makeText(CameraActivity.this, "사진을 저장하지 못했어요. 다시 찍어 주세요.", Toast.LENGTH_LONG).show();
            }
        });
    }
}
