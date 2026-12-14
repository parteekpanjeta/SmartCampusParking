package service;

import dao.ParkingDAO;
import dao.ParkingSlotDAO;
import dao.VehicleDAO;
import model.Vehicle;
import model.VehicleType;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import database.DatabaseConnection;

/**
 * Loads the persistent state (vehicles, active parkings, slot capacity) into the in-memory
 * services and turns on write-through saving. Shared by the console app and the web server.
 */
public final class DatabaseSync {

    /** What was loaded. */
    public static final class Result {
        private final int vehicles;
        private final int restoredParkings;

        Result(int vehicles, int restoredParkings) {
            this.vehicles = vehicles;
            this.restoredParkings = restoredParkings;
        }

        public int getVehicles() {
            return vehicles;
        }

        public int getRestoredParkings() {
            return restoredParkings;
        }
    }

    private DatabaseSync() {
    }

    /** @throws SQLException if the database cannot be reached or read; nothing is switched on then */
    public static Result load(VehicleService vehicleService, ParkingService parkingService)
            throws SQLException {

        try (Connection ignored = DatabaseConnection.getConnection()) {
            // connection test only
        }

        List<Vehicle> vehicles = new VehicleDAO().findAll();
        List<String> active = new ParkingDAO().findActiveRegistrationNumbers();
        Map<VehicleType, Integer> capacity = new ParkingSlotDAO().countByVehicleType();

        for (Vehicle vehicle : vehicles) {
            vehicleService.registerVehicle(vehicle, false);
        }
        for (Map.Entry<VehicleType, Integer> entry : capacity.entrySet()) {
            parkingService.ensureCapacity(entry.getKey(), entry.getValue());
        }

        int restored = 0;
        for (String number : active) {
            Vehicle vehicle = vehicleService.searchByVehicleNumber(number);
            if (vehicle != null && parkingService.restoreActiveParking(vehicle)) {
                restored++;
            }
        }

        parkingService.setParkingStore(new DatabaseParkingStore());
        return new Result(vehicles.size(), restored);
    }
}
