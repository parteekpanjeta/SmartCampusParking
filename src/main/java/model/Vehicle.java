package model;

import java.util.Locale;

public abstract class Vehicle implements Comparable<Vehicle> {

    public static final String OWNER_STUDENT = "STUDENT";
    public static final String OWNER_STAFF = "STAFF";

    // Private data members (Encapsulation)
    private final String vehicleNumber;
    private final String ownerName;
    // Historically "studentId"; for staff vehicles it holds the staff id.
    private final String studentId;
    private String ownerType = OWNER_STUDENT;

    public Vehicle(String vehicleNumber, String ownerName, String studentId) {
        if (vehicleNumber == null || vehicleNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Vehicle number cannot be empty.");
        }
        this.vehicleNumber = vehicleNumber.trim().toUpperCase(Locale.ROOT);
        this.ownerName = ownerName;
        this.studentId = studentId;
    }

    public String getVehicleNumber() {
        return vehicleNumber;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getStudentId() {
        return studentId;
    }

    /** Same value as {@link #getStudentId()}, named for both owner kinds. */
    public String getOwnerId() {
        return studentId;
    }

    public String getOwnerType() {
        return ownerType;
    }

    public void setOwnerType(String ownerType) {
        if (!OWNER_STUDENT.equals(ownerType) && !OWNER_STAFF.equals(ownerType)) {
            throw new IllegalArgumentException("Owner type must be STUDENT or STAFF.");
        }
        this.ownerType = ownerType;
    }

    // Abstract method (Abstraction)
    public abstract VehicleType getVehicleType();

    @Override
    public int compareTo(Vehicle other) {
        return vehicleNumber.compareTo(other.vehicleNumber);
    }

    // Vehicles are identified by their registration number.
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Vehicle)) {
            return false;
        }
        return vehicleNumber.equals(((Vehicle) o).vehicleNumber);
    }

    @Override
    public int hashCode() {
        return vehicleNumber.hashCode();
    }

    public void displayDetails() {
        System.out.println("Vehicle Number: " + vehicleNumber);
        System.out.println("Owner Name: " + ownerName);
        System.out.println((OWNER_STAFF.equals(ownerType) ? "Staff ID: " : "Student ID: ")
                + studentId);
        System.out.println("Vehicle Type: " + getVehicleType());
    }
}
