package service;

import model.Vehicle;

import java.util.Comparator;

public final class VehicleComparators {

    public static final Comparator<Vehicle> BY_REGISTRATION_NUMBER =
            Comparator.comparing(Vehicle::getVehicleNumber);

    public static final Comparator<Vehicle> BY_OWNER_NAME =
            Comparator.comparing(
                            Vehicle::getOwnerName,
                            Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(BY_REGISTRATION_NUMBER);

    public static final Comparator<Vehicle> BY_VEHICLE_TYPE =
            Comparator.comparing(Vehicle::getVehicleType)
                    .thenComparing(BY_REGISTRATION_NUMBER);

    private VehicleComparators() {
    }
}
