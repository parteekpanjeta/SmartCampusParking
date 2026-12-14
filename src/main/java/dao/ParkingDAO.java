package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import database.DatabaseConnection;
import exception.ParkingFullException;
import exception.VehicleNotFoundException;

public class ParkingDAO {

    /** Allocates a slot for the vehicle with the given registration number; returns the slot number. */
    public String allocateParkingByRegistration(String registrationNo)
            throws SQLException, VehicleNotFoundException, ParkingFullException {

        int vehicleId;
        String sql = "SELECT vehicle_id FROM vehicles WHERE registration_no = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, registrationNo);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new VehicleNotFoundException(
                            "Vehicle " + registrationNo + " is not registered in the database.");
                }
                vehicleId = rs.getInt(1);
            }
        }
        return allocateParking(vehicleId);
    }

    /** Allocates a slot for the vehicle id; returns the slot number. */
    public String allocateParking(int vehicleId)
            throws SQLException, VehicleNotFoundException, ParkingFullException {

        Connection con = null;
        try {
            con = DatabaseConnection.getConnection();
            con.setAutoCommit(false);

            // Step 1: lock the vehicle row so two requests for the same vehicle are serialized.
            String ownerType;
            String vehicleType;
            String vehicleSql = "SELECT owner_type, vehicle_type "
                    + "FROM vehicles WHERE vehicle_id = ? FOR UPDATE";
            try (PreparedStatement ps = con.prepareStatement(vehicleSql)) {
                ps.setInt(1, vehicleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new VehicleNotFoundException("Vehicle not found!");
                    }
                    ownerType = rs.getString("owner_type");
                    vehicleType = rs.getString("vehicle_type");
                }
            }

            // Step 2: refuse a second active parking (safe now that the vehicle row is locked).
            String checkSql = "SELECT record_id FROM parking_records "
                    + "WHERE vehicle_id = ? AND status = 'ACTIVE'";
            try (PreparedStatement ps = con.prepareStatement(checkSql)) {
                ps.setInt(1, vehicleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new SQLException("Vehicle already has active parking!");
                    }
                }
            }

            // Step 3: find a free slot of the right owner/vehicle type.
            int slotId;
            String slotNumber;
            String slotSql = "SELECT slot_id, slot_number FROM parking_slots "
                    + "WHERE owner_type = ? AND vehicle_type = ? AND status = 'AVAILABLE' "
                    + "ORDER BY slot_id LIMIT 1 FOR UPDATE";
            try (PreparedStatement ps = con.prepareStatement(slotSql)) {
                ps.setString(1, ownerType);
                ps.setString(2, vehicleType);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new ParkingFullException(
                                "No parking slot available in the database! "
                                        + "Vehicle added to the waiting list.");
                    }
                    slotId = rs.getInt("slot_id");
                    slotNumber = rs.getString("slot_number");
                }
            }

            // Step 4: occupy the slot (guarded so we never double-book it).
            String updateSql = "UPDATE parking_slots SET status = 'OCCUPIED' "
                    + "WHERE slot_id = ? AND status = 'AVAILABLE'";
            try (PreparedStatement ps = con.prepareStatement(updateSql)) {
                ps.setInt(1, slotId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Parking slot was taken by another request!");
                }
            }

            // Step 5: create the parking record.
            String insertSql = "INSERT INTO parking_records (vehicle_id, slot_id, status) "
                    + "VALUES (?, ?, 'ACTIVE')";
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                ps.setInt(1, vehicleId);
                ps.setInt(2, slotId);
                ps.executeUpdate();
            }

            con.commit();
            return slotNumber;

        } catch (SQLException | VehicleNotFoundException | ParkingFullException
                 | RuntimeException e) {
            rollbackQuietly(con, e);
            throw e;
        } finally {
            closeQuietly(con);
        }
    }

    /** Registration numbers of every vehicle that is currently parked according to the database. */
    public List<String> findActiveRegistrationNumbers() throws SQLException {
        String sql = "SELECT v.registration_no FROM parking_records pr "
                + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "WHERE pr.status = 'ACTIVE' ORDER BY pr.entry_time";
        List<String> numbers = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                numbers.add(rs.getString(1));
            }
        }
        return numbers;
    }

    static void rollbackQuietly(Connection con, Exception original) {
        if (con == null) {
            return;
        }
        try {
            con.rollback();
        } catch (SQLException rollbackError) {
            // Keep the original failure as the primary error.
            original.addSuppressed(rollbackError);
        }
    }

    static void closeQuietly(Connection con) {
        if (con == null) {
            return;
        }
        try {
            con.setAutoCommit(true);
        } catch (SQLException ignored) {
            // connection is being closed anyway
        }
        try {
            con.close();
        } catch (SQLException ignored) {
            // nothing more to do
        }
    }
}
