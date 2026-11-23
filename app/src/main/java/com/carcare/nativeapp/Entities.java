package com.carcare.nativeapp;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

public final class Entities {
    private Entities() {}
    @Entity(tableName = "vehicles")
    public static class Vehicle {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String name = "내 차량";
        @NonNull public String model = "";
        @NonNull public String logo = "bmw";
        public double odometer;
        @NonNull public String registrationDate = "";
        @NonNull public String unit = "km";
        @NonNull public String theme = "system";
    }
    @Entity(tableName = "entries", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Vehicle.class, parentColumns = "id", childColumns = "vehicleId", onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"vehicleId", "date"}))
    public static class Entry {
        @NonNull public String vehicleId = "";
        @NonNull public String id = "";
        @NonNull public String type = "";
        @NonNull public String date = "";
        public double odometer;
        public double liters;
        public long cost;
        @NonNull public String item = "";
        @NonNull public String fuelType = "premium";
        @NonNull public String category = "기타";
        @NonNull public String severity = "low";
        public boolean resolved;
        @NonNull public String text = "";
        // Both location fields are optional; an empty string is a valid stored value.
        @NonNull public String place = "";
        @NonNull public String address = "";
        @NonNull public String maintenanceId = "";
        // Preserve legacy coordinates and merged IDs without invoking any location service.
        @NonNull public String extraJson = "{}";
    }
    @Entity(tableName = "rules", primaryKeys = {"vehicleId", "id"},
        foreignKeys = @ForeignKey(entity = Vehicle.class, parentColumns = "id", childColumns = "vehicleId", onDelete = ForeignKey.CASCADE),
        indices = @Index("vehicleId"))
    public static class Rule {
        @NonNull public String vehicleId = "";
        @NonNull public String id = "";
        @NonNull public String item = "";
        public Double intervalKm;
        public Integer intervalMonths;
        public boolean enabled = true;
        public int orderIndex;
    }
    @Entity(tableName = "preferences")
    public static class Preferences {
        @PrimaryKey public int id = 1;
        @NonNull public String currentVehicleId = "";
        @NonNull public String unit = "km";
        @NonNull public String theme = "system";
    }
}
