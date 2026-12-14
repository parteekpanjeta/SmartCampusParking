import dao.ParkingHistoryDAO;

public class ParkingHistoryTest {

    public static void main(String[] args) {

        ParkingHistoryDAO history = new ParkingHistoryDAO();

        history.displayParkingHistory();
    }
}