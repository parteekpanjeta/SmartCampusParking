import dao.VehicleDAO;
import model.VehicleType;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Scanner;

/**
 * Interactive smoke test for inserting a vehicle through VehicleDAO.
 */
public class VehicleTest {

    public static void main(String[] args) {
        Scanner input = new Scanner(System.in);

        String registrationNo = readRequired(input, "Vehicle registration number: ")
                .toUpperCase(Locale.ROOT);
        String ownerName = readRequired(input, "Owner name: ");
        String ownerType = readRequired(input, "Owner type (STUDENT/STAFF): ")
                .toUpperCase(Locale.ROOT);
        if (!ownerType.equals("STUDENT") && !ownerType.equals("STAFF")) {
            System.out.println("Owner type must be STUDENT or STAFF.");
            return;
        }
        int ownerId = readPositiveInt(input,
                ownerType.equals("STAFF") ? "Staff database ID: " : "Student database ID: ");
        VehicleType vehicleType = readVehicleType(input);

        VehicleDAO vehicleDAO = new VehicleDAO();
        try {
            boolean inserted = ownerType.equals("STUDENT")
                    ? vehicleDAO.registerStudentVehicle(
                            registrationNo, ownerName, ownerId, vehicleType)
                    : vehicleDAO.registerStaffVehicle(
                            registrationNo, ownerName, ownerId, vehicleType);

            System.out.println(inserted
                    ? "Vehicle inserted successfully."
                    : "Vehicle was not inserted.");
        } catch (SQLException e) {
            System.out.println("Vehicle insert failed: " + e.getMessage());
        }
    }

    private static String readRequired(Scanner input, String prompt) {
        while (true) {
            System.out.print(prompt);
            String value = input.nextLine().trim();
            if (!value.isEmpty()) {
                return value;
            }
            System.out.println("This value cannot be empty.");
        }
    }

    private static int readPositiveInt(Scanner input, String prompt) {
        while (true) {
            String value = readRequired(input, prompt);
            try {
                int id = Integer.parseInt(value);
                if (id > 0) {
                    return id;
                }
            } catch (NumberFormatException ignored) {
                // Ask again with a useful message below.
            }
            System.out.println("Enter a positive numeric database ID.");
        }
    }

    private static VehicleType readVehicleType(Scanner input) {
        while (true) {
            String value = readRequired(input,
                    "Vehicle type (CAR/BIKE/ELECTRIC_CAR): ")
                    .toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
            try {
                return VehicleType.fromDbValue(value);
            } catch (IllegalArgumentException e) {
                System.out.println("Choose CAR, BIKE, or ELECTRIC_CAR.");
            }
        }
    }
}
