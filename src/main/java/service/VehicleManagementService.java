package service;

import dao.StaffDAO;
import dao.StudentDAO;
import dao.VehicleDAO;
import exception.BusinessRuleException;
import exception.BusinessRuleException.Kind;
import model.Staff;
import model.Student;
import model.Vehicle;
import model.VehicleFactory;
import model.VehicleType;

import database.DatabaseConnection;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Locale;

/**
 * Keeps the database and the in-memory registry in step when vehicles are registered,
 * changed or removed. Reuses {@link VehicleService}, the DAOs and the Vehicle classes.
 */
public class VehicleManagementService {

    private final VehicleService vehicleService;
    private final ParkingService parkingService;
    private final VehicleDAO vehicleDAO = new VehicleDAO();
    private final StudentDAO studentDAO = new StudentDAO();
    private final StaffDAO staffDAO = new StaffDAO();

    public VehicleManagementService(VehicleService vehicleService, ParkingService parkingService) {
        this.vehicleService = vehicleService;
        this.parkingService = parkingService;
    }

    public Vehicle register(String registrationNo, String ownerType, int ownerId,
                            VehicleType type, String ownerNameOverride)
            throws SQLException, BusinessRuleException {

        String number = normalize(registrationNo);
        if (vehicleService.searchByVehicleNumber(number) != null) {
            throw new BusinessRuleException(Kind.CONFLICT,
                    "Vehicle " + number + " is already registered.");
        }

        String ownerName = resolveOwnerName(ownerType, ownerId, ownerNameOverride);

        try {
            boolean inserted = Vehicle.OWNER_STAFF.equals(ownerType)
                    ? vehicleDAO.registerStaffVehicle(number, ownerName, ownerId, type)
                    : vehicleDAO.registerStudentVehicle(number, ownerName, ownerId, type);
            if (!inserted) {
                throw new SQLException("Vehicle was not inserted.");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new BusinessRuleException(Kind.CONFLICT,
                    "Vehicle " + number + " is already registered.");
        }

        Vehicle vehicle = VehicleFactory.create(type, number, ownerName,
                String.valueOf(ownerId), ownerType);
        vehicleService.registerVehicle(vehicle, false);
        return vehicle;
    }

    /** Registers a student and the student's first vehicle in one database transaction. */
    public int registerStudentWithVehicle(String name, String enrollmentNo, String department,
                                          String registrationNo, VehicleType type)
            throws SQLException, BusinessRuleException {
        return registerOwnerWithVehicle(Vehicle.OWNER_STUDENT, name, enrollmentNo,
                department, registrationNo, type);
    }

    /** Registers a staff member and the staff member's first vehicle in one database transaction. */
    public int registerStaffWithVehicle(String name, String employeeId, String department,
                                        String registrationNo, VehicleType type)
            throws SQLException, BusinessRuleException {
        return registerOwnerWithVehicle(Vehicle.OWNER_STAFF, name, employeeId,
                department, registrationNo, type);
    }

    private int registerOwnerWithVehicle(String ownerType, String name, String ownerCode,
                                         String department, String registrationNo, VehicleType type)
            throws SQLException, BusinessRuleException {
        String number = normalize(registrationNo);
        if (vehicleService.searchByVehicleNumber(number) != null) {
            throw new BusinessRuleException(Kind.CONFLICT,
                    "Vehicle " + number + " is already registered.");
        }

        int ownerId;
        try (Connection con = DatabaseConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                try {
                    ownerId = Vehicle.OWNER_STUDENT.equals(ownerType)
                            ? studentDAO.registerStudent(con, name, ownerCode, department)
                            : staffDAO.registerStaff(con, name, ownerCode, department);
                } catch (SQLIntegrityConstraintViolationException e) {
                    String duplicateOwner = Vehicle.OWNER_STUDENT.equals(ownerType)
                            ? "A student with enrollment number " + ownerCode + " already exists."
                            : "A staff member with employee ID " + ownerCode + " already exists.";
                    throw new BusinessRuleException(Kind.CONFLICT, duplicateOwner);
                }

                try {
                    boolean inserted = Vehicle.OWNER_STUDENT.equals(ownerType)
                            ? vehicleDAO.registerStudentVehicle(con, number, name, ownerId, type)
                            : vehicleDAO.registerStaffVehicle(con, number, name, ownerId, type);
                    if (!inserted) {
                        throw new SQLException("Vehicle was not inserted.");
                    }
                } catch (SQLIntegrityConstraintViolationException e) {
                    throw new BusinessRuleException(Kind.CONFLICT,
                            "Vehicle " + number + " is already registered.");
                }

                con.commit();
            } catch (SQLException | BusinessRuleException | RuntimeException e) {
                try {
                    con.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
        }

        Vehicle vehicle = VehicleFactory.create(type, number, name,
                String.valueOf(ownerId), ownerType);
        vehicleService.registerVehicle(vehicle, false);
        return ownerId;
    }

    public Vehicle update(String registrationNo, String ownerType, int ownerId,
                          VehicleType type, String ownerNameOverride)
            throws SQLException, BusinessRuleException {

        String number = normalize(registrationNo);
        if (vehicleDAO.findDetails(number) == null) {
            throw new BusinessRuleException(Kind.NOT_FOUND, "Vehicle " + number + " is not registered.");
        }
        if (parkingService.isParked(number)) {
            throw new BusinessRuleException(Kind.CONFLICT,
                    "Vehicle " + number + " is currently parked. Release it before changing its details.");
        }

        String ownerName = resolveOwnerName(ownerType, ownerId, ownerNameOverride);
        if (!vehicleDAO.update(number, ownerName, ownerType, ownerId, type)) {
            throw new BusinessRuleException(Kind.NOT_FOUND, "Vehicle " + number + " is not registered.");
        }

        Vehicle vehicle = VehicleFactory.create(type, number, ownerName,
                String.valueOf(ownerId), ownerType);
        vehicleService.updateVehicle(vehicle);
        return vehicle;
    }

    /**
     * Finds a registered vehicle: in memory first, then in the database (so a vehicle added by
     * another process is picked up). Returns null if it is not registered anywhere.
     */
    public Vehicle findRegistered(String registrationNo) throws SQLException {
        String number = normalize(registrationNo);
        Vehicle vehicle = vehicleService.searchByVehicleNumber(number);
        if (vehicle != null) {
            return vehicle;
        }
        java.util.Map<String, Object> details = vehicleDAO.findDetails(number);
        if (details == null) {
            return null;
        }
        vehicle = VehicleFactory.create(
                VehicleType.valueOf((String) details.get("vehicleType")), number,
                (String) details.get("ownerName"), String.valueOf(details.get("ownerId")),
                (String) details.get("ownerType"));
        vehicleService.updateVehicle(vehicle);
        return vehicle;
    }

    public void delete(String registrationNo) throws SQLException, BusinessRuleException {
        String number = normalize(registrationNo);
        if (vehicleDAO.findDetails(number) == null) {
            throw new BusinessRuleException(Kind.NOT_FOUND, "Vehicle " + number + " is not registered.");
        }
        if (parkingService.isParked(number)) {
            throw new BusinessRuleException(Kind.CONFLICT,
                    "Vehicle " + number + " is currently parked. Release it before deleting.");
        }
        try {
            vehicleDAO.deleteByRegistrationNo(number);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new BusinessRuleException(Kind.CONFLICT, "Vehicle " + number
                    + " has parking history, which is kept for the records, so it cannot be deleted.");
        }
        vehicleService.unregisterVehicle(number);
        parkingService.removeVehicleFromQueues(number);
    }

    private String resolveOwnerName(String ownerType, int ownerId, String override)
            throws SQLException, BusinessRuleException {
        String name;
        if (Vehicle.OWNER_STAFF.equals(ownerType)) {
            Staff staff = staffDAO.findById(ownerId);
            if (staff == null) {
                throw new BusinessRuleException(Kind.NOT_FOUND,
                        "Staff member with ID " + ownerId + " does not exist.");
            }
            name = staff.getName();
        } else {
            Student student = studentDAO.findById(ownerId);
            if (student == null) {
                throw new BusinessRuleException(Kind.NOT_FOUND,
                        "Student with ID " + ownerId + " does not exist.");
            }
            name = student.getName();
        }
        return override == null || override.trim().isEmpty() ? name : override.trim();
    }

    private static String normalize(String registrationNo) {
        return registrationNo.trim().toUpperCase(Locale.ROOT);
    }
}
