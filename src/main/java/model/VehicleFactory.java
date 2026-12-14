package model;

public final class VehicleFactory {

    private VehicleFactory() {
    }

    public static Vehicle create(VehicleType type, String vehicleNumber,
                                 String ownerName, String ownerId) {
        switch (type) {
            case CAR:
                return new Car(vehicleNumber, ownerName, ownerId);
            case BIKE:
                return new Bike(vehicleNumber, ownerName, ownerId);
            case ELECTRIC_CAR:
                return new ElectricCar(vehicleNumber, ownerName, ownerId);
            default:
                throw new IllegalArgumentException("Unsupported vehicle type: " + type);
        }
    }

    public static Vehicle create(VehicleType type, String vehicleNumber,
                                 String ownerName, String ownerId, String ownerType) {
        Vehicle vehicle = create(type, vehicleNumber, ownerName, ownerId);
        vehicle.setOwnerType(ownerType);
        return vehicle;
    }
}
