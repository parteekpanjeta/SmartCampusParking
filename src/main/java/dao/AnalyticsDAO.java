package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import database.DatabaseConnection;
import database.Sql;
import model.VehicleType;

/** Aggregate queries for the dashboard and the reports page. */
public class AnalyticsDAO {

    /** Headline numbers for the dashboard cards. */
    public Map<String, Object> dashboardStats() throws SQLException {
        Map<String, Object> stats = new LinkedHashMap<>();
        try (Connection con = DatabaseConnection.getConnection()) {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COUNT(*), COALESCE(SUM(status = 'AVAILABLE'), 0), "
                            + "COALESCE(SUM(status = 'OCCUPIED'), 0) FROM parking_slots");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                stats.put("totalSlots", rs.getInt(1));
                stats.put("availableSlots", rs.getInt(2));
                stats.put("occupiedSlots", rs.getInt(3));
            }
            stats.put("totalStudents", count(con, "SELECT COUNT(*) FROM students"));
            stats.put("totalStaff", count(con, "SELECT COUNT(*) FROM staff"));
            stats.put("totalVehicles", count(con, "SELECT COUNT(*) FROM vehicles"));
            stats.put("todayEntries", count(con,
                    "SELECT COUNT(*) FROM parking_records WHERE DATE(entry_time) = CURDATE()"));
            stats.put("todayExits", count(con,
                    "SELECT COUNT(*) FROM parking_records WHERE DATE(exit_time) = CURDATE()"));
        }
        return stats;
    }

    /** Slot totals per owner type and vehicle type (drives "available parking" bars). */
    public List<Map<String, Object>> slotGroups() throws SQLException {
        String sql = "SELECT owner_type, vehicle_type, COUNT(*) AS total, "
                + "SUM(status = 'AVAILABLE') AS available, SUM(status = 'OCCUPIED') AS occupied "
                + "FROM parking_slots GROUP BY owner_type, vehicle_type ORDER BY owner_type, vehicle_type";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                VehicleType type = VehicleType.fromDbValue(rs.getString("vehicle_type"));
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("ownerType", rs.getString("owner_type"));
                row.put("vehicleType", type.name());
                row.put("vehicleTypeLabel", type.toString());
                row.put("total", rs.getInt("total"));
                row.put("available", rs.getInt("available"));
                row.put("occupied", rs.getInt("occupied"));
                rows.add(row);
            }
        }
        return rows;
    }

    /** Registered vehicles per category. */
    public List<Map<String, Object>> vehicleCategories() throws SQLException {
        String sql = "SELECT vehicle_type, COUNT(*) FROM vehicles GROUP BY vehicle_type ORDER BY vehicle_type";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                VehicleType type = VehicleType.fromDbValue(rs.getString(1));
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("vehicleType", type.name());
                row.put("label", type.toString());
                row.put("count", rs.getInt(2));
                rows.add(row);
            }
        }
        return rows;
    }

    /** The latest entries and exits, newest first. */
    public List<Map<String, Object>> recentActivity(int limit) throws SQLException {
        String base = "FROM parking_records pr JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "JOIN parking_slots ps ON pr.slot_id = ps.slot_id ";
        String sql = "(SELECT 'ENTRY' AS event, v.registration_no, ps.slot_number, pr.entry_time AS event_time "
                + base + ") UNION ALL "
                + "(SELECT 'EXIT', v.registration_no, ps.slot_number, pr.exit_time "
                + base + "WHERE pr.exit_time IS NOT NULL) "
                + "ORDER BY event_time DESC LIMIT " + limit;
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("event", rs.getString("event"));
                row.put("registrationNo", rs.getString("registration_no"));
                row.put("slotNumber", rs.getString("slot_number"));
                row.put("time", Sql.isoTimestamp(rs, "event_time"));
                rows.add(row);
            }
        }
        return rows;
    }

    /** Entries and exits per day for the last {@code days} days (today included), oldest first. */
    public List<Map<String, Object>> dailyTraffic(int days) throws SQLException {
        Map<LocalDate, int[]> byDay = new LinkedHashMap<>();
        try (Connection con = DatabaseConnection.getConnection()) {
            LocalDate today;
            try (PreparedStatement ps = con.prepareStatement("SELECT CURDATE()");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                today = rs.getDate(1).toLocalDate();
            }
            for (int i = days - 1; i >= 0; i--) {
                byDay.put(today.minusDays(i), new int[2]);
            }
            fillDays(con, "SELECT DATE(entry_time), COUNT(*) FROM parking_records "
                    + "WHERE entry_time >= CURDATE() - INTERVAL " + (days - 1) + " DAY GROUP BY DATE(entry_time)",
                    byDay, 0);
            fillDays(con, "SELECT DATE(exit_time), COUNT(*) FROM parking_records "
                    + "WHERE exit_time >= CURDATE() - INTERVAL " + (days - 1) + " DAY GROUP BY DATE(exit_time)",
                    byDay, 1);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<LocalDate, int[]> e : byDay.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", e.getKey().toString());
            row.put("entries", e.getValue()[0]);
            row.put("exits", e.getValue()[1]);
            rows.add(row);
        }
        return rows;
    }

    /** Number of entries for each hour of the day (index 0-23). */
    public int[] entriesByHour() throws SQLException {
        int[] hours = new int[24];
        String sql = "SELECT HOUR(entry_time), COUNT(*) FROM parking_records GROUP BY HOUR(entry_time)";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                hours[rs.getInt(1)] = rs.getInt(2);
            }
        }
        return hours;
    }

    /** The vehicles that parked most often. */
    public List<Map<String, Object>> topVehicles(int limit) throws SQLException {
        String sql = "SELECT v.registration_no, COALESCE(s.name, st.name, v.owner_name) AS owner_name, "
                + "COUNT(*) AS visits, "
                + "SUM(TIMESTAMPDIFF(MINUTE, pr.entry_time, COALESCE(pr.exit_time, NOW()))) AS total_minutes "
                + "FROM parking_records pr JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "LEFT JOIN students s ON v.student_id = s.student_id "
                + "LEFT JOIN staff st ON v.staff_id = st.staff_id "
                + "GROUP BY v.registration_no, owner_name ORDER BY visits DESC, v.registration_no LIMIT " + limit;
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("registrationNo", rs.getString("registration_no"));
                row.put("ownerName", rs.getString("owner_name"));
                row.put("visits", rs.getInt("visits"));
                row.put("totalMinutes", rs.getLong("total_minutes"));
                rows.add(row);
            }
        }
        return rows;
    }

    /** Totals and duration statistics over all parking records. */
    public Map<String, Object> durationStats() throws SQLException {
        String sql = "SELECT COUNT(*), COALESCE(SUM(status = 'COMPLETED'), 0), COALESCE(SUM(status = 'ACTIVE'), 0), "
                + "COALESCE(AVG(CASE WHEN status = 'COMPLETED' "
                + "THEN TIMESTAMPDIFF(MINUTE, entry_time, exit_time) END), 0), "
                + "COALESCE(MAX(CASE WHEN status = 'COMPLETED' "
                + "THEN TIMESTAMPDIFF(MINUTE, entry_time, exit_time) END), 0) FROM parking_records";
        Map<String, Object> stats = new LinkedHashMap<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            stats.put("totalRecords", rs.getInt(1));
            stats.put("completed", rs.getInt(2));
            stats.put("active", rs.getInt(3));
            stats.put("averageMinutes", Math.round(rs.getDouble(4)));
            stats.put("longestMinutes", rs.getLong(5));
        }
        return stats;
    }

    private static int count(Connection con, String sql) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void fillDays(Connection con, String sql, Map<LocalDate, int[]> byDay, int index)
            throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int[] counts = byDay.get(rs.getDate(1).toLocalDate());
                if (counts != null) {
                    counts[index] = rs.getInt(2);
                }
            }
        }
    }
}
