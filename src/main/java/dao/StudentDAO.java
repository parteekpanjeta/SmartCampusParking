package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import database.DatabaseConnection;
import database.Sql;
import model.Student;

public class StudentDAO {

    private static final String SELECT =
            "SELECT t.student_id, t.name, t.enrollment_no, t.department, COUNT(v.vehicle_id) AS vehicle_count "
                    + "FROM students t LEFT JOIN vehicles v ON v.student_id = t.student_id ";
    private static final String GROUP = " GROUP BY t.student_id, t.name, t.enrollment_no, t.department ";

    public int registerStudent(String name, String enrollmentNo,
                               String department) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection()) {
            return registerStudent(con, name, enrollmentNo, department);
        }
    }

    /** Inserts using a caller-owned connection, allowing registration to share a transaction. */
    public int registerStudent(Connection con, String name, String enrollmentNo,
                               String department) throws SQLException {
        String sql = "INSERT INTO students (name, enrollment_no, department) VALUES (?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, enrollmentNo);
            ps.setString(3, department);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }

        throw new SQLException("Student registration failed.");
    }

    /** All rows, newest first; {@code query} (optional) matches name, id code or department. */
    public List<Student> findAll(String query) throws SQLException {
        boolean filter = query != null && !query.isEmpty();
        String sql = SELECT
                + (filter ? "WHERE t.name LIKE ? OR t.enrollment_no LIKE ? OR t.department LIKE ? " : "")
                + GROUP + "ORDER BY t.student_id DESC";
        List<Student> rows = new ArrayList<>();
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

    public Student findById(int id) throws SQLException {
        String sql = SELECT + "WHERE t.student_id = ?" + GROUP;
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** @return false when no row has this id */
    public boolean update(int id, String name, String enrollmentNo, String department) throws SQLException {
        if (findById(id) == null) {
            return false;
        }
        String sql = "UPDATE students SET name = ?, enrollment_no = ?, department = ? WHERE student_id = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, enrollmentNo);
            ps.setString(3, department);
            ps.setInt(4, id);
            ps.executeUpdate();
            return true;
        }
    }

    /** Throws SQLIntegrityConstraintViolationException while vehicles still belong to this row. */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM students WHERE student_id = ?";
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private static Student map(ResultSet rs) throws SQLException {
        return new Student(rs.getInt("student_id"), rs.getString("name"),
                rs.getString("enrollment_no"), rs.getString("department"),
                rs.getInt("vehicle_count"));
    }
}
