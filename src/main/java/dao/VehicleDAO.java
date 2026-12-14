package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import database.DatabaseConnection;
import database.Sql;
import model.Vehicle;
import model.VehicleFactory;
import model.VehicleType;

public class VehicleDAO {

    public boolean registerStudentVehicle(String registrationNo, String ownerName,
                                          int studentId, VehicleType type) throws SQLException {
        return insert(registrationNo, ownerName, Vehicle.OWNER_STUDENT, studentId, type);
    }

    /** Inserts with a caller-owned connection, so student and vehicle can commit together. */
    public boolean registerStudentVehicle(Connection con, String registrationNo, String ownerName,
                                          int studentId, VehicleType type) throws SQLException {
        return insert(con, registrationNo, ownerName, Vehicle.OWNER_STUDENT, studentId, type);
    }

    public boolean registerStaffVehicle(String registrationNo, String ownerName,
                                        int staffId, VehicleType type) throws SQLException {
        return insert(registrationNo, ownerName, Vehicle.OWNER_STAFF, staffId, type);
    }

    /** Inserts with a caller-owned connection, so staff and vehicle can commit together. */
    public boolean registerStaffVehicle(Connection con, String registrationNo, String ownerName,
                                        int staffId, VehicleType type) throws SQLException {
        return insert(con, registrationNo, ownerName, Vehicle.OWNER_STAFF, staffId, type);
    }

    private boolean insert(String registrationNo, String ownerName, String ownerType,
                           int ownerId, VehicleType type) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection()) {
            return insert(con, registrationNo, ownerName, ownerType, ownerId, type);
        }
    }

    private boolean insert(Connection con, String registrationNo, String ownerName, String ownerType,
                           int ownerId, VehicleType type) throws SQLException {
        boolean student = Vehicle.OWNER_STUDENT.equals(ownerType);
        String sql = "INSERT INTO vehicles "
                + "(registration_no, owner_name, owner_type, student_id, staff_id, vehicle_type) "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, registrationNo);
            ps.setString(2, ownerName);
            ps.setString(3, ownerType);
            if (student) {
                ps.setInt(4, ownerId);
                ps.setNull(5, java.sql.Types.INTEGER);
            } else {
                ps.setNull(4, java.sql.Types.INTEGER);
                ps.setInt(5, ownerId);
            }
            // The DB stores codes (CAR / BIKE / ELECTRIC), not display names.
            ps.setString(6, type.getDbCode());
            return ps.executeUpdate() > 0;
        }
    }

    /** Loads every registered vehicle so the in-memory registry survives restarts. */
    public List<Vehicle> findAll() throws SQLException {
        String sql = "SELECT registration_no, owner_name, owner_type, student_id, staff_id, "
                + "vehicle_type FROM vehicles ORDER BY vehicle_id";
        List<Vehicle> vehicles = new ArrayList<>();

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String ownerType = rs.getString("owner_type");
                int ownerId = Vehicle.OWNER_STAFF.equalsIgnoreCase(ownerType)
                        ? rs.getInt("staff_id") : rs.getInt("student_id");
                try {
                    vehicles.add(VehicleFactory.create(
                            VehicleType.fromDbValue(rs.getString("vehicle_type")),
                            rs.getString("registration_no"),
                            rs.getString("owner_name"),
                            String.valueOf(ownerId),
                            ownerType.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    System.out.println("Skipping vehicle " + rs.getString("registration_no")
                            + ": " + e.getMessage());
                }
            }
        }
        return vehicles;
    }

    /**
     * Deletes a vehicle. Throws SQLIntegrityConstraintViolationException when the
     * vehicle still has parking history (history is never deleted).
     */
    public boolean deleteByRegistrationNo(String registrationNo) throws SQLException {
        String sql = "DELETE FROM vehicles WHERE registration_no = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, registrationNo);
            return ps.executeUpdate() > 0;
        }
    }

    private static final String DETAIL_SELECT =
            "SELECT v.registration_no, v.vehicle_type, v.owner_type, "
                    + "COALESCE(v.student_id, v.staff_id) AS owner_id, "
                    + "COALESCE(s.name, st.name, v.owner_name) AS owner_name, "
                    + "EXISTS (SELECT 1 FROM parking_records pr WHERE pr.vehicle_id = v.vehicle_id "
                    + "AND pr.status = 'ACTIVE') AS parked "
                    + "FROM vehicles v "
                    + "LEFT JOIN students s ON v.student_id = s.student_id "
                    + "LEFT JOIN staff st ON v.staff_id = st.staff_id ";

    /**
     * Read model for the vehicle list. All filters are optional.
     *
     * @param query     matches registration number or owner name
     * @param type      vehicle category
     * @param ownerType STUDENT or STAFF
     */
    public List<Map<String, Object>> search(String query, VehicleType type, String ownerType)
            throws SQLException {
        StringBuilder sql = new StringBuilder(DETAIL_SELECT).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (query != null && !query.isEmpty()) {
            sql.append("AND (v.registration_no LIKE ? OR COALESCE(s.name, st.name, v.owner_name) LIKE ?) ");
            String like = Sql.contains(query);
            params.add(like);
            params.add(like);
        }
        if (type != null) {
            sql.append("AND v.vehicle_type = ? ");
            params.add(type.getDbCode());
        }
        if (ownerType != null) {
            sql.append("AND v.owner_type = ? ");
            params.add(ownerType);
        }
        sql.append("ORDER BY v.vehicle_id DESC");

        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(detailRow(rs));
                }
            }
        }
        return rows;
    }

    /** @return the vehicle's details, or null if it is not registered */
    public Map<String, Object> findDetails(String registrationNo) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(DETAIL_SELECT + "WHERE v.registration_no = ?")) {
            ps.setString(1, registrationNo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? detailRow(rs) : null;
            }
        }
    }

    /** @return false when the vehicle does not exist */
    public boolean update(String registrationNo, String ownerName, String ownerType,
                          int ownerId, VehicleType type) throws SQLException {
        boolean student = Vehicle.OWNER_STUDENT.equals(ownerType);
        String sql = "UPDATE vehicles SET owner_name = ?, owner_type = ?, student_id = ?, "
                + "staff_id = ?, vehicle_type = ? WHERE registration_no = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, ownerName);
            ps.setString(2, ownerType);
            if (student) {
                ps.setInt(3, ownerId);
                ps.setNull(4, java.sql.Types.INTEGER);
            } else {
                ps.setNull(3, java.sql.Types.INTEGER);
                ps.setInt(4, ownerId);
            }
            ps.setString(5, type.getDbCode());
            ps.setString(6, registrationNo);
            ps.executeUpdate();
        }
        return findDetails(registrationNo) != null;
    }

    private static Map<String, Object> detailRow(ResultSet rs) throws SQLException {
        VehicleType type = VehicleType.fromDbValue(rs.getString("vehicle_type"));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("registrationNo", rs.getString("registration_no"));
        row.put("vehicleType", type.name());
        row.put("vehicleTypeLabel", type.toString());
        row.put("ownerType", rs.getString("owner_type"));
        row.put("ownerId", rs.getInt("owner_id"));
        row.put("ownerName", rs.getString("owner_name"));
        row.put("parked", rs.getBoolean("parked"));
        return row;
    }
}
