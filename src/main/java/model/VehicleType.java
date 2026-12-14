package model;

import java.util.Locale;

public enum VehicleType {
    // displayName is what users see; dbCode is the value stored in MySQL.
    CAR("Car", "CAR"),
    BIKE("Bike", "BIKE"),
    ELECTRIC_CAR("Electric Car", "ELECTRIC");

    private final String displayName;
    private final String dbCode;

    VehicleType(String displayName, String dbCode) {
        this.displayName = displayName;
        this.dbCode = dbCode;
    }

    /** Value stored in the database ENUM columns (never the display name). */
    public String getDbCode() {
        return dbCode;
    }

    /** Accepts DB codes, enum names and display names ("ELECTRIC", "ELECTRIC_CAR", "Electric Car"). */
    public static VehicleType fromDbValue(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Vehicle type cannot be null.");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT)
                .replace(' ', '_').replace('-', '_');
        for (VehicleType type : values()) {
            if (type.name().equals(normalized) || type.dbCode.equals(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown vehicle type: " + value);
    }

    @Override
    public String toString() {
        return displayName;
    }
}
