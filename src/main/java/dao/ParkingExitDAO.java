package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import database.DatabaseConnection;

public class ParkingExitDAO {

    /**
     * Completes the active parking record of the vehicle and frees its slot.
     *
     * @return true if an active record was closed, false if the vehicle had no active parking
     */
    public boolean exitVehicle(String registrationNo) throws SQLException {

        Connection con = null;
        try {
            con = DatabaseConnection.getConnection();
            con.setAutoCommit(false);

            String sql = "SELECT pr.record_id, pr.slot_id "
                    + "FROM parking_records pr "
                    + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                    + "WHERE v.registration_no = ? AND pr.status = 'ACTIVE' FOR UPDATE";

            int recordId;
            int slotId;
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, registrationNo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        con.rollback();
                        return false;
                    }
                    recordId = rs.getInt("record_id");
                    slotId = rs.getInt("slot_id");
                }
            }

            String updateRecord = "UPDATE parking_records "
                    + "SET exit_time = CURRENT_TIMESTAMP, status = 'COMPLETED' "
                    + "WHERE record_id = ? AND status = 'ACTIVE'";
            try (PreparedStatement ps = con.prepareStatement(updateRecord)) {
                ps.setInt(1, recordId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Parking record update failed!");
                }
            }

            String updateSlot = "UPDATE parking_slots SET status = 'AVAILABLE' "
                    + "WHERE slot_id = ? AND status = 'OCCUPIED'";
            try (PreparedStatement ps = con.prepareStatement(updateSlot)) {
                ps.setInt(1, slotId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Parking slot update failed!");
                }
            }

            con.commit();
            return true;

        } catch (SQLException | RuntimeException e) {
            ParkingDAO.rollbackQuietly(con, e);
            throw e;
        } finally {
            ParkingDAO.closeQuietly(con);
        }
    }
}
