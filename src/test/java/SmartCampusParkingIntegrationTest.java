import exception.ParkingFullException;
import exception.VehicleNotFoundException;
import model.Admin;
import model.Bike;
import model.Car;
import model.ElectricCar;
import model.ParkingSlot;
import model.Vehicle;
import model.VehicleType;
import service.ParkingService;
import service.ReportService;
import service.VehicleService;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class SmartCampusParkingIntegrationTest {

    public static void main(String[] args) throws Exception {
        testAdminLogin();
        testExistingParkingFlowsAndReports();
        testEmptyAndNotFoundCases();
        testConcurrentDuplicateRegistrations();
        testTwoVehiclesContendingForOneSlot();
        testConsoleWorkflow();
        System.out.println("SmartCampusParkingIntegrationTest passed.");
    }

    private static void testAdminLogin() {
        Admin admin = new Admin("A101", "admin", "admin123");
        check(admin.login("admin", "admin123"), "valid admin login failed");
        check(!admin.login("admin", "wrong"), "invalid admin password was accepted");
        check(!admin.login("other", "admin123"), "invalid admin username was accepted");
    }

    private static void testExistingParkingFlowsAndReports() throws Exception {
        ParkingService parkingService = new ParkingService();
        VehicleService vehicleService = new VehicleService();
        ReportService reportService = new ReportService(parkingService);
        check(parkingService.getAvailableSlotCount() == 120,
                "predefined parking slots were not loaded");

        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(captured));
            parkingService.addParkingSlot(
                    new ParkingSlot("a-01", "duplicate zone", VehicleType.CAR));
            check(parkingService.getAvailableSlotCount() == 120,
                    "duplicate slot registration increased capacity");

            parkingService.addParkingSlot(
                    new ParkingSlot("D-01", "D", VehicleType.CAR));
            check(parkingService.getAvailableSlotCount() == 121,
                    "new parking slot was not added");

            Vehicle car = new Car("CAR-1", "Casey", "S1");
            Vehicle bike = new Bike("BIKE-1", "Blair", "S2");
            Vehicle electricCar = new ElectricCar("EV-1", "Evan", "S3");
            vehicleService.registerVehicle(car);
            vehicleService.registerVehicle(bike);
            vehicleService.registerVehicle(electricCar);
            vehicleService.searchByStudentId("s2");
            vehicleService.searchByStudentId("UNKNOWN-STUDENT");
            check(vehicleService.searchByVehicleNumber("car-1") == car,
                    "registered vehicle search did not return the registered instance");
            parkingService.parkVehicle(car);
            parkingService.parkVehicle(bike);
            parkingService.parkVehicle(electricCar);

            Map<String, String> assignments = parkingService.getActiveParkingAssignments();
            check("A-01".equals(assignments.get("CAR-1"))
                            && "B-01".equals(assignments.get("BIKE-1"))
                            && "C-01".equals(assignments.get("EV-1")),
                    "vehicle types were not allocated to their matching zones");
            check(parkingService.getOccupiedSlotCount() == 3,
                    "parking operations did not update occupancy");

            parkingService.findParkedVehicle("ev-1");
            parkingService.releaseVehicle("bike-1");
            check(parkingService.getOccupiedSlotCount() == 2,
                    "vehicle exit did not free the occupied slot");
            check(parkingService.getAvailableSlotCount() == 119,
                    "availability count did not reflect the released slot");
            expectVehicleNotFound(() -> parkingService.releaseVehicle("BIKE-1"));
            expectVehicleNotFound(() -> parkingService.findParkedVehicle("BIKE-1"));

            parkingService.displayAllSlots();
            parkingService.displayAvailableSlots();
            parkingService.displayParkingHistory();
            reportService.displayOccupancyReport();
            reportService.displayParkingSummary();
            reportService.displaySortedParkingReport();
            reportService.displayParkingReportByVisitCount();
        } finally {
            System.setOut(originalOut);
        }

        String output = captured.toString();
        check(output.contains("CAR-1") && output.contains("BIKE-1")
                        && output.contains("EV-1")
                        && output.contains("Student ID: S2")
                        && output.contains("No vehicle found for this Student ID.")
                        && output.contains("PARKING OCCUPANCY REPORT")
                        && output.contains("PARKING VISITS BY VEHICLE"),
                "parking history or report display did not include expected content");
    }

    private static void testEmptyAndNotFoundCases() throws Exception {
        VehicleService vehicleService = new VehicleService();
        ParkingService parkingService = new ParkingService();
        check(vehicleService.getTotalVehicles() == 0
                        && vehicleService.searchByVehicleNumber("UNKNOWN") == null,
                "empty vehicle registration/search state was incorrect");
        check(parkingService.getActiveParkingAssignments().isEmpty()
                        && parkingService.getSortedParkingReport().isEmpty(),
                "empty parking records were not handled");
        expectVehicleNotFound(() -> parkingService.releaseVehicle("UNKNOWN"));
        expectVehicleNotFound(() -> parkingService.findParkedVehicle("UNKNOWN"));

        try {
            parkingService.parkVehicle(new Car("INVALID", "Owner", "S0"));
        } catch (ParkingFullException e) {
            throw new AssertionError("Predefined car parking should be available.", e);
        }
        check(parkingService.getActiveParkingAssignments().containsKey("INVALID"),
                "parking an unregistered vehicle directly should retain service behavior");
    }

    private static void testConcurrentDuplicateRegistrations() throws Exception {
        final int threads = 12;
        VehicleService service = new VehicleService();
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    awaitStart(start);
                    service.registerVehicle(new Car("DUP-1", "Owner", "S1"));
                }));
            }
            check(ready.await(5, TimeUnit.SECONDS),
                    "registration threads did not become ready");
            start.countDown();
            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }

            check(service.getTotalVehicles() == 1,
                    "concurrent duplicate registrations were stored more than once");
            check(service.getVehicleNumbersInRegistrationOrder()
                            .equals(Arrays.asList("DUP-1"))
                            && service.getSortedVehicleNumbers().equals(Arrays.asList("DUP-1"))
                            && service.searchByVehicleNumber("dup-1") != null,
                    "concurrent registration indexes became inconsistent");
        } finally {
            start.countDown();
            executor.shutdownNow();
            check(executor.awaitTermination(5, TimeUnit.SECONDS),
                    "registration test workers did not terminate");
            System.setOut(originalOut);
        }
    }

    private static void testTwoVehiclesContendingForOneSlot() throws Exception {
        final int fillCount = 40;
        ParkingService parkingService = new ParkingService();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            for (int i = 1; i <= fillCount; i++) {
                parkingService.parkVehicle(new Car("FILL-" + i, "Owner", "S" + i));
            }
            parkingService.addParkingSlot(
                    new ParkingSlot("ONLY-ONE", "Test", VehicleType.CAR));

            List<Future<?>> futures = new ArrayList<>();
            for (String vehicleNumber : Arrays.asList("RACE-A", "RACE-B")) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    awaitStart(start);
                    try {
                        parkingService.parkVehicle(
                                new Car(vehicleNumber, "Owner", "S-RACE"));
                    } catch (ParkingFullException expected) {
                        // Only the loser should be queued after the single slot is claimed.
                    }
                }));
            }

            check(ready.await(5, TimeUnit.SECONDS),
                    "slot contention threads did not become ready");
            start.countDown();
            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }

            Map<String, String> assignments = parkingService.getActiveParkingAssignments();
            Set<String> slotIds = new HashSet<>(assignments.values());
            List<String> contendersAssigned = new ArrayList<>();
            for (String contender : Arrays.asList("RACE-A", "RACE-B")) {
                if (assignments.containsKey(contender)) {
                    contendersAssigned.add(contender);
                }
            }
            check(contendersAssigned.size() == 1
                            && parkingService.getWaitingVehicleCount() == 1,
                    "one-slot contention did not produce exactly one queued vehicle");
            check(assignments.size() == fillCount + 1,
                    "both contenders did not serialize through the one free slot");
            check(slotIds.size() == assignments.size(),
                    "two threads occupied the same slot");
            check("ONLY-ONE".equals(assignments.get(contendersAssigned.get(0))),
                    "the last available slot was not assigned to a single contender");
            check(parkingService.getOccupiedSlotCount() == fillCount + 1,
                    "parking capacity was exceeded during slot contention");
        } finally {
            start.countDown();
            executor.shutdownNow();
            check(executor.awaitTermination(5, TimeUnit.SECONDS),
                    "slot contention threads did not terminate");
            System.setOut(originalOut);
        }
    }

    private static void testConsoleWorkflow() {
        InputStream originalIn = System.in;
        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        String input = "admin\nadmin123\n"
                + "1\nCLI-1\nCampus Owner\nSTU-CLI\n1\n"
                + "2\n3\nCLI-1\n7\nCLI-1\n9\nCLI-1\n"
                + "8\nCLI-1\n11\n0\n";
        try {
            System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(captured));
            Main.sc = new java.util.Scanner(System.in);
            Main.main(new String[0]);
        } finally {
            System.setIn(originalIn);
            System.setOut(originalOut);
        }

        String output = captured.toString();
        check(output.contains("Login Successful!")
                        && output.contains("Vehicle registered successfully!")
                        && output.contains("Vehicle Found!")
                        && output.contains("Vehicle parked successfully!")
                        && output.contains("Exit Time: Vehicle Still Parked")
                        && output.contains("Parking slot released successfully!")
                        && output.contains("PARKING OCCUPANCY REPORT")
                        && output.contains("Thank you for using Smart Campus Parking System!"),
                "console menu workflow failed to preserve existing parking features");
    }

    private static void awaitStart(CountDownLatch start) {
        try {
            start.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Integration test interrupted.", e);
        }
    }

    private static void expectVehicleNotFound(CheckedAction action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected VehicleNotFoundException.");
        } catch (VehicleNotFoundException expected) {
            check(!expected.getMessage().isEmpty(),
                    "vehicle-not-found exception should explain the failure");
        }
    }

    private interface CheckedAction {
        void run() throws Exception;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
