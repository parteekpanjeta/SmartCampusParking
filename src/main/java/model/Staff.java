package model;

public class Staff {

    private final int id;
    private final String name;
    private final String employeeId;
    private final String department;
    private final int vehicleCount;

    public Staff(int id, String name, String employeeId, String department, int vehicleCount) {
        this.id = id;
        this.name = name;
        this.employeeId = employeeId;
        this.department = department;
        this.vehicleCount = vehicleCount;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public String getDepartment() {
        return department;
    }

    public int getVehicleCount() {
        return vehicleCount;
    }
}
