import exception.ParkingFullException;
import exception.PersistenceException;
import exception.VehicleNotFoundException;
import model.Admin;
import model.Bike;
import model.Car;
import model.Vehicle;
import model.VehicleType;
import service.ParkingService;
import service.ParkingStore;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Regression checks for the bugs fixed in this version. No database is required. */
public class FixesRegressionTest {

    public static void main(String[] args) throws Exception {
        PrintStream original = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            testVehicleTypeDatabaseCodes();
            testWriteThroughStore();
            testStoreFailureRollsBackMemory();
            testStoreFullGoesToWaitingList();
            testExitFailureKeepsVehicleParked();
            testWaitingListKeepsOrderAndSkipsBlockedVehicles();
            testRestoreAndQueueCleanup();
            testDurationAndReport();
            testAdminAndVehicleValidation();
            testConsoleStaffAndUnregister();
            testClosedInputExitsCleanly();
        } finally {
            System.setOut(original);
        }
        System.out.println("FixesRegressionTest passed.");
    }

    // Bug: display names ("Electric Car") were sent to the DB instead of its codes.
    private static void testVehicleTypeDatabaseCodes() {
        check("CAR".equals(VehicleType.CAR.getDbCode()), "CAR code");
        check("BIKE".equals(VehicleType.BIKE.getDbCode()), "BIKE code");
        check("ELECTRIC".equals(VehicleType.ELECTRIC_CAR.getDbCode()), "ELECTRIC code");
        check(VehicleType.fromDbValue("ELECTRIC") == VehicleType.ELECTRIC_CAR, "ELECTRIC parse");
        check(VehicleType.fromDbValue("electric_car") == VehicleType.ELECTRIC_CAR, "enum-name parse");
        check(VehicleType.fromDbValue("Electric Car") == VehicleType.ELECTRIC_CAR, "display parse");
        check(VehicleType.fromDbValue("car") == VehicleType.CAR, "case-insensitive parse");
        expectThrows(IllegalArgumentException.class, () -> VehicleType.fromDbValue("truck"));
    }

    // Bug: menu parking never reached the database.
    private static void testWriteThroughStore() throws Exception {
        FakeStore store = new FakeStore();
        ParkingService service = new ParkingService();
        service.setParkingStore(store);
        service.parkVehicle(new Car("W-1", "Owner", "1"));
        check(store.entries.equals(Arrays.asList("W-1")), "entry was not written through");
        service.releaseVehicle("W-1");
        check(store.exits.equals(Arrays.asList("W-1")), "exit was not written through");
    }

    // Bug: a database failure must not leave memory and DB out of step.
    private static void testStoreFailureRollsBackMemory() throws Exception {
        FakeStore store = new FakeStore();
        store.entryFailure = new SQLException("db down");
        ParkingService service = new ParkingService();
        service.setParkingStore(store);
        int free = service.getAvailableSlotCount();
        expectThrows(PersistenceException.class,
                () -> service.parkVehicle(new Car("F-1", "Owner", "1")));
        check(service.getAvailableSlotCount() == free, "slot was not released after DB failure");
        check(!service.isParked("F-1"), "vehicle marked parked despite DB failure");
        check(service.getWaitingVehicleCount() == 0, "vehicle queued after DB failure");
        check(service.getParkingRecordVehicleNumbersInInsertionOrder().isEmpty(),
                "record kept after DB failure");
    }

    private static void testStoreFullGoesToWaitingList() throws Exception {
        FakeStore store = new FakeStore();
        store.entryFull = true;
        ParkingService service = new ParkingService();
        service.setParkingStore(store);
        int free = service.getAvailableSlotCount();
        expectThrows(ParkingFullException.class,
                () -> service.parkVehicle(new Car("FULL-1", "Owner", "1")));
        check(service.getAvailableSlotCount() == free, "slot leaked when DB had no slot");
        check(service.getWaitingVehicleNumbers().equals(Arrays.asList("FULL-1")),
                "vehicle not waiting when DB had no slot");
    }

    private static void testExitFailureKeepsVehicleParked() throws Exception {
        FakeStore store = new FakeStore();
        ParkingService service = new ParkingService();
        service.setParkingStore(store);
        service.parkVehicle(new Car("E-1", "Owner", "1"));
        store.exitFailure = new SQLException("db down");
        expectThrows(PersistenceException.class, () -> service.releaseVehicle("E-1"));
        check(service.isParked("E-1"), "vehicle released in memory although DB exit failed");

        store.exitFailure = null;
        store.exitResult = false;   // DB has no active record: release still succeeds
        service.releaseVehicle("E-1");
        check(!service.isParked("E-1"), "release failed when DB had no active record");
    }

    // Bug: waiting vehicles lost their place / head-of-line blocking.
    private static void testWaitingListKeepsOrderAndSkipsBlockedVehicles() throws Exception {
        ParkingService service = new ParkingService();
        for (int i = 1; i <= 40; i++) {
            service.parkVehicle(new Bike("BK-" + i, "O", "S"));
            service.parkVehicle(new Car("CR-" + i, "O", "S"));
        }
        expectThrows(ParkingFullException.class,
                () -> service.parkVehicle(new Bike("BK-41", "O", "S")));
        expectThrows(ParkingFullException.class,
                () -> service.parkVehicle(new Car("CR-41", "O", "S")));
        expectThrows(ParkingFullException.class,
                () -> service.parkVehicle(new Bike("BK-42", "O", "S")));
        check(service.getWaitingVehicleNumbers().equals(Arrays.asList("BK-41", "CR-41", "BK-42")),
                "waiting order wrong");

        // Nothing free: nobody may move.
        expectThrows(ParkingFullException.class, service::processNextWaitingVehicle);
        check(service.getWaitingVehicleNumbers().equals(Arrays.asList("BK-41", "CR-41", "BK-42")),
                "failed processing changed the waiting order");

        // A car slot frees up: the blocked bike at the head must not block the car.
        service.releaseVehicle("CR-1");
        check(service.processNextWaitingVehicle(), "free car slot was not used");
        check(service.isParked("CR-41"), "waiting car was not parked");
        check(service.getWaitingVehicleNumbers().equals(Arrays.asList("BK-41", "BK-42")),
                "bikes lost their order");

        // A bike slot frees up: the earliest waiting bike goes first.
        service.releaseVehicle("BK-1");
        check(service.processNextWaitingVehicle(), "free bike slot was not used");
        check(service.isParked("BK-41") && !service.isParked("BK-42"), "FIFO order broken");
    }

    // Bug: vehicles parked before a restart could not be released / were forgotten.
    private static void testRestoreAndQueueCleanup() throws Exception {
        ParkingService service = new ParkingService();
        Vehicle restored = new Car("R-1", "Owner", "1");
        check(service.restoreActiveParking(restored), "restore failed");
        check(service.isParked("r-1"), "restored vehicle not parked");
        service.releaseVehicle("R-1");
        check(!service.isParked("R-1"), "restored vehicle could not be released");

        Vehicle queued = new Car("Q-1", "Owner", "1");
        service.submitPriorityParkingRequest(queued, 3);
        service.removeVehicleFromQueues("q-1");
        check(service.getPendingPriorityRequestCount() == 0, "priority request not removed");
    }

    // Bug: short stays showed "0 Hours"; report rebuilt with O(n^2) frequency counting.
    private static void testDurationAndReport() throws Exception {
        ParkingService service = new ParkingService();
        service.parkVehicle(new Car("D-1", "Owner", "1"));
        service.releaseVehicle("D-1");
        service.parkVehicle(new Car("D-1", "Owner", "1"));
        service.parkVehicle(new Car("A-1", "Owner", "2"));
        check(service.getSortedParkingReport().toString().equals("{A-1=1, D-1=2}"),
                "sorted report wrong: " + service.getSortedParkingReport());

        PrintStream before = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured));
            service.findParkedVehicle("A-1");
        } finally {
            System.setOut(before);
        }
        String out = captured.toString();
        check(out.contains("Parking Duration: 0h 0m") || out.contains("Parking Duration: 0h 1m"),
                "duration not shown in hours and minutes: " + out);
    }

    private static void testAdminAndVehicleValidation() {
        Admin env = Admin.fromEnvironment("A1");
        if (System.getenv("ADMIN_USERNAME") == null || System.getenv("ADMIN_PASSWORD") == null) {
            check(env.isUsingDefaultCredentials(), "default credentials not flagged");
            check(env.login("admin", "admin123"), "default login failed");
        }
        check(!env.login(null, null), "null login accepted");
        check(!new Admin("A", "u", "p").login("u", "P"), "wrong password accepted");
        expectThrows(IllegalArgumentException.class, () -> new Car(null, "O", "S"));
        expectThrows(IllegalArgumentException.class, () -> new Car("  ", "O", "S"));
        check(new Car("x-1", "O", "S").equals(new Bike("X-1", "P", "T")),
                "vehicles should be equal by registration number");
    }

    // Bug: staff vehicles could not be registered; unregister ignored parked vehicles.
    private static void testConsoleStaffAndUnregister() {
        String out = runMain("admin\nadmin123\n"
                + "37\nSTF-1\nProf X\nE1\n2\n"        // register staff bike
                + "3\nSTF-1\n"                          // search
                + "1\nU-1\nOwner\nS1\n1\n7\nU-1\n"      // register + park a student car
                + "20\nU-1\n"                            // unregister while parked -> refused
                + "8\nU-1\n20\nU-1\n0\n");               // release, then unregister -> ok
        check(out.contains("Vehicle registered successfully!"), "staff registration failed");
        check(out.contains("Staff ID: E1"), "staff vehicle not shown as staff");
        check(out.contains("Release it before unregistering."), "parked vehicle was unregistered");
        check(out.contains("Vehicle unregistered successfully."), "unregister failed after release");
        check(out.contains("MEMORY-ONLY"), "memory-only warning missing");
    }

    // Bug: closed stdin crashed with NoSuchElementException and left a worker thread alive.
    private static void testClosedInputExitsCleanly() throws Exception {
        String out = runMain("admin\nadmin123\n29\n");   // starts background tasks, then EOF
        check(out.contains("Input closed. Exiting application..."), "EOF not handled");
        Thread.sleep(200);
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            check(!t.getName().equals("parking-request-processor") || !t.isAlive(),
                    "background worker still alive after exit");
        }
    }

    private static String runMain(String input) {
        InputStream originalIn = System.in;
        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(captured));
            Main.sc = new java.util.Scanner(System.in);
            Main.main(new String[0]);
        } finally {
            System.setIn(originalIn);
            System.setOut(originalOut);
        }
        return captured.toString();
    }

    private static final class FakeStore implements ParkingStore {
        final List<String> entries = new ArrayList<>();
        final List<String> exits = new ArrayList<>();
        SQLException entryFailure;
        SQLException exitFailure;
        boolean entryFull;
        boolean exitResult = true;

        @Override
        public void recordEntry(String vehicleNumber)
                throws SQLException, VehicleNotFoundException, ParkingFullException {
            if (entryFailure != null) {
                throw entryFailure;
            }
            if (entryFull) {
                throw new ParkingFullException("database full");
            }
            entries.add(vehicleNumber);
        }

        @Override
        public boolean recordExit(String vehicleNumber) throws SQLException {
            if (exitFailure != null) {
                throw exitFailure;
            }
            exits.add(vehicleNumber);
            return exitResult;
        }
    }

    private interface Action {
        void run() throws Exception;
    }

    private static void expectThrows(Class<? extends Exception> type, Action action) {
        try {
            action.run();
        } catch (Exception e) {
            if (type.isInstance(e)) {
                return;
            }
            throw new AssertionError("Expected " + type.getSimpleName() + " but got " + e, e);
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
