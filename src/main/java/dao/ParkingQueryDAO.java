package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import database.DatabaseConnection;
import database.Sql;
import model.VehicleType;

/** Read-only parking queries (active parking and history) used by the web layer. */
public class ParkingQueryDAO {

    private static final String HISTORY_SELECT =
            "SELECT pr.record_id, v.registration_no, "
                    + "COALESCE(s.name, st.name, v.owner_name) AS owner_name, "
                    + "v.owner_type, v.vehicle_type, ps.slot_number, pr.entry_time, pr.exit_time, "
                    + "TIMESTAMPDIFF(MINUTE, pr.entry_time, COALESCE(pr.exit_time, NOW())) AS duration_minutes, "
                    + "pr.status "
                    + "FROM parking_records pr "
                    + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                    + "JOIN parking_slots ps ON pr.slot_id = ps.slot_id "
                    + "LEFT JOIN students s ON v.student_id = s.student_id "
                    + "LEFT JOIN staff st ON v.staff_id = st.staff_id ";

    /** Vehicles that are parked right now, longest-parked first. */
    public List<Map<String, Object>> findActiveParking() throws SQLException {
        return query(HISTORY_SELECT + "WHERE pr.status = 'ACTIVE' ORDER BY pr.entry_time ASC",
                new ArrayList<Object>());
    }

    /**
     * Parking history, newest first. All filters are optional.
     *
     * @param query matches registration number, owner name or slot number
     * @param status ACTIVE or COMPLETED
     */
    public List<Map<String, Object>> searchHistory(String query, String status, VehicleType type,
                                                   LocalDate from, LocalDate to, int limit)
            throws SQLException {
        StringBuilder sql = new StringBuilder(HISTORY_SELECT).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (query != null && !query.isEmpty()) {
            sql.append("AND (v.registration_no LIKE ? OR COALESCE(s.name, st.name, v.owner_name) LIKE ? "
                    + "OR ps.slot_number LIKE ?) ");
            String like = Sql.contains(query);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (status != null) {
            sql.append("AND pr.status = ? ");
            params.add(status);
        }
        if (type != null) {
            sql.append("AND v.vehicle_type = ? ");
            params.add(type.getDbCode());
        }
        if (from != null) {
            sql.append("AND pr.entry_time >= ? ");
            params.add(Timestamp.valueOf(from.atStartOfDay()));
        }
        if (to != null) {
            sql.append("AND pr.entry_time < ? ");
            params.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        sql.append("ORDER BY pr.entry_time DESC, pr.record_id DESC LIMIT ").append(limit);
        return query(sql.toString(), params);
    }

    /** The vehicle's most recent parking record (active or completed), or null if it never parked. */
    public Map<String, Object> findLatestRecord(String registrationNo) throws SQLException {
        List<Object> params = new ArrayList<>();
        params.add(registrationNo);
        List<Map<String, Object>> rows = query(HISTORY_SELECT
                + "WHERE v.registration_no = ? ORDER BY pr.entry_time DESC, pr.record_id DESC LIMIT 1", params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** Slot number of the vehicle's active parking, or null when it is not parked. */
    public String findActiveSlotNumber(String registrationNo) throws SQLException {
        String sql = "SELECT ps.slot_number FROM parking_records pr "
                + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "JOIN parking_slots ps ON pr.slot_id = ps.slot_id "
                + "WHERE v.registration_no = ? AND pr.status = 'ACTIVE'";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, registrationNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private List<Map<String, Object>> query(String sql, List<Object> params) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    VehicleType type = VehicleType.fromDbValue(rs.getString("vehicle_type"));
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("recordId", rs.getInt("record_id"));
                    row.put("registrationNo", rs.getString("registration_no"));
                    row.put("ownerName", rs.getString("owner_name"));
                    row.put("ownerType", rs.getString("owner_type"));
                    row.put("vehicleType", type.name());
                    row.put("vehicleTypeLabel", type.toString());
                    row.put("slotNumber", rs.getString("slot_number"));
                    row.put("entryTime", Sql.isoTimestamp(rs, "entry_time"));
                    row.put("exitTime", Sql.isoTimestamp(rs, "exit_time"));
                    row.put("durationMinutes", rs.getLong("duration_minutes"));
                    row.put("status", rs.getString("status"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }
}
