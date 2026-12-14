package model;

import java.time.LocalDateTime;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class ParkingRecord {

    // Private attributes (Encapsulation)
    private int recordId;
    private Vehicle vehicle;
    private ParkingSlot parkingSlot;

    private LocalDateTime entryTime;
    // Volatile makes an exit timestamp visible even to readers outside the service lock.
    private volatile LocalDateTime exitTime;

    // Constructor
    public ParkingRecord(int recordId, Vehicle vehicle,
                         ParkingSlot parkingSlot) {

        this.recordId = recordId;
        this.vehicle = vehicle;
        this.parkingSlot = parkingSlot;

        // Automatically record entry time
        this.entryTime = LocalDateTime.now();

        // Initially vehicle has not exited
        this.exitTime = null;
    }

    // Getters
    public int getRecordId() {
        return recordId;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public ParkingSlot getParkingSlot() {
        return parkingSlot;
    }

    public LocalDateTime getEntryTime() {
        return entryTime;
    }

    public LocalDateTime getExitTime() {
        return exitTime;
    }

    // Record vehicle exit
    public synchronized void recordExit() {

        if (exitTime == null) {

            exitTime = LocalDateTime.now();

            parkingSlot.releaseSlot();

            System.out.println("Vehicle exit recorded successfully.");

        } else {

            System.out.println("Vehicle has already exited.");

        }
    }

    // Whole hours (kept for existing callers).
    public long calculateDuration() {
        return calculateDurationMinutes() / 60;
    }

    // Total parked minutes (so short stays are not shown as "0 Hours").
    public long calculateDurationMinutes() {

        LocalDateTime endTime;

        if (exitTime == null) {
            endTime = LocalDateTime.now();
        } else {
            endTime = exitTime;
        }

        Duration duration = Duration.between(entryTime, endTime);

        return duration.toMinutes();
    }

    private String formatDuration() {
        long minutes = calculateDurationMinutes();
        return (minutes / 60) + "h " + (minutes % 60) + "m";
    }

    // Format date and time
    private String formatTime(LocalDateTime time) {

        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern("dd-MM-yyyy hh:mm a", Locale.ENGLISH);

        return time.format(formatter);
    }

    // Display parking record
    public void displayRecord() {

        System.out.println("\n========== PARKING RECORD ==========");

        System.out.println("Record ID: " + recordId);

        System.out.println("Vehicle Number: "
                + vehicle.getVehicleNumber());

        System.out.println("Owner Name: "
                + vehicle.getOwnerName());

        System.out.println("Vehicle Type: "
                + vehicle.getVehicleType());

        System.out.println("Parking Slot: "
                + parkingSlot.getSlotId());

        System.out.println("Entry Time: "
                + formatTime(entryTime));

        if (exitTime == null) {

            System.out.println("Exit Time: Vehicle Still Parked");

        } else {

            System.out.println("Exit Time: "
                    + formatTime(exitTime));

        }

        System.out.println("Parking Duration: "
                + formatDuration());

        System.out.println("====================================");
    }
}