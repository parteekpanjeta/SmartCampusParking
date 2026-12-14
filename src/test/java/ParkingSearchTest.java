import java.util.Scanner;

import dao.ParkingHistoryDAO;

public class ParkingSearchTest {

    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);

        System.out.print("Enter Vehicle Registration Number: ");
        String regNo = sc.nextLine();

        ParkingHistoryDAO history = new ParkingHistoryDAO();

        history.searchHistoryByVehicle(regNo);

        sc.close();
    }
}