package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import database.DatabaseConnection;
import database.Sql;
import model.Staff;

public class StaffDAO {

    private static final String SELECT =
            "SELECT t.staff_id, t.name, t.employee_id, t.department, COUNT(v.vehicle_id) AS vehicle_count "
                    + "FROM staff t LEFT JOIN vehicles v ON v.staff_id = t.staff_id ";
    private static final String GROUP = " GROUP BY t.staff_id, t.name, t.employee_id, t.department ";

    public int registerStaff(String name, String employeeId,
                               String department) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection()) {
            return registerStaff(con, name, employeeId, department);
        }
    }

    /** Inserts using a caller-owned connection, allowing staff and vehicle to share a transaction. */
    public int registerStaff(Connection con, String name, String employeeId,
                             String department) throws SQLException {
        String sql = "INSERT INTO staff (name, employee_id, department) VALUES (?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, employeeId);
            ps.setString(3, department);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }

        throw new SQLException("Staff registration failed.");
    }

    /** All rows, newest first; {@code query} (optional) matches name, id code or department. */
    public List<Staff> findAll(String query) throws SQLException {
        boolean filter = query != null && !query.isEmpty();
        String sql = SELECT
                + (filter ? "WHERE t.name LIKE ? OR t.employee_id LIKE ? OR t.department LIKE ? " : "")
                + GROUP + "ORDER BY t.staff_id DESC";
        List<Staff> rows = new ArrayList<>();
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (filter) {
                String like = Sql.contains(query);
                ps.setString(1, like);
                ps.setString(2, like);
                ps.setString(3, like);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(map(rs));
                }
            }
        }
        return rows;
    }

    public Staff findById(int id) throws SQLException {
        String sql = SELECT + "WHERE t.staff_id = ?" + GROUP;
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** @return false when no row has this id */
    public boolean update(int id, String name, String employeeId, String department) throws SQLException {
        if (findById(id) == null) {
            return false;
        }
        String sql = "UPDATE staff SET name = ?, employee_id = ?, department = ? WHERE staff_id = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, employeeId);
            ps.setString(3, department);
            ps.setInt(4, id);
            ps.executeUpdate();
            return true;
        }
    }

    /** Throws SQLIntegrityConstraintViolationException while vehicles still belong to this row. */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM staff WHERE staff_id = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private static Staff map(ResultSet rs) throws SQLException {
        return new Staff(rs.getInt("staff_id"), rs.getString("name"),
                rs.getString("employee_id"), rs.getString("department"),
                rs.getInt("vehicle_count"));
    }
}
