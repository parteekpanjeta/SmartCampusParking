package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import database.DatabaseConnection;

public class DashboardDAO {

    public void displayDashboard() {

        String sql1 = "SELECT COUNT(*) AS total, " +
                      "SUM(status = 'AVAILABLE') AS available, " +
                      "SUM(status = 'OCCUPIED') AS occupied " +
                      "FROM parking_slots";

        String sql2 = "SELECT owner_type, COUNT(*) AS total " +
                      "FROM parking_slots GROUP BY owner_type";

        try (Connection con = DatabaseConnection.getConnection()) {

            System.out.println("\n===== PARKING DASHBOARD =====");

            try (PreparedStatement ps = con.prepareStatement(sql1);
                 ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    System.out.println("Total Slots: " + rs.getInt("total"));
                    System.out.println("Available Slots: " + rs.getInt("available"));
                    System.out.println("Occupied Slots: " + rs.getInt("occupied"));
                }
            }

            System.out.println("\n===== OWNER TYPE DETAILS =====");

            try (PreparedStatement ps = con.prepareStatement(sql2);
                 ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    System.out.println(
                        rs.getString("owner_type") +
                        " Slots: " + rs.getInt("total")
                    );
                }
            }

        } catch (SQLException e) {
            System.out.println("Dashboard Error!");
            e.printStackTrace();
        }
    }
}