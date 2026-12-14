package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import database.DatabaseConnection;
import model.VehicleType;

public class ParkingSlotDAO {

    // Display all parking slots
    public void displayAllSlots() throws SQLException {

        String sql = "SELECT * FROM parking_slots";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                System.out.println("Slot ID: " + rs.getInt("slot_id"));
                System.out.println("Slot Number: " + rs.getString("slot_number"));
                System.out.println("Zone: " + rs.getString("zone"));
                System.out.println("Vehicle Type: " + rs.getString("vehicle_type"));
                System.out.println("Status: " + rs.getString("status"));
                System.out.println("Owner Type: " + rs.getString("owner_type"));

                System.out.println("-------------------------");
            }
        }
    }

    // Count available parking slots
    public int getAvailableSlots(String ownerType, String vehicleType)
            throws SQLException {

        String sql = "SELECT COUNT(*) FROM parking_slots "
                   + "WHERE owner_type = ? "
                   + "AND vehicle_type = ? "
                   + "AND status = 'AVAILABLE'";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, ownerType);
            ps.setString(2, vehicleType);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }

        return 0;
    }

    /** Slots with the vehicle currently occupying them (null when free). All filters are optional. */
    public List<Map<String, Object>> findSlots(String status, String ownerType, VehicleType type)
            throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT ps.slot_id, ps.slot_number, ps.zone, ps.owner_type, ps.vehicle_type, ps.status, "
                        + "v.registration_no AS occupied_by "
                        + "FROM parking_slots ps "
                        + "LEFT JOIN parking_records pr ON pr.slot_id = ps.slot_id AND pr.status = 'ACTIVE' "
                        + "LEFT JOIN vehicles v ON v.vehicle_id = pr.vehicle_id WHERE 1 = 1 ");
        List<String> params = new ArrayList<>();
        if (status != null) {
            sql.append("AND ps.status = ? ");
            params.add(status);
        }
        if (ownerType != null) {
            sql.append("AND ps.owner_type = ? ");
            params.add(ownerType);
        }
        if (type != null) {
            sql.append("AND ps.vehicle_type = ? ");
            params.add(type.getDbCode());
        }
        sql.append("ORDER BY ps.zone, ps.slot_number");

        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    VehicleType vt = VehicleType.fromDbValue(rs.getString("vehicle_type"));
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("slotId", rs.getInt("slot_id"));
                    row.put("slotNumber", rs.getString("slot_number"));
                    row.put("zone", rs.getString("zone"));
                    row.put("ownerType", rs.getString("owner_type"));
                    row.put("vehicleType", vt.name());
                    row.put("vehicleTypeLabel", vt.toString());
                    row.put("status", rs.getString("status"));
                    row.put("occupiedBy", rs.getString("occupied_by"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    /** Inserts a new, available slot and returns its id. */
    public int addSlot(String slotNumber, String zone, String ownerType, VehicleType type)
            throws SQLException {
        String sql = "INSERT INTO parking_slots (slot_number, zone, owner_type, vehicle_type, status) "
                + "VALUES (?, ?, ?, ?, 'AVAILABLE')";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, slotNumber);
            ps.setString(2, zone);
            ps.setString(3, ownerType);
            ps.setString(4, type.getDbCode());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        throw new SQLException("Slot was not created.");
    }

    /** Total number of slots per vehicle type (all owner types together). */
    public Map<VehicleType, Integer> countByVehicleType() throws SQLException {
        Map<VehicleType, Integer> counts = new EnumMap<>(VehicleType.class);
        String sql = "SELECT vehicle_type, COUNT(*) FROM parking_slots GROUP BY vehicle_type";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                counts.put(VehicleType.fromDbValue(rs.getString(1)), rs.getInt(2));
            }
        }
        return counts;
    }
}
