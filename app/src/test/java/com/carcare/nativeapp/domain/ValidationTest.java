package com.carcare.nativeapp.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.carcare.nativeapp.TestData;
import com.carcare.nativeapp.data.entity.Entry;
import org.junit.Test;

public class ValidationTest {

    @Test
    public void date_acceptsRealDatesOnly() {
        assertEquals("2024-02-29", Validation.date("2024-02-29"));
        assertThrows(IllegalArgumentException.class, () -> Validation.date("2026-02-29"));
        assertThrows(IllegalArgumentException.class, () -> Validation.date("2026-1-5"));
        assertThrows(IllegalArgumentException.class, () -> Validation.date(null));
    }

    @Test
    public void number_rejectsNegativeAndZeroWhenPositiveRequired() {
        assertEquals(40.5, Validation.number(" 40.5 ", "주유량", true), 0);
        assertThrows(IllegalArgumentException.class, () -> Validation.number("0", "주유량", true));
        assertThrows(IllegalArgumentException.class, () -> Validation.number("-1", "주행거리", false));
        assertThrows(IllegalArgumentException.class, () -> Validation.number("abc", "주행거리", false));
    }

    @Test
    public void money_isWholeWonUpToOneBillion() {
        assertEquals(80000, Validation.money("80000"));
        assertThrows(IllegalArgumentException.class, () -> Validation.money("1.5"));
        assertThrows(IllegalArgumentException.class, () -> Validation.money("1000000001"));
    }

    @Test
    public void intervalMonths_blankMeansNone() {
        assertNull(Validation.intervalMonths(""));
        assertEquals(Integer.valueOf(6), Validation.intervalMonths("6"));
        assertThrows(IllegalArgumentException.class, () -> Validation.intervalMonths("0"));
        assertThrows(IllegalArgumentException.class, () -> Validation.intervalMonths("six"));
    }

    @Test
    public void modelYear_zeroMeansUnknown_otherwiseRealisticRange() {
        assertEquals(0, Validation.modelYear(0));
        assertEquals(2023, Validation.modelYear(2023));
        assertThrows(IllegalArgumentException.class, () -> Validation.modelYear(1800));
        assertThrows(IllegalArgumentException.class, () -> Validation.modelYear(java.time.LocalDate.now().getYear() + 2));
    }

    @Test
    public void everyBrandWithModelSuggestions_existsInCatalog() {
        for (String brand : VehicleModels.brandsWithModels()) {
            org.junit.Assert.assertTrue(brand, Catalog.BRANDS.contains(brand));
        }
        assertEquals(0, VehicleModels.forBrand("ferrari").length); // 목록이 없으면 직접 입력
    }

    @Test
    public void entry_allowsBlankPlaceAndAddressForEveryLocationType() {
        for (RecordType type : RecordType.values()) {
            Entry e = validEntry(type);
            e.place = "   ";
            e.address = "";
            Validation.entry(e);
            assertEquals("", e.place);
            assertEquals("", e.address);
        }
    }

    @Test
    public void entry_requiresTypeSpecificFields() {
        Entry fuel = validEntry(RecordType.FUEL);
        fuel.liters = 0;
        assertThrows(IllegalArgumentException.class, () -> Validation.entry(fuel));

        Entry maintenance = validEntry(RecordType.MAINTENANCE);
        maintenance.item = " ";
        assertThrows(IllegalArgumentException.class, () -> Validation.entry(maintenance));

        Entry memo = validEntry(RecordType.DRIVE_MEMO);
        memo.text = "";
        assertThrows(IllegalArgumentException.class, () -> Validation.entry(memo));

        Entry unknown = validEntry(RecordType.FUEL);
        unknown.type = "unknownRecords";
        assertThrows(IllegalArgumentException.class, () -> Validation.entry(unknown));
    }

    private static Entry validEntry(RecordType type) {
        Entry e = TestData.entry(type, "2026-10-22", 1000);
        e.liters = 40;
        e.item = "브레이스";
        e.text = "내용";
        return e;
    }
}
