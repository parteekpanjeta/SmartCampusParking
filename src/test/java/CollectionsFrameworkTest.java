import exception.ParkingFullException;
import model.Bike;
import model.Car;
import model.ElectricCar;
import model.Vehicle;
import service.ParkingService;
import service.ParkingBackgroundService;
import service.ThreadLifecycleDemo;
import service.ConcurrencyDemo;
import service.VehicleService;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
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
import java.util.concurrent.atomic.AtomicInteger;

public class CollectionsFrameworkTest {

    public static void main(String[] args) throws Exception {
        testVehicleCollections();
        testComparableAndCollectionsUtilities();
        testParkingQueuesAndReports();
        testBackgroundParkingTasks();
        testThreadLifecycleAndExecutionModes();
        testSimultaneousParkingAndRelease();
        System.out.println("CollectionsFrameworkTest passed.");
    }

    private static void testComparableAndCollectionsUtilities() {
        VehicleService service = new VehicleService();
        check(service.getMinimumVehicleByRegistrationNumber() == null
                        && service.getMaximumVehicleByRegistrationNumber() == null,
                "min/max should handle an empty vehicle list");
        check(service.findVehicleByRegistrationNumber("none") == null,
                "binary search should return null for an empty list");

        Vehicle car = new Car("Q-2", "Same", "S1");
        Vehicle bike = new Bike("A-1", "same", "S2");
        Vehicle electricCar = new ElectricCar("B-3", "Bea", "S3");
        Vehicle ownerless = new Bike("N-0", null, "S4");
        service.registerVehicle(car);
        service.registerVehicle(bike);
        service.registerVehicle(electricCar);
        service.registerVehicle(ownerless);

        check(vehicleNumbers(service.getVehiclesSortedNaturally())
                        .equals(Arrays.asList("A-1", "B-3", "N-0", "Q-2")),
                "Comparable natural order was incorrect");
        check(vehicleNumbers(service.getVehiclesSortedByRegistrationNumber())
                        .equals(Arrays.asList("A-1", "B-3", "N-0", "Q-2")),
                "registration number comparator order was incorrect");
        check(vehicleNumbers(service.getVehiclesSortedByOwnerName())
                        .equals(Arrays.asList("N-0", "B-3", "A-1", "Q-2")),
                "owner comparator order or tie-breaking was incorrect");
        check(vehicleNumbers(service.getVehiclesSortedByVehicleType())
                        .equals(Arrays.asList("Q-2", "A-1", "N-0", "B-3")),
                "vehicle type comparator order was incorrect");
        check(vehicleNumbers(service.getVehiclesInReverseRegistrationOrder())
                        .equals(Arrays.asList("Q-2", "N-0", "B-3", "A-1")),
                "Collections.reverse did not reverse the sorted copy");
        check(service.getVehicleNumbersInRegistrationOrder()
                        .equals(Arrays.asList("Q-2", "A-1", "B-3", "N-0")),
                "sorting changed registration insertion order");
        check(service.getMinimumVehicleByRegistrationNumber() == bike,
                "Collections.min did not return the lowest registration");
        check(service.getMaximumVehicleByRegistrationNumber() == car,
                "Collections.max did not return the highest registration");
        check(service.countVehiclesByOwnerName("SAME") == 2,
                "Collections.frequency did not count owner names case-insensitively");
        check(service.findVehicleByRegistrationNumber("a-1") == bike,
                "binary search did not find a normalized registration");
        check(service.findVehicleByRegistrationNumber("missing") == null,
                "binary search returned a result for a missing registration");
    }

    private static void testVehicleCollections() {
        VehicleService service = new VehicleService();
        check(service.getTotalVehicles() == 0, "new vehicle collection was not empty");
        check(service.searchByVehicleNumber("missing") == null,
                "empty vehicle index returned a result");
        check(service.getVehicleNumbersInRegistrationOrder().isEmpty()
                        && service.getSortedVehicleNumbers().isEmpty(),
                "empty vehicle number indexes were not empty");
        Vehicle zulu = new Car("z-9", "Zoe", "S1");
        Vehicle alpha = new Bike("a-1", "Ari", "S2");

        service.registerVehicle(zulu);
        service.registerVehicle(alpha);
        service.registerVehicle(new Car("Z-9", "Duplicate", "S3"));

        check(service.getTotalVehicles() == 2, "duplicate registration was stored");
        check(service.searchByVehicleNumber("z-9") == zulu,
                "HashMap lookup did not normalize vehicle numbers");
        check(service.getVehicleNumbersInRegistrationOrder()
                        .equals(Arrays.asList("Z-9", "A-1")),
                "registration order is incorrect");
        check(service.getSortedVehicleNumbers().equals(Arrays.asList("A-1", "Z-9")),
                "sorted vehicle numbers are incorrect");
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            service.displayAllVehicles();
        } finally {
            System.setOut(originalOut);
        }
        check(service.unregisterVehicle("z-9"), "ListIterator did not unregister vehicle");
        check(service.searchByVehicleNumber("Z-9") == null,
                "unregistered vehicle remained in the search index");
        check(service.getTotalVehicles() == 1, "unregister did not update ArrayList");
        check(!service.unregisterVehicle("unknown"), "unknown vehicle was unregistered");
    }

    private static java.util.List<String> vehicleNumbers(
            java.util.List<Vehicle> vehicles) {
        java.util.List<String> vehicleNumbers = new java.util.ArrayList<>();
        for (Vehicle vehicle : vehicles) {
            vehicleNumbers.add(vehicle.getVehicleNumber());
        }
        return vehicleNumbers;
    }

    private static void testParkingQueuesAndReports() throws Exception {
        ParkingService service = new ParkingService();
        check(service.getWaitingVehicleCount() == 0
                        && service.peekNextWaitingVehicle() == null,
                "new waiting queue was not empty");
        check(service.getPendingPriorityRequestCount() == 0
                        && service.peekNextPriorityRequestVehicleNumber() == null,
                "new priority queue was not empty");
        check(service.getSortedParkingReport().isEmpty()
                        && service.getParkingActivities().isEmpty(),
                "new parking reports or activity deque were not empty");
        check(service.getMostVisitedVehicle() == null
                        && service.getLeastVisitedVehicle() == null
                        && service.getParkingReportSortedByVisitCount().isEmpty(),
                "parking report utilities did not handle empty records");
        Vehicle first = new Car("Z-9", "Zoe", "S1");
        Vehicle second = new Car("A-1", "Ari", "S2");
        Vehicle third = new Car("M-5", "Max", "S3");

        service.submitPriorityParkingRequest(first, 1);
        service.submitPriorityParkingRequest(second, 5);
        service.submitPriorityParkingRequest(third, 5);
        check("A-1".equals(service.peekNextPriorityRequestVehicleNumber()),
                "priority queue did not use priority then FIFO order");
        check(service.processNextPriorityRequest(), "priority request was not processed");
        check("M-5".equals(service.peekNextPriorityRequestVehicleNumber()),
                "equal-priority requests did not preserve submission order");
        check(service.processNextPriorityRequest(), "second priority request was not processed");
        check(service.processNextPriorityRequest(), "third priority request was not processed");
        check(!service.processNextPriorityRequest(), "empty priority queue was not handled");

        check(service.getParkingRecordVehicleNumbersInInsertionOrder()
                        .equals(Arrays.asList("A-1", "M-5", "Z-9")),
                "parking records were not retained in insertion order");
        check(service.getSortedParkingReport().keySet()
                        .toString().equals("[A-1, M-5, Z-9]"),
                "parking report was not sorted");
        check(service.getSortedParkingReport().get("A-1") == 1,
                "parking visit count is incorrect");
        check(service.getParkingReportSortedByVisitCount().get(0).getKey().equals("A-1"),
                "parking report did not sort by descending visit count");
        check(service.getMostVisitedVehicle().getKey().equals("A-1")
                        && service.getLeastVisitedVehicle().getKey().equals("A-1"),
                "parking report max/min visit summaries were incorrect");
        check(service.getParkingVisitFrequency("a-1") == 1,
                "parking visit frequency did not count case-insensitively");

        service.releaseVehicle("A-1");
        check(service.getParkingActivities().get(0).startsWith("RELEASED:"),
                "release activity was not added to the front of the deque");
        check(service.getParkingActivities().get(1).startsWith("PARKED:"),
                "park activity was not retained at the back of the deque");
        service.parkVehicle(second);
        check(service.getSortedParkingReport().get("A-1") == 2,
                "re-parking did not increment the sorted report visit count");
        check(service.getParkingVisitFrequency("A-1") == 2,
                "parking visit frequency did not update after re-parking");
        check(service.getMostVisitedVehicle().getKey().equals("A-1")
                        && service.getLeastVisitedVehicle().getKey().equals("M-5"),
                "parking report extrema were incorrect after a repeat visit");
        check(service.getParkingReportSortedByVisitCount().toString()
                        .equals("[A-1=2, M-5=1, Z-9=1]"),
                "parking report visit-count ordering or tie-break was incorrect");
        check(service.getParkingRecordVehicleNumbersInInsertionOrder()
                        .equals(Arrays.asList("A-1", "M-5", "Z-9", "A-1")),
                "re-parking changed parking-record insertion order");
        check(service.getParkingActivities().get(
                        service.getParkingActivities().size() - 1).startsWith("PARKED:"),
                "new parking activity was not added to the deque back");
        PrintStream parkingOutput = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            service.displayParkingHistory();
        } finally {
            System.setOut(parkingOutput);
        }

        ParkingService fullService = new ParkingService();
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            for (int i = 1; i <= 40; i++) {
                fullService.parkVehicle(new Bike("B-" + i, "Owner", "S" + i));
            }

            Vehicle waitingFirst = new Bike("B-41", "Owner", "S41");
            Vehicle waitingSecond = new Bike("B-42", "Owner", "S42");
            expectParkingFull(fullService, waitingFirst);
            expectParkingFull(fullService, waitingSecond);
            check(fullService.getWaitingVehicleCount() == 2,
                    "full lot did not add vehicles to the waiting queue");
            check(fullService.getWaitingVehicleNumbers()
                            .equals(Arrays.asList("B-41", "B-42")),
                    "LinkedList waiting order was not FIFO");

            fullService.releaseVehicle("B-1");
            check(fullService.getAvailableSlotCount() == 81,
                    "releasing a bike did not free its slot");
            check(fullService.processNextWaitingVehicle(),
                    "Queue did not process the next waiting vehicle");
            check(fullService.getWaitingVehicleNumbers().equals(Arrays.asList("B-42")),
                    "processing the queue did not remove the first vehicle");
            check(fullService.getOccupiedSlotCount() == 40,
                    "processed waiting vehicle was not parked");
            expectWaitingVehicleStillQueued(fullService);
            ParkingService emptyService = new ParkingService();
            check(emptyService.getWaitingVehicleCount() == 0,
                    "new parking service unexpectedly has a waiting vehicle");
            check(!emptyService.processNextWaitingVehicle(),
                    "empty waiting queue was not handled");
        } finally {
            System.setOut(originalOut);
        }
    }

    private static void testBackgroundParkingTasks() throws Exception {
        ParkingService parkingService = new ParkingService();
        ParkingBackgroundService backgroundService =
                new ParkingBackgroundService(parkingService);
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            backgroundService.startBackgroundTasks();
            check(backgroundService.getStatusMonitorState().equals("RUNNABLE")
                            || backgroundService.getStatusMonitorState()
                            .equals("TIMED_WAITING"),
                    "daemon status monitor did not start");
            check(backgroundService.isStatusMonitorDaemon(),
                    "status monitor should be a daemon thread");
            check(backgroundService.getRequestProcessorPriority() == Thread.NORM_PRIORITY,
                    "request processor priority was not normal");
            check(backgroundService.getStatusMonitorPriority() == Thread.MIN_PRIORITY,
                    "status monitor priority was not minimum");

            parkingService.submitPriorityParkingRequest(
                    new Car("BG-1", "Background", "S-BG"), 10);
            long deadline = System.nanoTime() + 2_000_000_000L;
            while (parkingService.getParkingRecordVehicleNumbersInInsertionOrder().isEmpty()
                    && System.nanoTime() < deadline) {
                Thread.yield();
            }
            check(parkingService.getParkingRecordVehicleNumbersInInsertionOrder()
                            .equals(Arrays.asList("BG-1")),
                    "background worker did not process a parking request");
            backgroundService.stopBackgroundTasks();
            check(backgroundService.getRequestProcessorState().equals("NOT_STARTED")
                            && backgroundService.getStatusMonitorState().equals("NOT_STARTED"),
                    "background threads were not joined and cleared at shutdown");
        } finally {
            try {
                backgroundService.stopBackgroundTasks();
            } finally {
                System.setOut(originalOut);
            }
        }
    }

    private static void testThreadLifecycleAndExecutionModes() throws Exception {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream capturedOutput = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(capturedOutput));
            ThreadLifecycleDemo.traceLifecycle();
            ConcurrencyDemo.compareSequentialAndConcurrentExecution();
        } finally {
            System.setOut(originalOut);
        }
        String output = capturedOutput.toString();
        check(output.contains("NEW: NEW")
                        && output.contains("RUNNABLE: RUNNABLE")
                        && output.contains("WAITING: WAITING")
                        && output.contains("BLOCKED: BLOCKED")
                        && output.contains("TIMED_WAITING: TIMED_WAITING")
                        && output.contains("TERMINATED: TERMINATED"),
                "thread lifecycle trace did not report all required states");
        check(output.contains("Sequential elapsed:")
                        && output.contains("Concurrent elapsed:")
                        && output.contains("Concurrency is overlapping progress"),
                "execution comparison did not explain concurrency and parallelism");
        check(output.contains("Task A running on main")
                        && output.contains("concurrent-task-a"),
                "run() versus start() thread execution was not demonstrated");
    }

    private static void testSimultaneousParkingAndRelease() throws Exception {
        final int simultaneousThreads = 20;
        final int carCapacity = 40;
        final int parkingRequests = 80;
        ParkingService service = new ParkingService();
        ExecutorService executor = Executors.newFixedThreadPool(simultaneousThreads);
        PrintStream originalOut = System.out;
        try {
            System.setOut(new PrintStream(new ByteArrayOutputStream()));
            AtomicInteger maximumObservedOccupancy = new AtomicInteger();
            List<Runnable> parkTasks = new ArrayList<>();
            for (int i = 1; i <= parkingRequests; i++) {
                final int vehicleNumber = i;
                parkTasks.add(() -> {
                    try {
                        service.parkVehicle(new Car(
                                "RACE-" + vehicleNumber, "Owner", "S" + vehicleNumber));
                    } catch (ParkingFullException expected) {
                        // The remaining valid requests are safely queued when all car slots are used.
                    }
                    maximumObservedOccupancy.accumulateAndGet(
                            service.getOccupiedSlotCount(), Math::max);
                });
            }
            runSimultaneously(executor, parkTasks, simultaneousThreads);

            Map<String, String> assignments = service.getActiveParkingAssignments();
            Set<String> uniqueSlotIds = new HashSet<>(assignments.values());
            check(assignments.size() == carCapacity,
                    "concurrent requests exceeded or failed to fill car capacity");
            check(uniqueSlotIds.size() == assignments.size(),
                    "two concurrent vehicles were assigned the same parking slot");
            check(service.getOccupiedSlotCount() == carCapacity,
                    "occupied parking slots exceeded the car-zone capacity");
            check(service.getWaitingVehicleCount() == parkingRequests - carCapacity,
                    "overflow parking requests were not safely queued");
            check(maximumObservedOccupancy.get() <= carCapacity,
                    "observed parking occupancy exceeded capacity");

            List<Runnable> releaseTasks = new ArrayList<>();
            for (String vehicleNumber : assignments.keySet()) {
                releaseTasks.add(() -> {
                    try {
                        service.releaseVehicle(vehicleNumber);
                    } catch (Exception e) {
                        throw new AssertionError(
                                "Concurrent exit failed for " + vehicleNumber, e);
                    }
                });
            }
            runSimultaneously(executor, releaseTasks, simultaneousThreads);
            check(service.getOccupiedSlotCount() == 0,
                    "simultaneous exits did not release all active slots");
            check(service.getAvailableSlotCount() == 120,
                    "simultaneous exits left a slot marked occupied");
            check(service.getActiveParkingAssignments().isEmpty(),
                    "active assignments remained after simultaneous exits");
        } finally {
            try {
                executor.shutdownNow();
                check(executor.awaitTermination(10, TimeUnit.SECONDS),
                        "concurrency test workers did not terminate");
            } finally {
                System.setOut(originalOut);
            }
        }
    }

    private static void runSimultaneously(
            ExecutorService executor, List<Runnable> tasks, int parallelism)
            throws Exception {
        CountDownLatch ready = new CountDownLatch(parallelism);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (Runnable task : tasks) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    task.run();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Concurrency test interrupted.", e);
                }
            }));
        }

        try {
            check(ready.await(5, TimeUnit.SECONDS),
                    "concurrent test workers did not become ready");
        } finally {
            start.countDown();
        }
        for (Future<?> future : futures) {
            future.get(10, TimeUnit.SECONDS);
        }
    }

    private static void expectParkingFull(ParkingService service, Vehicle vehicle)
            throws Exception {
        try {
            service.parkVehicle(vehicle);
            throw new AssertionError("Expected parking capacity exception.");
        } catch (ParkingFullException expected) {
            check(expected.getMessage().contains("waiting list"),
                    "capacity exception did not explain waiting-list behavior");
        }
    }

    private static void expectWaitingVehicleStillQueued(ParkingService service)
            throws Exception {
        try {
            service.processNextWaitingVehicle();
            throw new AssertionError("Expected waiting vehicle to remain queued.");
        } catch (ParkingFullException expected) {
            check(service.getWaitingVehicleNumbers().equals(Arrays.asList("B-42")),
                    "full lot did not retain the waiting vehicle");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
