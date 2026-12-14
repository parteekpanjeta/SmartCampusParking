package model;

public class Bike extends Vehicle {

    public Bike(String vehicleNumber, String ownerName, String studentId) {

        super(vehicleNumber, ownerName, studentId);

    }

    @Override
    public VehicleType getVehicleType() {

        return VehicleType.BIKE;

    }
}
