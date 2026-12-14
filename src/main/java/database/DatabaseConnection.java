package database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Connection settings come from environment variables:
 *   DB_URL      (default jdbc:mysql://localhost:3306/smart_campus_parking)
 *   DB_USER     (default root)
 *   DB_PASSWORD (required; may be set to an empty string for a passwordless account)
 */
public class DatabaseConnection {

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/smart_campus_parking";

    private DatabaseConnection() {
    }

    public static Connection getConnection() throws SQLException {
        String password = System.getenv("DB_PASSWORD");
        if (password == null) {
            throw new SQLException("DB_PASSWORD environment variable not configured!");
        }
        return DriverManager.getConnection(
                env("DB_URL", DEFAULT_URL), env("DB_USER", "root"), password);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
