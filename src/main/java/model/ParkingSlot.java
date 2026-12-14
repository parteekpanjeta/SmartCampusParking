package model;

public class ParkingSlot {

    // Private variables (Encapsulation)
    private final String slotId;
    private final String zone;
    private final VehicleType allowedVehicleType;
    private boolean isOccupied;

    // Constructor
    public ParkingSlot(String slotId, String zone,
                       VehicleType allowedVehicleType) {

        this.slotId = slotId;
        this.zone = zone;
        this.allowedVehicleType = allowedVehicleType;

        // Initially every slot is available
        this.isOccupied = false;
    }

    // Getters
    public String getSlotId() {
        return slotId;
    }

    public String getZone() {
        return zone;
    }

    public VehicleType getAllowedVehicleType() {
        return allowedVehicleType;
    }

    public synchronized boolean isOccupied() {
        return isOccupied;
    }

    // Check availability
    public synchronized boolean isAvailable() {
        return !isOccupied;
    }

    // Occupy slot
    public synchronized boolean occupySlot() {

        if (!isOccupied) {

            isOccupied = true;

            System.out.println("Slot " + slotId + " occupied successfully.");
            return true;

        } else {

            System.out.println("Slot is already occupied!");
            return false;

        }
    }

    // Release slot
    public synchronized void releaseSlot() {

        if (isOccupied) {

            isOccupied = false;

            System.out.println("Slot " + slotId + " released successfully.");

        } else {

            System.out.println("Slot is already available!");

        }
    }

    // Display slot information
    public synchronized void displaySlotDetails() {

        System.out.println("----------------------------");

        System.out.println("Slot ID: " + slotId);
        System.out.println("Zone: " + zone);
        System.out.println("Vehicle Type: " + allowedVehicleType);

        System.out.println("Status: " +
                (isOccupied ? "Occupied" : "Available"));

        System.out.println("----------------------------");
    }
}
