package service;

public class ParkingStatusMonitor implements Runnable {

    private final ParkingService parkingService;
    private final long intervalMillis;

    public ParkingStatusMonitor(ParkingService parkingService, long intervalMillis) {
        if (intervalMillis <= 0) {
            throw new IllegalArgumentException("Monitor interval must be positive.");
        }
        this.parkingService = parkingService;
        this.intervalMillis = intervalMillis;
    }

    @Override
    public void run() {
        String lastStatus = null;
        while (!Thread.currentThread().isInterrupted()) {
            String status = "Available: " + parkingService.getAvailableSlotCount()
                    + ", Occupied: " + parkingService.getOccupiedSlotCount()
                    + ", Waiting: " + parkingService.getWaitingVehicleCount();

            // Only print when something changed, so the menu is not constantly interrupted.
            if (!status.equals(lastStatus)) {
                System.out.println("[Parking monitor] " + status);
                lastStatus = status;
            }

            try {
                Thread.sleep(intervalMillis);
            } catch (InterruptedException e) {
                // Preserve the interrupt signal so the loop exits cleanly.
                Thread.currentThread().interrupt();
            }
        }
    }
}
