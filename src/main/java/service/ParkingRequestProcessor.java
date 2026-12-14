package service;

import exception.ParkingFullException;
import exception.PersistenceException;

public class ParkingRequestProcessor extends Thread {

    private final ParkingService parkingService;

    public ParkingRequestProcessor(ParkingService parkingService) {
        super("parking-request-processor");
        this.parkingService = parkingService;
    }

    @Override
    public void run() {
        while (!isInterrupted()) {
            try {
                parkingService.awaitAndProcessPriorityRequest();
            } catch (InterruptedException e) {
                // wait() clears the flag, so restore it before the worker exits.
                interrupt();
            } catch (ParkingFullException e) {
                System.out.println("Background request queued for parking: "
                        + e.getMessage());
            } catch (PersistenceException e) {
                // Keep the worker alive; the request was reported and dropped.
                System.out.println("Background request failed: " + e.getMessage());
            }
        }
    }
}
