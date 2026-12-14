import java.sql.SQLException;

import dao.ParkingExitDAO;

public class ParkingExitTest {

    public static void main(String[] args) {

        ParkingExitDAO dao = new ParkingExitDAO();

        try {

            boolean result = dao.exitVehicle("HR71B996");

            System.out.println(result
                    ? "Vehicle exited and slot released."
                    : "No active parking found for this vehicle.");

        } catch (SQLException e) {

            System.out.println("Vehicle Exit Failed!");
            e.printStackTrace();

        }
    }
}