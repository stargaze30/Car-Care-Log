package com.carcare.nativeapp.ui.common;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/** "지도에서 보기": geo: 주소로 휴대폰의 지도 앱(구글 지도·네이버 지도 등)을 엽니다 (W3-1 암시적 Intent). */
public final class MapLink {
    private MapLink() {}

    public static void open(Context context, String geoUri) {
        if (geoUri.isEmpty()) {
            Toast.makeText(context, "주소나 장소명을 먼저 적어 주세요.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(geoUri)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "지도 앱을 찾을 수 없어요.", Toast.LENGTH_SHORT).show();
        }
    }
}
