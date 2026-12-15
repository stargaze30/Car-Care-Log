package com.carcare.nativeapp.domain;

import com.carcare.nativeapp.data.entity.Entry;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 기록의 위치: "현재 위치로 채우기"로 받은 좌표 저장, "지도에서 보기" 주소 만들기.
 *
 * <p>좌표는 옛 웹 버전과 같은 키(locationLat, locationLng)로 Entry.extraJson에 넣어서
 * DB 구조를 바꾸지 않고 JSON 백업에도 그대로 들어갑니다.
 * 지도는 Google Maps API 없이 휴대폰의 지도 앱을 geo: 주소로 엽니다(인터넷 권한·API 키 불필요).
 */
public final class Places {
    private Places() {}

    static final String LAT = "locationLat";
    static final String LNG = "locationLng";

    /** 좌표 한 쌍. */
    public static final class LatLng {
        public final double lat;
        public final double lng;

        public LatLng(double lat, double lng) {
            this.lat = lat;
            this.lng = lng;
        }
    }

    /** 기록에 저장된 좌표. 없으면 null. */
    public static LatLng coordinates(String extraJson) {
        try {
            JSONObject o = new JSONObject(extraJson);
            if (!o.has(LAT) || !o.has(LNG)) return null;
            double lat = o.getDouble(LAT);
            double lng = o.getDouble(LNG);
            if (Math.abs(lat) > 90 || Math.abs(lng) > 180 || (lat == 0 && lng == 0)) return null;
            return new LatLng(lat, lng);
        } catch (JSONException e) {
            return null;
        }
    }

    /** extraJson에 좌표를 넣거나(at != null) 뺀(at == null) 새 JSON. 다른 키는 그대로. */
    public static String withCoordinates(String extraJson, LatLng at) {
        JSONObject o;
        try {
            o = new JSONObject(extraJson);
        } catch (JSONException e) {
            o = new JSONObject();
        }
        try {
            if (at == null) {
                o.remove(LAT);
                o.remove(LNG);
            } else {
                o.put(LAT, round(at.lat)).put(LNG, round(at.lng));
            }
        } catch (JSONException ignored) {
            // 숫자 범위를 넘지 않으므로 생기지 않음
        }
        return o.toString();
    }

    /** 소수 6자리(약 10cm)면 충분. */
    private static double round(double value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }

    /** 위치 서비스가 준 주소 줄 다듬기. 예: "대한민국 서울특별시 강남구 …" → "서울특별시 강남구 …" */
    public static String cleanAddress(String line) {
        if (line == null) return "";
        String s = line.trim().replaceAll("\\s+", " ");
        s = s.replaceFirst("^(대한민국|South Korea|Republic of Korea)\\s*,?\\s*", "");
        s = s.replaceFirst(",?\\s*(대한민국|South Korea|Republic of Korea)$", "");
        return s.trim();
    }

    /**
     * 지도 앱으로 열 geo: 주소. 좌표가 있으면 그 자리(이름표 붙여서), 없으면 주소나 장소명으로 검색.
     * 열 것이 없으면 빈 문자열.
     */
    public static String mapUri(LatLng at, String address, String place) {
        String label = !place.isEmpty() ? place : address;
        if (at != null) {
            String point = String.format(Locale.ROOT, "%.6f,%.6f", at.lat, at.lng);
            return "geo:" + point + "?q=" + point + (label.isEmpty() ? "" : "(" + encode(label) + ")");
        }
        String query = !address.isEmpty() ? address : place;
        return query.isEmpty() ? "" : "geo:0,0?q=" + encode(query);
    }

    public static String mapUri(Entry e) {
        return mapUri(coordinates(e.extraJson), e.address, e.place);
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return text;
        }
    }
}
