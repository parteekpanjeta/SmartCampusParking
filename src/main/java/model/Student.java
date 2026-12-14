package model;

public class Student {

    private final int id;
    private final String name;
    private final String enrollmentNo;
    private final String department;
    private final int vehicleCount;

    public Student(int id, String name, String enrollmentNo, String department, int vehicleCount) {
        this.id = id;
        this.name = name;
        this.enrollmentNo = enrollmentNo;
        this.department = department;
        this.vehicleCount = vehicleCount;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEnrollmentNo() {
        return enrollmentNo;
    }

    public String getDepartment() {
        return department;
    }

    public int getVehicleCount() {
        return vehicleCount;
    }
}
