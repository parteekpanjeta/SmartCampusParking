package service;

import model.Vehicle;
import model.VehicleType;
import model.ParkingSlot;
import model.ParkingRecord;

import exception.ParkingFullException;
import exception.PersistenceException;
import exception.VehicleNotFoundException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.TreeMap;
import java.util.TreeSet;

public class ParkingService {

    private static final int SLOTS_PER_ZONE = 40;

    // Shared mutable state is guarded by this service's intrinsic lock.
    private ArrayList<ParkingSlot> parkingSlots;
    private final LinkedHashMap<Integer, ParkingRecord> parkingRecords;
    private final LinkedList<Vehicle> waitingVehicles;
    private final Queue<Vehicle> waitingQueue;
    private final PriorityQueue<ParkingRequest> priorityRequests;
    private final Deque<String> parkingActivities;

    private int recordCounter;
    private long requestSequence;

    // Optional write-through persistence (null = memory-only).
    private volatile ParkingStore parkingStore;

    // Constructor
    public ParkingService() {
        parkingSlots = new ArrayList<>();
        parkingRecords = new LinkedHashMap<>();
        waitingVehicles = new LinkedList<>();
        waitingQueue = waitingVehicles;
        priorityRequests = new PriorityQueue<>(
                Comparator.comparingInt(ParkingRequest::getPriority)
                        .reversed()
                        .thenComparingLong(ParkingRequest::getSequence));
        parkingActivities = new ArrayDeque<>();
        recordCounter = 1;
        requestSequence = 0;
        initializePredefinedSlots();
    }

    public void setParkingStore(ParkingStore parkingStore) {
        this.parkingStore = parkingStore;
    }

    // Load 40 predefined slots in each vehicle-specific zone.
    private void initializePredefinedSlots() {

        String[] zones = {"A", "B", "C"};
        VehicleType[] vehicleTypes = {
                VehicleType.CAR,
                VehicleType.BIKE,
                VehicleType.ELECTRIC_CAR
        };

        for (int zoneIndex = 0; zoneIndex < zones.length; zoneIndex++) {
            for (int slotNumber = 1; slotNumber <= SLOTS_PER_ZONE; slotNumber++) {
                String slotId = String.format("%s-%02d", zones[zoneIndex], slotNumber);
                parkingSlots.add(new ParkingSlot(
                        slotId,
                        zones[zoneIndex],
                        vehicleTypes[zoneIndex]
                ));
            }
        }
    }

    // Add parking slot
    public synchronized void addParkingSlot(ParkingSlot slot) {

        for (int i = 0; i < parkingSlots.size(); i++) {

            if (parkingSlots.get(i).getSlotId()
                    .equalsIgnoreCase(slot.getSlotId())) {

                System.out.println("Slot already exists!");
                return;
            }
        }

        parkingSlots.add(slot);

        System.out.println("Parking slot added successfully!");
    }

    /**
     * Makes sure the in-memory lot has at least {@code total} slots for the vehicle type.
     * Used when the database holds more slots than the built-in 40 per type, so the
     * in-memory capacity check never blocks a slot the database could still give out.
     */
    public synchronized void ensureCapacity(VehicleType type, int total) {
        int existing = 0;
        for (ParkingSlot slot : parkingSlots) {
            if (slot.getAllowedVehicleType() == type) {
                existing++;
            }
        }
        for (int n = existing + 1; n <= total; n++) {
            parkingSlots.add(new ParkingSlot("EXT-" + type.getDbCode() + "-" + n, "EXT", type));
        }
    }

    // Display all parking slots
    public synchronized void displayAllSlots() {

        if (parkingSlots.isEmpty()) {
            System.out.println("No parking slots available.");
            return;
        }

        for (int i = 0; i < parkingSlots.size(); i++) {
            parkingSlots.get(i).displaySlotDetails();
        }
    }

    // Display available slots
    public synchronized void displayAvailableSlots() {

        boolean found = false;

        for (int i = 0; i < parkingSlots.size(); i++) {

            ParkingSlot slot = parkingSlots.get(i);

            if (slot.isAvailable()) {
                slot.displaySlotDetails();
                found = true;
            }
        }

        if (!found) {
            System.out.println("No available parking slots!");
        }
    }

    // Park vehicle
    public void parkVehicle(Vehicle vehicle)
            throws ParkingFullException {

        synchronized (this) {
            if (isActivelyParked(vehicle.getVehicleNumber())) {
                removeWaitingVehicle(vehicle);
                System.out.println("Vehicle is already parked!");
                return;
            }

            if (tryPark(vehicle, true)) {
                removeWaitingVehicle(vehicle);
                return;
            }

            enqueueWaitingVehicle(vehicle);
            throw new ParkingFullException(
                    "No suitable parking slot available for "
                            + vehicle.getVehicleType()
                            + ". Vehicle added to the waiting list."
            );
        }
    }

    /**
     * Claims the first free slot of the vehicle's type. When a store is configured the entry is
     * saved first; if saving fails the slot claim is undone, so memory and database never diverge.
     *
     * @param persist false only when rebuilding state that already exists in the database
     * @return false when no slot is free (in memory or in the store)
     */
    private boolean tryPark(Vehicle vehicle, boolean persist) {
        for (int i = 0; i < parkingSlots.size(); i++) {

            ParkingSlot slot = parkingSlots.get(i);

            if (slot.getAllowedVehicleType() != vehicle.getVehicleType()) {
                continue;
            }

            synchronized (slot) {
                if (!slot.isAvailable() || !slot.occupySlot()) {
                    continue;
                }

                ParkingStore store = parkingStore;
                if (persist && store != null) {
                    try {
                        store.recordEntry(vehicle.getVehicleNumber());
                    } catch (ParkingFullException e) {
                        slot.releaseSlot();
                        return false;
                    } catch (Exception e) {
                        slot.releaseSlot();
                        throw new PersistenceException("Could not save parking entry for "
                                + vehicle.getVehicleNumber() + ": " + e.getMessage(), e);
                    }
                }

                ParkingRecord record = new ParkingRecord(recordCounter, vehicle, slot);
                parkingRecords.put(record.getRecordId(), record);
                recordCounter++;

                if (persist) {
                    parkingActivities.addLast("PARKED: "
                            + vehicle.getVehicleNumber() + " -> " + slot.getSlotId());
                    System.out.println("Vehicle parked successfully!");
                    System.out.println("Allocated Slot: " + slot.getSlotId());
                } else {
                    parkingActivities.addLast("RESTORED: "
                            + vehicle.getVehicleNumber() + " -> " + slot.getSlotId());
                }
                return true;
            }
        }
        return false;
    }

    /** Re-creates an in-memory parking record for a vehicle the database says is parked. */
    public synchronized boolean restoreActiveParking(Vehicle vehicle) {
        if (isActivelyParked(vehicle.getVehicleNumber())) {
            return true;
        }
        return tryPark(vehicle, false);
    }

    public synchronized boolean isParked(String vehicleNumber) {
        return vehicleNumber != null
                && isActivelyParked(vehicleNumber.trim().toUpperCase(Locale.ROOT));
    }

    /** Drops a vehicle from the waiting list and priority queue (used when it is unregistered). */
    public synchronized void removeVehicleFromQueues(String vehicleNumber) {
        String number = vehicleNumber.trim().toUpperCase(Locale.ROOT);
        waitingVehicles.removeIf(v -> v.getVehicleNumber().equals(number));
        priorityRequests.removeIf(r -> r.getVehicle().getVehicleNumber().equals(number));
    }

    private boolean isActivelyParked(String vehicleNumber) {
        for (ParkingRecord record : parkingRecords.values()) {
            if (record.getVehicle().getVehicleNumber().equals(vehicleNumber)
                    && record.getExitTime() == null) {
                return true;
            }
        }
        return false;
    }

    // Release vehicle
    public synchronized void releaseVehicle(String vehicleNumber)
            throws VehicleNotFoundException {

        vehicleNumber = vehicleNumber.toUpperCase(Locale.ROOT);

        for (ParkingRecord record : parkingRecords.values()) {

            if (record.getVehicle().getVehicleNumber()
                    .equals(vehicleNumber)
                    && record.getExitTime() == null) {

                // Save the exit first: if the database fails, nothing has changed yet.
                ParkingStore store = parkingStore;
                if (store != null) {
                    try {
                        if (!store.recordExit(vehicleNumber)) {
                            System.out.println("Warning: no active parking record was found "
                                    + "in the database for " + vehicleNumber + ".");
                        }
                    } catch (Exception e) {
                        throw new PersistenceException("Could not save parking exit for "
                                + vehicleNumber + ": " + e.getMessage(), e);
                    }
                }

                record.recordExit();
                // Releases go to the FRONT and parks to the BACK of the deque (CE-2 deque demo).
                parkingActivities.addFirst("RELEASED: "
                        + record.getVehicle().getVehicleNumber() + " <- "
                        + record.getParkingSlot().getSlotId());

                System.out.println("Parking slot released successfully!");

                return;
            }
        }

        throw new VehicleNotFoundException(
                "No active parking record found for " + vehicleNumber
        );
    }

    // Find parked vehicle
    public synchronized void findParkedVehicle(String vehicleNumber)
            throws VehicleNotFoundException {

        vehicleNumber = vehicleNumber.toUpperCase(Locale.ROOT);

        for (ParkingRecord record : parkingRecords.values()) {

            if (record.getVehicle().getVehicleNumber()
                    .equals(vehicleNumber)
                    && record.getExitTime() == null) {

                record.displayRecord();

                return;
            }
        }

        throw new VehicleNotFoundException(
                "Vehicle is not currently parked: " + vehicleNumber
        );
    }

    // Display parking history
    public synchronized void displayParkingHistory() {

        if (parkingRecords.isEmpty()) {
            System.out.println("No parking history available.");
            return;
        }

        Iterator<ParkingRecord> iterator = parkingRecords.values().iterator();
        while (iterator.hasNext()) {
            iterator.next().displayRecord();
        }
    }

    /**
     * Parks the first waiting vehicle (in arrival order) that currently has a slot available.
     * Vehicles that still cannot be parked keep their place at the front of the queue.
     *
     * @return false if nobody was waiting
     * @throws ParkingFullException if vehicles are waiting but none of them can be parked yet
     */
    public synchronized boolean processNextWaitingVehicle() throws ParkingFullException {
        if (waitingVehicles.isEmpty()) {
            return false;
        }

        Iterator<Vehicle> iterator = waitingVehicles.iterator();
        while (iterator.hasNext()) {
            Vehicle candidate = iterator.next();

            if (isActivelyParked(candidate.getVehicleNumber())) {
                iterator.remove();   // stale entry
                continue;
            }
            if (tryPark(candidate, true)) {
                iterator.remove();
                return true;
            }
        }

        if (waitingVehicles.isEmpty()) {
            return false;
        }
        throw new ParkingFullException(
                "No waiting vehicle can be parked right now. "
                        + "Vehicles stay on the waiting list.");
    }

    public synchronized void submitPriorityParkingRequest(Vehicle vehicle, int priority) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle cannot be null.");
        }
        priorityRequests.offer(new ParkingRequest(vehicle, priority, requestSequence++));
        notifyAll();
    }

    public synchronized boolean processNextPriorityRequest() throws ParkingFullException {
        ParkingRequest request = priorityRequests.poll();
        if (request == null) {
            return false;
        }
        parkVehicle(request.getVehicle());
        return true;
    }

    public synchronized boolean awaitAndProcessPriorityRequest()
            throws InterruptedException, ParkingFullException {
        while (priorityRequests.isEmpty()) {
            wait();
        }
        return processNextPriorityRequest();
    }

    public synchronized int getWaitingVehicleCount() {
        return waitingQueue.size();
    }

    public synchronized Vehicle peekNextWaitingVehicle() {
        return waitingQueue.peek();
    }

    public synchronized int getPendingPriorityRequestCount() {
        return priorityRequests.size();
    }

    public synchronized String peekNextPriorityRequestVehicleNumber() {
        ParkingRequest request = priorityRequests.peek();
        return request == null ? null : request.getVehicle().getVehicleNumber();
    }

    public synchronized java.util.List<String> getWaitingVehicleNumbers() {
        ArrayList<String> vehicleNumbers = new ArrayList<>();
        for (Vehicle vehicle : waitingVehicles) {
            vehicleNumbers.add(vehicle.getVehicleNumber());
        }
        return Collections.unmodifiableList(vehicleNumbers);
    }

    public synchronized java.util.List<String> getParkingActivities() {
        return Collections.unmodifiableList(new ArrayList<>(parkingActivities));
    }

    public synchronized java.util.List<String> getParkingRecordVehicleNumbersInInsertionOrder() {
        ArrayList<String> vehicleNumbers = new ArrayList<>();
        for (ParkingRecord record : parkingRecords.values()) {
            vehicleNumbers.add(record.getVehicle().getVehicleNumber());
        }
        return Collections.unmodifiableList(vehicleNumbers);
    }

    public synchronized Map<String, String> getActiveParkingAssignments() {
        Map<String, String> assignments = new LinkedHashMap<>();
        for (ParkingRecord record : parkingRecords.values()) {
            if (record.getExitTime() == null) {
                assignments.put(
                        record.getVehicle().getVehicleNumber(),
                        record.getParkingSlot().getSlotId());
            }
        }
        return Collections.unmodifiableMap(assignments);
    }

    public synchronized Map<String, Integer> getSortedParkingReport() {
        TreeMap<String, Integer> report = new TreeMap<>();
        for (ParkingRecord record : parkingRecords.values()) {
            report.merge(record.getVehicle().getVehicleNumber(), 1, Integer::sum);
        }
        return Collections.unmodifiableMap(report);
    }

    public synchronized java.util.List<Map.Entry<String, Integer>> getParkingReportSortedByVisitCount() {
        ArrayList<Map.Entry<String, Integer>> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : getSortedParkingReport().entrySet()) {
            entries.add(new java.util.AbstractMap.SimpleImmutableEntry<>(
                    entry.getKey(), entry.getValue()));
        }
        Collections.sort(entries, Comparator
                .comparingInt((Map.Entry<String, Integer> entry) -> entry.getValue())
                .reversed()
                .thenComparing(Map.Entry::getKey));
        return Collections.unmodifiableList(entries);
    }

    public synchronized Map.Entry<String, Integer> getMostVisitedVehicle() {
        java.util.List<Map.Entry<String, Integer>> entries =
                getParkingReportSortedByVisitCount();
        return entries.isEmpty() ? null : Collections.max(entries,
                Comparator.comparingInt(Map.Entry<String, Integer>::getValue)
                        .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()));
    }

    public synchronized Map.Entry<String, Integer> getLeastVisitedVehicle() {
        java.util.List<Map.Entry<String, Integer>> entries =
                getParkingReportSortedByVisitCount();
        return entries.isEmpty() ? null : Collections.min(entries,
                Comparator.comparingInt(Map.Entry<String, Integer>::getValue)
                        .thenComparing(Map.Entry::getKey));
    }

    public synchronized int getParkingVisitFrequency(String vehicleNumber) {
        if (vehicleNumber == null || vehicleNumber.trim().isEmpty()) {
            return 0;
        }
        return Collections.frequency(
                getParkingRecordVehicleNumbersInInsertionOrder(),
                vehicleNumber.trim().toUpperCase(Locale.ROOT));
    }

    // Count available slots
    public synchronized int getAvailableSlotCount() {

        int count = 0;

        for (int i = 0; i < parkingSlots.size(); i++) {

            if (parkingSlots.get(i).isAvailable()) {
                count++;
            }
        }

        return count;
    }

    // Count occupied slots
    public synchronized int getOccupiedSlotCount() {

        int count = 0;

        for (int i = 0; i < parkingSlots.size(); i++) {

            if (parkingSlots.get(i).isOccupied()) {
                count++;
            }
        }

        return count;
    }

    private void enqueueWaitingVehicle(Vehicle vehicle) {
        for (Vehicle waitingVehicle : waitingVehicles) {
            if (waitingVehicle.getVehicleNumber()
                    .equalsIgnoreCase(vehicle.getVehicleNumber())) {
                return;
            }
        }
        waitingQueue.offer(vehicle);
    }

    private void removeWaitingVehicle(Vehicle vehicle) {
        Iterator<Vehicle> iterator = waitingVehicles.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getVehicleNumber()
                    .equalsIgnoreCase(vehicle.getVehicleNumber())) {
                iterator.remove();
            }
        }
    }

    private static final class ParkingRequest {
        private final Vehicle vehicle;
        private final int priority;
        private final long sequence;

        private ParkingRequest(Vehicle vehicle, int priority, long sequence) {
            this.vehicle = vehicle;
            this.priority = priority;
            this.sequence = sequence;
        }

        private Vehicle getVehicle() {
            return vehicle;
        }

        private int getPriority() {
            return priority;
        }

        private long getSequence() {
            return sequence;
        }
    }
}
