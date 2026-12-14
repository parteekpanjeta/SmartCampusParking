package model;

public class ElectricCar extends Vehicle {

    public ElectricCar(String vehicleNumber, String ownerName, String studentId) {
        super(vehicleNumber, ownerName, studentId);
    }

    @Override
    public VehicleType getVehicleType() {
        return VehicleType.ELECTRIC_CAR;
    }
}
