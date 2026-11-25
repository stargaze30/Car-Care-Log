package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.carcare.nativeapp.data.entity.VehicleSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class VehicleSpecsTest {

    private static VehicleSpec spec(String id, String value) {
        VehicleSpec s = new VehicleSpec();
        s.id = id;
        s.label = id;
        s.value = value;
        return s;
    }

    @Test
    public void tire_sameSizeFrontAndRear_isOneLine_withProductNameAsNote() {
        VehicleSpecs.Summary tire = VehicleSpecs.tire(Arrays.asList(
                spec("tire_front", "225/45R18"), spec("tire_rear", "225/45R18"), spec("tire_name", "미쉐린 PS5")));
        assertEquals("앞뒤 225/45R18", tire.value);
        assertEquals("미쉐린 PS5", tire.note);
    }

    @Test
    public void tire_differentSizes_areTwoLines_andOnlyNameStillShows() {
        assertEquals("앞 225/40R19\n뒤 255/35R19", VehicleSpecs.tire(Arrays.asList(
                spec("tire_front", "225/40R19"), spec("tire_rear", "255/35R19"))).value);
        assertEquals("앞 225/40R19", VehicleSpecs.tire(Collections.singletonList(spec("tire_front", "225/40R19"))).value);
        assertEquals("미쉐린 PS5", VehicleSpecs.tire(Collections.singletonList(spec("tire_name", "미쉐린 PS5"))).value);
        assertNull(VehicleSpecs.tire(new ArrayList<>()));
    }

    @Test
    public void wiper_listsOnlySavedPositions() {
        assertEquals("운전석 650mm\n뒤 300mm", VehicleSpecs.wiper(Arrays.asList(
                spec("wiper_driver", "650mm"), spec("wiper_rear", "300mm"))).value);
        assertNull(VehicleSpecs.wiper(Collections.singletonList(spec("battery", "AGM 80Ah"))));
    }

    @Test
    public void details_excludeTireAndWiper_keepOthersAndCustom() {
        List<VehicleSpec> details = VehicleSpecs.details(Arrays.asList(spec("tire_front", "225/45R18"),
                spec("battery", "AGM 80Ah"), spec("wiper_driver", "650mm"), spec("custom-1", "36 psi")));
        assertEquals(2, details.size());
        assertEquals("battery", details.get(0).id);
        assertEquals("custom-1", details.get(1).id);
    }

    @Test
    public void fullLabel_includesGroupExceptOther() {
        assertEquals("타이어 앞 사이즈", VehicleSpecs.preset("tire_front").fullLabel());
        assertEquals("와이퍼 운전석", VehicleSpecs.preset("wiper_driver").fullLabel());
        assertEquals("배터리 규격", VehicleSpecs.preset("battery").fullLabel());
    }
}
