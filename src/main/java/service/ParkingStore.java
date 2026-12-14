package service;

import exception.ParkingFullException;
import exception.VehicleNotFoundException;

import java.sql.SQLException;

/**
 * Optional persistence hook for {@link ParkingService}. When a store is set, every park and
 * release is written through to it so the in-memory state and the database stay in step.
 */
public interface ParkingStore {

    /**
     * Persists a parking entry.
     *
     * @throws ParkingFullException if the persistent store has no free slot for the vehicle
     */
    void recordEntry(String vehicleNumber)
            throws SQLException, VehicleNotFoundException, ParkingFullException;

    /**
     * Persists a parking exit.
     *
     * @return false if the store had no active parking for this vehicle
     */
    boolean recordExit(String vehicleNumber) throws SQLException;
}
