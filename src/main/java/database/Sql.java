package database;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

/** Small helpers shared by the DAOs. */
public final class Sql {

    private Sql() {
    }

    /** Builds a LIKE pattern that matches the text literally anywhere ("%text%"). */
    public static String contains(String text) {
        String escaped = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** Reads a timestamp column as an ISO-8601 local date-time string (or null). */
    public static String isoTimestamp(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toLocalDateTime().toString();
    }
}
