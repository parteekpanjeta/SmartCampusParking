
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Locale;
import java.util.Scanner;

import dao.DashboardDAO;
import dao.ParkingHistoryDAO;
import dao.StaffDAO;
import dao.StudentDAO;
import dao.VehicleDAO;
import exception.ParkingFullException;
import exception.PersistenceException;
import exception.VehicleNotFoundException;
import model.Admin;
import model.ParkingSlot;
import model.Vehicle;
import model.VehicleFactory;
import model.VehicleType;
import service.ConcurrencyDemo;
import service.DatabaseSync;
import service.ParkingBackgroundService;
import service.ParkingService;
import service.ReportService;
import service.ThreadLifecycleDemo;
import service.VehicleService;

public class Main {
//hello
//how are you


//hello how are you
    static Scanner sc = new Scanner(System.in);

    // true when MySQL is reachable; false = memory-only mode (nothing is saved).
    private static boolean databaseMode = false;

    private static final VehicleDAO vehicleDAO = new VehicleDAO();

    /** Thrown when standard input ends (Ctrl+D / piped input finished). */
    private static final class InputClosedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Groups the services so menu handling can live in its own method. */
    private static final class Services {
        final VehicleService vehicles = new VehicleService();
        final ParkingService parking = new ParkingService();
        final ParkingBackgroundService background = new ParkingBackgroundService(parking);
        final ReportService reports = new ReportService(parking);
        final DashboardDAO dashboardDAO = new DashboardDAO();
        final ParkingHistoryDAO historyDAO = new ParkingHistoryDAO();
    }

    public static void main(String[] args) {
        try {
            run();
        } catch (InputClosedException e) {
            System.out.println("\nInput closed. Exiting application...");
        }
    }

    private static void run() {

        Admin admin = Admin.fromEnvironment("A101");
        Services s = new Services();

        System.out.println("======================================");
        System.out.println("   SMART CAMPUS PARKING SYSTEM");
        System.out.println("======================================");

        if (admin.isUsingDefaultCredentials()) {
            System.out.println("Note: using the default admin login. Set ADMIN_USERNAME and "
                    + "ADMIN_PASSWORD environment variables for real use.");
        }

        if (!adminLogin(admin)) {
            System.out.println("Maximum login attempts reached.");
            System.out.println("Exiting application...");
            return;
        }

        System.out.println("\nWelcome, " + admin.getUsername() + "!");
        System.out.println("120 predefined parking slots loaded:");
        System.out.println("Zone A: 40 Car slots | Zone B: 40 Bike slots | Zone C: 40 Electric Car slots");

        databaseMode = initializeDatabase(s.vehicles, s.parking);

        displayMenu();

        try {
            while (true) {

                int choice = readInt("Enter your choice: ");

                try {
                    if (!handleChoice(choice, s)) {
                        return;
                    }
                } catch (PersistenceException e) {
                    System.out.println("Database Error: " + e.getMessage());
                }

                System.out.println("\nReturning to Main Menu...\n");
                displayMenu();
            }
        } finally {
            // Also runs on closed input or unexpected errors, so worker threads never linger.
            if (s.background.isRunning()) {
                stopParkingBackgroundTasks(s.background);
            }
        }
    }

    /** @return false when the user chose Exit */
    private static boolean handleChoice(int choice, Services s) {

        switch (choice) {
            case 1:
                registerVehicle(s.vehicles, false);
                break;
            case 2:
                s.vehicles.displayAllVehicles();
                break;
            case 3:
                searchVehicle(s.vehicles);
                break;
            case 4:
                addParkingSlot(s.parking);
                break;
            case 5:
                s.parking.displayAllSlots();
                break;
            case 6:
                s.parking.displayAvailableSlots();
                break;
            case 7:
                parkVehicle(s.vehicles, s.parking);
                break;
            case 8:
                releaseVehicle(s.parking);
                break;
            case 9:
                findVehicle(s.parking);
                break;
            case 10:
                s.parking.displayParkingHistory();
                break;
            case 11:
                s.reports.displayOccupancyReport();
                break;
            case 12:
                s.reports.displayParkingSummary();
                break;
            case 13:
                displayVehicleNumberIndexes(s.vehicles);
                break;
            case 14:
                displayWaitingVehicles(s.parking);
                break;
            case 15:
                processNextWaitingVehicle(s.parking);
                break;
            case 16:
                submitPriorityParkingRequest(s.vehicles, s.parking);
                break;
            case 17:
                processNextPriorityRequest(s.parking);
                break;
            case 18:
                displayParkingActivities(s.parking);
                break;
            case 19:
                s.reports.displaySortedParkingReport();
                break;
            case 20:
                unregisterVehicle(s.vehicles, s.parking);
                break;
            case 21:
                displaySortedVehicles("VEHICLES BY REGISTRATION NUMBER",
                        s.vehicles.getVehiclesSortedNaturally());
                break;
            case 22:
                displaySortedVehicles("VEHICLES BY OWNER NAME",
                        s.vehicles.getVehiclesSortedByOwnerName());
                break;
            case 23:
                displaySortedVehicles("VEHICLES BY VEHICLE TYPE",
                        s.vehicles.getVehiclesSortedByVehicleType());
                break;
            case 24:
                displaySortedVehicles("VEHICLES IN REVERSE REGISTRATION ORDER",
                        s.vehicles.getVehiclesInReverseRegistrationOrder());
                break;
            case 25:
                displayVehicleCollectionSummary(s.vehicles);
                break;
            case 26:
                searchVehicleUsingCollections(s.vehicles);
                break;
            case 27:
                s.reports.displayParkingReportByVisitCount();
                break;
            case 28:
                displaySortedVehicles("VEHICLES BY REGISTRATION NUMBER (COMPARATOR)",
                        s.vehicles.getVehiclesSortedByRegistrationNumber());
                break;
            case 29:
                s.background.startBackgroundTasks();
                break;
            case 30:
                stopParkingBackgroundTasks(s.background);
                break;
            case 31:
                traceThreadLifecycle();
                break;
            case 32:
                compareExecutionModes();
                break;
            case 33:
                displayBackgroundThreadStatus(s.background);
                break;

            // DATABASE FEATURES
            case 34:
                if (requireDatabase()) {
                    s.dashboardDAO.displayDashboard();
                }
                break;
            case 35:
                if (requireDatabase()) {
                    s.historyDAO.displayParkingHistory();
                }
                break;
            case 36:
                if (requireDatabase()) {
                    searchDatabaseParkingHistory(s.historyDAO);
                }
                break;
            case 37:
                registerVehicle(s.vehicles, true);
                break;
            case 38:
                if (requireDatabase()) {
                    registerStudent();
                }
                break;
            case 39:
                if (requireDatabase()) {
                    registerStaff();
                }
                break;

            case 0:
                System.out.println("\nThank you for using Smart Campus Parking System!");
                return false;

            default:
                System.out.println("Invalid choice! Please try again.");
        }
        return true;
    }

    /**
     * Connects to MySQL, loads registered vehicles and still-parked vehicles into memory, and
     * turns on write-through saving. Falls back to memory-only mode if the database is unusable.
     */
    private static boolean initializeDatabase(VehicleService vehicleService,
                                              ParkingService parkingService) {
        try {
            DatabaseSync.Result result = DatabaseSync.load(vehicleService, parkingService);
            System.out.println("\nDatabase connected. Loaded " + result.getVehicles()
                    + " registered vehicle(s) and restored " + result.getRestoredParkings()
                    + " active parking(s).");
            return true;

        } catch (SQLException e) {
            System.out.println("\nWARNING: database not available (" + e.getMessage() + ").");
            System.out.println("Running in MEMORY-ONLY mode: nothing will be saved, and the "
                    + "database menu options are disabled.");
            return false;
        }
    }

    private static boolean requireDatabase() {
        if (!databaseMode) {
            System.out.println("This feature needs the database (currently in memory-only mode).");
        }
        return databaseMode;
    }

    // Admin login
    public static boolean adminLogin(Admin admin) {

        int attempts = 3;

        while (attempts > 0) {

            System.out.print("\nEnter Username: ");
            String username = readLine();

            System.out.print("Enter Password: ");
            String password = readLine();

            if (admin.login(username, password)) {
                System.out.println("\nLogin Successful!");
                return true;
            }

            attempts--;

            System.out.println("Invalid credentials!");

            if (attempts > 0) {
                System.out.println("Attempts remaining: " + attempts);
            }
        }

        return false;
    }

    // Display menu
    public static void displayMenu() {

        System.out.println("\n========== MAIN MENU ==========");

        System.out.println("1. Register Vehicle (Student)");
        System.out.println("2. Display All Vehicles");
        System.out.println("3. Search Vehicle");

        System.out.println("4. Add Parking Slot");
        System.out.println("5. Display All Parking Slots");
        System.out.println("6. Display Available Slots");

        System.out.println("7. Park Vehicle");
        System.out.println("8. Release Vehicle");
        System.out.println("9. Find Parked Vehicle");

        System.out.println("10. Display Parking History");

        System.out.println("11. Occupancy Report");
        System.out.println("12. Parking Summary");

        System.out.println("13. Vehicle Numbers (Registration and Sorted Order)");
        System.out.println("14. View Parking Waiting List");
        System.out.println("15. Process Next Waiting Vehicle");
        System.out.println("16. Submit Priority Parking Request");
        System.out.println("17. Process Next Priority Request");
        System.out.println("18. View Parking Activities");
        System.out.println("19. Sorted Parking Visits Report");
        System.out.println("20. Unregister Vehicle");

        System.out.println("21. Sort Vehicles by Registration Number");
        System.out.println("22. Sort Vehicles by Owner Name");
        System.out.println("23. Sort Vehicles by Vehicle Type");
        System.out.println("24. Reverse Registration Sort");
        System.out.println("25. Vehicle Collection Summary (Min/Max/Frequency)");
        System.out.println("26. Search Vehicle in Sorted Collection");
        System.out.println("27. Sort Parking Report by Visit Count");
        System.out.println("28. Sort Vehicles by Registration Number (Comparator)");

        System.out.println("29. Start Background Parking Tasks");
        System.out.println("30. Stop Background Parking Tasks");
        System.out.println("31. Trace Thread Lifecycle States");
        System.out.println("32. Compare Sequential and Concurrent Execution");
        System.out.println("33. Display Background Thread Status");

        System.out.println("\n========== DATABASE FEATURES"
                + (databaseMode ? "" : " (unavailable: memory-only mode)") + " ==========");
        System.out.println("34. Database Parking Dashboard");
        System.out.println("35. Database Parking History");
        System.out.println("36. Search Parking History by Vehicle Number");
        System.out.println("37. Register Vehicle (Staff)");
        System.out.println("38. Register Student in Database");
        System.out.println("39. Register Staff Member in Database");

        System.out.println("0. Exit");

        System.out.println("===============================");
    }

    // Register vehicle (student or staff owner)
    public static void registerVehicle(VehicleService service, boolean staff) {

        String label = staff ? "Staff" : "Student";

        System.out.println("\n========== VEHICLE REGISTRATION (" + label.toUpperCase() + ") ==========");

        System.out.print("Enter Vehicle Number: ");
        String number = readVehicleNumber();

        System.out.print("Enter Owner Name: ");
        String owner = readNonEmpty();

        System.out.print(databaseMode
                ? "Enter " + label + " Database ID (numeric): "
                : "Enter " + label + " ID: ");
        String ownerId = readNonEmpty();

        int databaseOwnerId = 0;

        if (databaseMode) {
            try {
                databaseOwnerId = Integer.parseInt(ownerId);
                if (databaseOwnerId <= 0) {
                    System.out.println(label + " ID must be a positive database ID.");
                    return;
                }
            } catch (NumberFormatException e) {
                System.out.println(label
                        + " ID must be numeric and match an existing "
                        + label.toLowerCase() + " in the database.");
                return;
            }
            ownerId = Integer.toString(databaseOwnerId);
        }

        System.out.println("1. Car");
        System.out.println("2. Bike");
        System.out.println("3. Electric Car");

        int type = readInt("Select Vehicle Type: ");

        VehicleType vehicleType = vehicleTypeFromChoice(type);
        if (vehicleType == null) {
            System.out.println("Invalid vehicle type!");
            return;
        }

        if (service.searchByVehicleNumber(number) != null) {
            System.out.println("Vehicle is already registered!");
            return;
        }

        Vehicle vehicle = VehicleFactory.create(vehicleType, number, owner, ownerId,
                staff ? Vehicle.OWNER_STAFF : Vehicle.OWNER_STUDENT);

        if (databaseMode) {
            try {
                // The database stores type codes (CAR/BIKE/ELECTRIC), never display names.
                boolean inserted = staff
                        ? vehicleDAO.registerStaffVehicle(number, owner, databaseOwnerId, vehicleType)
                        : vehicleDAO.registerStudentVehicle(number, owner, databaseOwnerId, vehicleType);

                if (!inserted) {
                    System.out.println("Vehicle was not inserted into the database.");
                    return;
                }
            } catch (SQLException e) {
                System.out.println("Vehicle registration failed: " + describe(e));
                return;
            }
        }

        service.registerVehicle(vehicle);
    }

    private static VehicleType vehicleTypeFromChoice(int choice) {
        switch (choice) {
            case 1:
                return VehicleType.CAR;
            case 2:
                return VehicleType.BIKE;
            case 3:
                return VehicleType.ELECTRIC_CAR;
            default:
                return null;
        }
    }

    private static String describe(SQLException e) {
        if (e instanceof SQLIntegrityConstraintViolationException) {
            return "duplicate registration number, or that student/staff ID does not exist ("
                    + e.getMessage() + ")";
        }
        return e.getMessage();
    }

    private static void registerStudent() {
        System.out.print("\nEnter Student Name: ");
        String name = readNonEmpty();
        System.out.print("Enter Enrollment Number: ");
        String enrollment = readNonEmpty();
        System.out.print("Enter Department: ");
        String department = readNonEmpty();
        try {
            int id = new StudentDAO().registerStudent(name, enrollment, department);
            System.out.println("Student saved. Database ID: " + id
                    + " (use this ID when registering a vehicle)");
        } catch (SQLException e) {
            System.out.println("Student registration failed: " + describe(e));
        }
    }

    private static void registerStaff() {
        System.out.print("\nEnter Staff Name: ");
        String name = readNonEmpty();
        System.out.print("Enter Employee ID: ");
        String employeeId = readNonEmpty();
        System.out.print("Enter Department: ");
        String department = readNonEmpty();
        try {
            int id = new StaffDAO().registerStaff(name, employeeId, department);
            System.out.println("Staff member saved. Database ID: " + id
                    + " (use this ID when registering a vehicle)");
        } catch (SQLException e) {
            System.out.println("Staff registration failed: " + describe(e));
        }
    }

    // Search registered vehicle
    public static void searchVehicle(VehicleService service) {

        System.out.print("\nEnter Vehicle Number: ");

        String number = readVehicleNumber();

        Vehicle vehicle = service.searchByVehicleNumber(number);

        if (vehicle != null) {
            System.out.println("\nVehicle Found!");
            vehicle.displayDetails();

        } else {
            System.out.println("Vehicle not registered!");
        }
    }

    // Add parking slot
    public static void addParkingSlot(ParkingService service) {

        System.out.println("\n========== ADD PARKING SLOT ==========");

        System.out.print("Enter Slot ID: ");
        String slotId = readNonEmpty();

        System.out.print("Enter Zone: ");
        String zone = readNonEmpty();

        System.out.println("1. Car");
        System.out.println("2. Bike");
        System.out.println("3. Electric Car");

        int type = readInt("Allowed Vehicle Type: ");

        VehicleType vehicleType;

        if (type == 1) {
            vehicleType = VehicleType.CAR;

        } else if (type == 2) {
            vehicleType = VehicleType.BIKE;

        } else if (type == 3) {
            vehicleType = VehicleType.ELECTRIC_CAR;

        } else {
            System.out.println("Invalid vehicle type!");
            return;
        }

        ParkingSlot slot = new ParkingSlot(
                slotId,
                zone,
                vehicleType
        );

        service.addParkingSlot(slot);
    }

    // Park vehicle
    public static void parkVehicle(
            VehicleService vehicleService,
            ParkingService parkingService) {

        System.out.print("\nEnter Vehicle Number: ");

        String number = readVehicleNumber();

        Vehicle vehicle = vehicleService.searchByVehicleNumber(number);

        if (vehicle == null) {
            System.out.println("Vehicle is not registered!");
            return;
        }

        try {
            parkingService.parkVehicle(vehicle);

        } catch (ParkingFullException e) {
            System.out.println("Parking Error: " + e.getMessage());
        }
    }

    // Release vehicle
    public static void releaseVehicle(ParkingService service) {

        System.out.print("\nEnter Vehicle Number: ");

        String number = readVehicleNumber();

        try {
            service.releaseVehicle(number);

        } catch (VehicleNotFoundException e) {
            System.out.println("Exit Error: " + e.getMessage());
        }
    }

    // Find parked vehicle
    public static void findVehicle(ParkingService service) {

        System.out.print("\nEnter Vehicle Number: ");

        String number = readVehicleNumber();

        try {
            service.findParkedVehicle(number);

        } catch (VehicleNotFoundException e) {
            System.out.println("Search Error: " + e.getMessage());
        }
    }

    // Display vehicle indexes
    public static void displayVehicleNumberIndexes(VehicleService service) {

        System.out.println("Registration order: "
                + service.getVehicleNumbersInRegistrationOrder());

        System.out.println("Sorted vehicle numbers: "
                + service.getSortedVehicleNumbers());
    }

    // Display waiting vehicles
    public static void displayWaitingVehicles(ParkingService service) {

        if (service.getWaitingVehicleCount() == 0) {
            System.out.println("No vehicles are waiting for parking.");
            return;
        }

        System.out.println("Waiting vehicle numbers: "
                + service.getWaitingVehicleNumbers());
    }

    // Process next waiting vehicle
    public static void processNextWaitingVehicle(ParkingService service) {

        try {

            if (!service.processNextWaitingVehicle()) {
                System.out.println("No vehicles are waiting for parking.");
            }

        } catch (ParkingFullException e) {
            System.out.println("Parking Error: " + e.getMessage());
        }
    }

    // Submit priority parking request
    public static void submitPriorityParkingRequest(
            VehicleService vehicleService,
            ParkingService parkingService) {

        System.out.print("Enter Vehicle Number: ");

        Vehicle vehicle =
                vehicleService.searchByVehicleNumber(readVehicleNumber());

        if (vehicle == null) {
            System.out.println("Vehicle is not registered!");
            return;
        }

        int priority = readInt(
                "Enter request priority (higher number = higher priority): ");

        parkingService.submitPriorityParkingRequest(vehicle, priority);

        System.out.println("Priority parking request submitted.");
    }

    // Process next priority request
    public static void processNextPriorityRequest(ParkingService service) {

        try {

            if (!service.processNextPriorityRequest()) {
                System.out.println("No priority parking requests are pending.");
            }

        } catch (ParkingFullException e) {
            System.out.println("Parking Error: " + e.getMessage());
        }
    }

    // Display parking activities
    public static void displayParkingActivities(ParkingService service) {

        if (service.getParkingActivities().isEmpty()) {
            System.out.println("No parking activities recorded yet.");
            return;
        }

        System.out.println("Activity log (RELEASED entries are added at the front, "
                + "PARKED entries at the back):");
        for (String activity : service.getParkingActivities()) {
            System.out.println(activity);
        }
    }

    // Unregister vehicle
    public static void unregisterVehicle(VehicleService service, ParkingService parkingService) {

        System.out.print("Enter Vehicle Number to unregister: ");

        String number = readVehicleNumber();

        if (service.searchByVehicleNumber(number) == null) {
            System.out.println("Vehicle is not registered!");
            return;
        }

        if (parkingService.isParked(number)) {
            System.out.println("Vehicle is currently parked. Release it before unregistering.");
            return;
        }

        if (databaseMode) {
            try {
                vehicleDAO.deleteByRegistrationNo(number);
            } catch (SQLIntegrityConstraintViolationException e) {
                System.out.println("Cannot unregister: this vehicle has parking history in the "
                        + "database, and history is never deleted. It stays registered.");
                return;
            } catch (SQLException e) {
                System.out.println("Unregister failed: " + e.getMessage());
                return;
            }
        }

        service.unregisterVehicle(number);
        parkingService.removeVehicleFromQueues(number);
        System.out.println("Vehicle unregistered successfully.");
    }

    // Display sorted vehicles
    public static void displaySortedVehicles(
            String heading,
            java.util.List<Vehicle> vehicles) {

        System.out.println("\n========== " + heading + " ==========");

        if (vehicles.isEmpty()) {
            System.out.println("No vehicles registered yet.");
            return;
        }

        for (Vehicle vehicle : vehicles) {
            vehicle.displayDetails();
            System.out.println("-----------------------------------");
        }
    }

    // Display vehicle collection summary
    public static void displayVehicleCollectionSummary(VehicleService service) {

        Vehicle minimum = service.getMinimumVehicleByRegistrationNumber();

        Vehicle maximum = service.getMaximumVehicleByRegistrationNumber();

        if (minimum == null) {
            System.out.println("No vehicles registered yet.");
            return;
        }

        System.out.println("Minimum registration number: "
                + minimum.getVehicleNumber());

        System.out.println("Maximum registration number: "
                + maximum.getVehicleNumber());

        System.out.print("Enter an owner name to count: ");

        String ownerName = readNonEmpty();

        System.out.println("Vehicles registered to " + ownerName + ": "
                + service.countVehiclesByOwnerName(ownerName));
    }

    // Search vehicle using collections
    public static void searchVehicleUsingCollections(VehicleService service) {

        System.out.print("Enter Vehicle Number: ");

        Vehicle vehicle =
                service.findVehicleByRegistrationNumber(readVehicleNumber());

        if (vehicle == null) {
            System.out.println("Vehicle not registered!");

        } else {
            vehicle.displayDetails();
        }
    }

    // Stop background tasks
    public static void stopParkingBackgroundTasks(
            ParkingBackgroundService backgroundService) {

        try {
            backgroundService.stopBackgroundTasks();

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            System.out.println("Interrupted while stopping background tasks.");
        }
    }

    // Trace thread lifecycle
    public static void traceThreadLifecycle() {

        try {
            ThreadLifecycleDemo.traceLifecycle();

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            System.out.println("Lifecycle trace interrupted.");
        }
    }

    // Compare execution modes
    public static void compareExecutionModes() {

        try {
            ConcurrencyDemo.compareSequentialAndConcurrentExecution();

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            System.out.println("Execution comparison interrupted.");
        }
    }

    // Display background thread status
    public static void displayBackgroundThreadStatus(
            ParkingBackgroundService backgroundService) {

        System.out.println("Request processor state: "
                + backgroundService.getRequestProcessorState()
                + ", priority: "
                + backgroundService.getRequestProcessorPriority());

        System.out.println("Status monitor state: "
                + backgroundService.getStatusMonitorState()
                + ", daemon: "
                + backgroundService.isStatusMonitorDaemon()
                + ", priority: "
                + backgroundService.getStatusMonitorPriority());
    }

    // Search database parking history
    public static void searchDatabaseParkingHistory(ParkingHistoryDAO historyDAO) {

        System.out.print("\nEnter Vehicle Registration Number: ");

        String registrationNo = readVehicleNumber();

        historyDAO.searchHistoryByVehicle(registrationNo);
    }

    // Read a line; stops the app cleanly if input has ended
    private static String readLine() {
        if (!sc.hasNextLine()) {
            throw new InputClosedException();
        }
        return sc.nextLine();
    }

    // Read integer safely
    public static int readInt(String message) {

        while (true) {

            System.out.print(message);

            String input = readLine().trim();

            try {
                return Integer.parseInt(input);

            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid number!");
            }
        }
    }

    // Read non-empty String
    public static String readNonEmpty() {

        while (true) {

            String input = readLine().trim();

            if (!input.isEmpty()) {
                return input;
            }

            System.out.print("Input cannot be empty. Enter again: ");
        }
    }

    // Read vehicle number
    public static String readVehicleNumber() {

        return readNonEmpty().toUpperCase(Locale.ROOT);
    }
}
//complete