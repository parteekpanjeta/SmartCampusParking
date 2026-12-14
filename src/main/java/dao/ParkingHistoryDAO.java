package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import database.DatabaseConnection;

public class ParkingHistoryDAO {

    public void displayParkingHistory() {

        String sql = "SELECT v.registration_no, v.owner_name, v.owner_type, v.vehicle_type, "
                + "ps.slot_number, pr.entry_time, pr.exit_time, pr.status "
                + "FROM parking_records pr "
                + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "JOIN parking_slots ps ON pr.slot_id = ps.slot_id "
                + "ORDER BY pr.entry_time DESC";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            System.out.println("\n===== PARKING HISTORY =====");
            boolean found = false;
            while (rs.next()) {
                found = true;
                System.out.println("--------------------------------");
                System.out.println("Registration: " + rs.getString("registration_no"));
                System.out.println("Owner: " + rs.getString("owner_name"));
                System.out.println("Category: " + rs.getString("owner_type"));
                System.out.println("Vehicle: " + rs.getString("vehicle_type"));
                printCommon(rs);
            }
            if (!found) {
                System.out.println("No parking history found!");
            }

        } catch (SQLException e) {
            System.out.println("Parking History Error: " + e.getMessage());
        }
    }

    public void searchHistoryByVehicle(String registrationNo) {

        String sql = "SELECT v.registration_no, v.owner_name, "
                + "ps.slot_number, pr.entry_time, pr.exit_time, pr.status "
                + "FROM parking_records pr "
                + "JOIN vehicles v ON pr.vehicle_id = v.vehicle_id "
                + "JOIN parking_slots ps ON pr.slot_id = ps.slot_id "
                + "WHERE v.registration_no = ? ORDER BY pr.entry_time DESC";

        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, registrationNo);

            try (ResultSet rs = ps.executeQuery()) {
                System.out.println("\n===== VEHICLE PARKING HISTORY =====");
                boolean found = false;
                while (rs.next()) {
                    found = true;
                    System.out.println("Registration: " + rs.getString("registration_no"));
                    System.out.println("Owner: " + rs.getString("owner_name"));
                    printCommon(rs);
                    System.out.println("----------------------");
                }
                if (!found) {
                    System.out.println("No parking history found!");
                }
            }

        } catch (SQLException e) {
            System.out.println("Parking History Error: " + e.getMessage());
        }
    }

    private static void printCommon(ResultSet rs) throws SQLException {
        System.out.println("Slot: " + rs.getString("slot_number"));
        System.out.println("Entry: " + rs.getTimestamp("entry_time"));
        java.sql.Timestamp exit = rs.getTimestamp("exit_time");
        System.out.println("Exit: " + (exit == null ? "Still parked" : exit));
        System.out.println("Status: " + rs.getString("status"));
    }
}
