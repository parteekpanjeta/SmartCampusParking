package model;

public class Car extends Vehicle {

    public Car(String vehicleNumber, String ownerName, String studentId) {

        super(vehicleNumber, ownerName, studentId);

    }

    @Override
    public VehicleType getVehicleType() {

        return VehicleType.CAR;

    }
}
