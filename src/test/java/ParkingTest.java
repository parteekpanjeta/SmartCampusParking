import java.sql.SQLException;

import dao.ParkingDAO;
import exception.ParkingFullException;
import exception.VehicleNotFoundException;

public class ParkingTest {

    public static void main(String[] args) {

        ParkingDAO dao = new ParkingDAO();

        try {

            // Rahul's vehicle ID = 1
            System.out.println("Allocating Parking for Rahul...");

            String slot = dao.allocateParking(1);

            System.out.println("Allocated database slot: " + slot);

        } catch (ParkingFullException | VehicleNotFoundException e) {

            System.out.println("Parking not possible: " + e.getMessage());

        } catch (SQLException e) {

            System.out.println("Parking Allocation Failed!");
            e.printStackTrace();

        }
    }
}