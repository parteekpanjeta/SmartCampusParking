package service;

import dao.ParkingDAO;
import dao.ParkingExitDAO;
import exception.ParkingFullException;
import exception.VehicleNotFoundException;

import java.sql.SQLException;

/** {@link ParkingStore} backed by the MySQL DAOs. */
public class DatabaseParkingStore implements ParkingStore {

    private final ParkingDAO parkingDAO = new ParkingDAO();
    private final ParkingExitDAO exitDAO = new ParkingExitDAO();

    @Override
    public void recordEntry(String vehicleNumber)
            throws SQLException, VehicleNotFoundException, ParkingFullException {
        String dbSlot = parkingDAO.allocateParkingByRegistration(vehicleNumber);
        System.out.println("Database slot recorded: " + dbSlot);
    }

    @Override
    public boolean recordExit(String vehicleNumber) throws SQLException {
        return exitDAO.exitVehicle(vehicleNumber);
    }
}
