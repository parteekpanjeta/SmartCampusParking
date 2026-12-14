package exception;

public class ParkingFullException extends Exception {

    private static final long serialVersionUID = 1L;

    public ParkingFullException(String message) {
        super(message);
    }
}