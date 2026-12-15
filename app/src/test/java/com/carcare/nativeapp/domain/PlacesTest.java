package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class PlacesTest {

    @Test
    public void coordinates_roundTripInExtraJson_keepingOtherKeys() throws Exception {
        String json = Places.withCoordinates("{\"mergedIds\":[\"a\",\"b\"]}", new Places.LatLng(37.4979123456, 127.0276654321));
        Places.LatLng at = Places.coordinates(json);
        assertEquals(37.497912, at.lat, 1e-9);
        assertEquals(127.027665, at.lng, 1e-9);
        assertTrue(new JSONObject(json).has("mergedIds"));

        String removed = Places.withCoordinates(json, null);
        assertNull(Places.coordinates(removed));
        assertTrue(new JSONObject(removed).has("mergedIds"));
        assertNull(Places.coordinates("{}"));
        assertNull(Places.coordinates("not json"));
    }

    @Test
    public void cleanAddress_dropsCountry() {
        assertEquals("서울특별시 강남구 강남대로 396", Places.cleanAddress("대한민국 서울특별시  강남구 강남대로 396"));
        assertEquals("396 Gangnam-daero, Gangnam-gu, Seoul", Places.cleanAddress("396 Gangnam-daero, Gangnam-gu, Seoul, South Korea"));
        assertEquals("", Places.cleanAddress(null));
    }

    @Test
    public void mapUri_prefersCoordinates_thenAddress_thenPlace() {
        assertEquals("geo:37.497900,127.027600?q=37.497900,127.027600(%EA%B0%80%EB%9E%8C%EC%B9%B4%EC%84%BC%ED%84%B0)",
                Places.mapUri(new Places.LatLng(37.4979, 127.0276), "서울 강남구", "가람카센터"));
        assertEquals("geo:0,0?q=%EC%84%9C%EC%9A%B8%20%EA%B0%95%EB%82%A8%EA%B5%AC",
                Places.mapUri(null, "서울 강남구", "가람카센터"));
        assertEquals("geo:0,0?q=%EA%B0%80%EB%9E%8C%EC%B9%B4%EC%84%BC%ED%84%B0", Places.mapUri(null, "", "가람카센터"));
        assertEquals("", Places.mapUri(null, "", ""));
    }
}
