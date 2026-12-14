package service;

import java.util.Map;

public class ReportService {

    private final ParkingService parkingService;

    // Constructor
    public ReportService(ParkingService parkingService) {
        this.parkingService = parkingService;
    }

    // Display parking occupancy report
    public void displayOccupancyReport() {

        int available = parkingService.getAvailableSlotCount();
        int occupied = parkingService.getOccupiedSlotCount();

        int total = available + occupied;

        System.out.println("\n========== PARKING OCCUPANCY REPORT ==========");

        System.out.println("Total Parking Slots: " + total);
        System.out.println("Available Slots: " + available);
        System.out.println("Occupied Slots: " + occupied);

        if (total > 0) {

            double occupancyPercentage =
                    (occupied * 100.0) / total;

            double availabilityPercentage =
                    (available * 100.0) / total;

            System.out.printf("Occupancy Percentage: %.2f%%\n",
                    occupancyPercentage);

            System.out.printf("Availability Percentage: %.2f%%\n",
                    availabilityPercentage);

        } else {

            System.out.println("No parking slots have been added yet.");
        }

        System.out.println("==============================================");
    }

    // Display parking availability summary
    public void displayParkingSummary() {

        System.out.println("\n========== PARKING SUMMARY ==========");

        System.out.println("Available Parking: "
                + parkingService.getAvailableSlotCount());

        System.out.println("Occupied Parking: "
                + parkingService.getOccupiedSlotCount());

        System.out.println("=====================================");
    }

    public void displaySortedParkingReport() {
        Map<String, Integer> report = parkingService.getSortedParkingReport();
        System.out.println("\n========== PARKING VISITS BY VEHICLE ==========");
        if (report.isEmpty()) {
            System.out.println("No parking records available.");
        } else {
            for (Map.Entry<String, Integer> entry : report.entrySet()) {
                System.out.println(entry.getKey() + ": " + entry.getValue() + " visit(s)");
            }
        }
        System.out.println("===============================================");
    }

    public void displayParkingReportByVisitCount() {
        java.util.List<Map.Entry<String, Integer>> report =
                parkingService.getParkingReportSortedByVisitCount();
        System.out.println("\n========== PARKING VISITS (MOST TO LEAST) ==========");
        if (report.isEmpty()) {
            System.out.println("No parking records available.");
        } else {
            for (Map.Entry<String, Integer> entry : report) {
                System.out.println(entry.getKey() + ": " + entry.getValue() + " visit(s)");
            }
            Map.Entry<String, Integer> mostVisited =
                    parkingService.getMostVisitedVehicle();
            Map.Entry<String, Integer> leastVisited =
                    parkingService.getLeastVisitedVehicle();
            System.out.println("Most visited: " + mostVisited.getKey()
                    + " (" + mostVisited.getValue() + ")");
            System.out.println("Least visited: " + leastVisited.getKey()
                    + " (" + leastVisited.getValue() + ")");
        }
        System.out.println("====================================================");
    }
}