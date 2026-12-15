package com.carcare.nativeapp.ui.common;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.carcare.nativeapp.domain.Places;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * "현재 위치로 채우기": 지금 위치를 한 번만 받아 주소로 바꿉니다.
 * 안드로이드 기본 LocationManager·Geocoder만 써서 지도 API·API 키·인터넷 권한이 필요 없습니다.
 * 위치는 버튼을 누를 때 한 번만 받고, 백그라운드에서 추적하지 않습니다.
 * 위치 권한은 부르는 쪽(입력창)이 먼저 받아야 합니다.
 */
public final class CurrentPlace {
    private CurrentPlace() {}

    /** 위치를 못 받으면 이만큼 기다린 뒤 포기합니다. */
    private static final long TIMEOUT_MS = 20_000;
    /** 이보다 최근에 받은 위치가 있으면 그대로 씁니다. */
    private static final long FRESH_MS = 2 * 60_000;

    /** 결과: 좌표와 주소(주소를 못 찾았으면 빈 문자열). */
    public static final class Result {
        public final Places.LatLng at;
        public final String address;

        Result(Places.LatLng at, String address) {
            this.at = at;
            this.address = address;
        }
    }

    /** 결과·오류는 메인 스레드에서 옵니다. */
    @SuppressLint("MissingPermission") // 입력창에서 권한을 받은 뒤 부름
    public static void find(Context context, Consumer<Result> onResult, Consumer<String> onError) {
        LocationManager manager = ContextCompat.getSystemService(context, LocationManager.class);
        if (manager == null) {
            onError.accept("위치 기능을 쓸 수 없는 기기예요.");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !manager.isLocationEnabled()) {
            onError.accept("휴대폰의 위치(GPS)가 꺼져 있어요. 켜고 다시 눌러 주세요.");
            return;
        }
        String provider = provider(manager);
        if (provider == null) {
            onError.accept("위치를 받을 수 없어요. 휴대폰의 위치 설정을 확인해 주세요.");
            return;
        }
        Location recent = manager.getLastKnownLocation(provider);
        if (recent != null && System.currentTimeMillis() - recent.getTime() < FRESH_MS) {
            toAddress(context, recent, onResult);
            return;
        }

        Handler main = new Handler(Looper.getMainLooper());
        boolean[] done = {false};
        Consumer<Location> finish = location -> {
            if (done[0]) return;
            done[0] = true;
            if (location == null) onError.accept("현재 위치를 찾지 못했어요. 밖이나 창가에서 다시 눌러 주세요.");
            else toAddress(context, location, onResult);
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context), finish::accept);
        } else {
            LocationListener once = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    manager.removeUpdates(this);
                    finish.accept(location);
                }
            };
            manager.requestLocationUpdates(provider, 0, 0, once, Looper.getMainLooper());
            main.postDelayed(() -> manager.removeUpdates(once), TIMEOUT_MS);
        }
        main.postDelayed(() -> finish.accept(manager.getLastKnownLocation(provider)), TIMEOUT_MS);
    }

    @Nullable
    private static String provider(LocationManager manager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER)
                && manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER;
        }
        if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER;
        if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        return null;
    }

    /** 좌표 → 주소 (Geocoder는 시간이 걸릴 수 있어 백그라운드 스레드에서). 주소를 못 찾아도 좌표는 돌려줌. */
    private static void toAddress(Context context, Location location, Consumer<Result> onResult) {
        Places.LatLng at = new Places.LatLng(location.getLatitude(), location.getLongitude());
        Handler main = new Handler(Looper.getMainLooper());
        if (!Geocoder.isPresent()) {
            onResult.accept(new Result(at, ""));
            return;
        }
        Geocoder geocoder = new Geocoder(context, Locale.KOREA);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocoder.getFromLocation(at.lat, at.lng, 1, new Geocoder.GeocodeListener() {
                @Override
                public void onGeocode(List<Address> addresses) {
                    main.post(() -> onResult.accept(new Result(at, firstLine(addresses))));
                }

                @Override
                public void onError(@Nullable String message) {
                    main.post(() -> onResult.accept(new Result(at, "")));
                }
            });
            return;
        }
        new Thread(() -> {
            String address = "";
            try {
                @SuppressWarnings("deprecation")
                List<Address> addresses = geocoder.getFromLocation(at.lat, at.lng, 1);
                address = firstLine(addresses);
            } catch (IOException | RuntimeException ignored) {
                // 주소를 못 찾아도 좌표는 저장
            }
            String found = address;
            main.post(() -> onResult.accept(new Result(at, found)));
        }).start();
    }

    private static String firstLine(@Nullable List<Address> addresses) {
        if (addresses == null || addresses.isEmpty()) return "";
        String line = addresses.get(0).getAddressLine(0);
        return Places.cleanAddress(line);
    }
}
