import java.sql.SQLException;

import dao.ParkingSlotDAO;

public class ParkingSlotTest {

    public static void main(String[] args) {

        ParkingSlotDAO dao = new ParkingSlotDAO();

        try {

            System.out.println("===== ALL PARKING SLOTS =====");

            dao.displayAllSlots();

            System.out.println("\n===== AVAILABLE SLOTS =====");

            int studentCars = dao.getAvailableSlots("STUDENT", "CAR");

            int staffBikes = dao.getAvailableSlots("STAFF", "BIKE");

            int studentEV = dao.getAvailableSlots("STUDENT", "ELECTRIC");

            System.out.println("Student Car Slots: " + studentCars);
            System.out.println("Staff Bike Slots: " + staffBikes);
            System.out.println("Student EV Slots: " + studentEV);

        } catch (SQLException e) {

            System.out.println("Error while fetching parking slots!");
            e.printStackTrace();

        }
    }
}