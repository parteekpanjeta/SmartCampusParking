package service;

import model.Vehicle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.ListIterator;

public class VehicleService {

    private final ArrayList<Vehicle> vehicles;
    private final Set<String> registeredVehicleNumbers;
    private final LinkedHashSet<String> vehicleNumbersInRegistrationOrder;
    private final TreeSet<String> sortedVehicleNumbers;
    private final Map<String, Vehicle> vehiclesByNumber;

    public VehicleService() {
        vehicles = new ArrayList<>();
        registeredVehicleNumbers = new HashSet<>();
        vehicleNumbersInRegistrationOrder = new LinkedHashSet<>();
        sortedVehicleNumbers = new TreeSet<>();
        vehiclesByNumber = new HashMap<>();
    }

    public synchronized void registerVehicle(Vehicle vehicle) {
        registerVehicle(vehicle, true);
    }

    /** @param announce false to stay silent (used when loading vehicles from the database) */
    public synchronized void registerVehicle(Vehicle vehicle, boolean announce) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle cannot be null.");
        }

        String vehicleNumber = normalizeVehicleNumber(vehicle.getVehicleNumber());
        if (!registeredVehicleNumbers.add(vehicleNumber)) {
            if (announce) {
                System.out.println("Vehicle is already registered!");
            }
            return;
        }

        vehicles.add(vehicle);
        vehicleNumbersInRegistrationOrder.add(vehicleNumber);
        sortedVehicleNumbers.add(vehicleNumber);
        vehiclesByNumber.put(vehicleNumber, vehicle);
        if (announce) {
            System.out.println("Vehicle registered successfully!");
        }
    }

    /** Replaces the registered vehicle with the same number (or registers it if it is new). */
    public synchronized void updateVehicle(Vehicle vehicle) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle cannot be null.");
        }
        String vehicleNumber = normalizeVehicleNumber(vehicle.getVehicleNumber());
        if (!registeredVehicleNumbers.contains(vehicleNumber)) {
            registerVehicle(vehicle, false);
            return;
        }
        ListIterator<Vehicle> iterator = vehicles.listIterator();
        while (iterator.hasNext()) {
            if (normalizeVehicleNumber(iterator.next().getVehicleNumber()).equals(vehicleNumber)) {
                iterator.set(vehicle);
                break;
            }
        }
        vehiclesByNumber.put(vehicleNumber, vehicle);
    }

    public synchronized void displayAllVehicles() {
        if (vehicles.isEmpty()) {
            System.out.println("No vehicles registered yet.");
            return;
        }

        System.out.println("\n========== REGISTERED VEHICLES ==========");
        Iterator<Vehicle> iterator = vehicles.iterator();
        while (iterator.hasNext()) {
            iterator.next().displayDetails();
            System.out.println("-----------------------------------");
        }
    }

    public synchronized Vehicle searchByVehicleNumber(String vehicleNumber) {
        return vehiclesByNumber.get(normalizeVehicleNumber(vehicleNumber));
    }

    public synchronized void searchByStudentId(String studentId) {
        boolean found = false;
        for (Vehicle vehicle : vehicles) {
            if (vehicle.getStudentId() != null
                    && vehicle.getStudentId().equalsIgnoreCase(studentId)) {
                vehicle.displayDetails();
                found = true;
            }
        }

        if (!found) {
            System.out.println("No vehicle found for this Student ID.");
        }
    }

    public synchronized boolean unregisterVehicle(String vehicleNumber) {
        String normalizedNumber = normalizeVehicleNumber(vehicleNumber);
        ListIterator<Vehicle> iterator = vehicles.listIterator();
        while (iterator.hasNext()) {
            Vehicle vehicle = iterator.next();
            if (normalizeVehicleNumber(vehicle.getVehicleNumber())
                    .equals(normalizedNumber)) {
                iterator.remove();
                registeredVehicleNumbers.remove(normalizedNumber);
                vehicleNumbersInRegistrationOrder.remove(normalizedNumber);
                sortedVehicleNumbers.remove(normalizedNumber);
                vehiclesByNumber.remove(normalizedNumber);
                return true;
            }
        }
        return false;
    }

    public synchronized List<String> getVehicleNumbersInRegistrationOrder() {
        return Collections.unmodifiableList(
                new ArrayList<>(vehicleNumbersInRegistrationOrder));
    }

    public synchronized List<String> getSortedVehicleNumbers() {
        return Collections.unmodifiableList(new ArrayList<>(sortedVehicleNumbers));
    }

    public synchronized List<Vehicle> getVehiclesSortedNaturally() {
        ArrayList<Vehicle> sortedVehicles = new ArrayList<>(vehicles);
        Collections.sort(sortedVehicles);
        return Collections.unmodifiableList(sortedVehicles);
    }

    public synchronized List<Vehicle> getVehiclesSortedByRegistrationNumber() {
        return sortVehicles(VehicleComparators.BY_REGISTRATION_NUMBER);
    }

    public synchronized List<Vehicle> getVehiclesSortedByOwnerName() {
        return sortVehicles(VehicleComparators.BY_OWNER_NAME);
    }

    public synchronized List<Vehicle> getVehiclesSortedByVehicleType() {
        return sortVehicles(VehicleComparators.BY_VEHICLE_TYPE);
    }

    public synchronized List<Vehicle> getVehiclesInReverseRegistrationOrder() {
        ArrayList<Vehicle> sortedVehicles =
                new ArrayList<>(getVehiclesSortedByRegistrationNumber());
        Collections.reverse(sortedVehicles);
        return Collections.unmodifiableList(sortedVehicles);
    }

    public synchronized Vehicle findVehicleByRegistrationNumber(String vehicleNumber) {
        String normalizedNumber = normalizeVehicleNumber(vehicleNumber);
        ArrayList<String> sortedNumbers = new ArrayList<>(sortedVehicleNumbers);
        int index = Collections.binarySearch(sortedNumbers, normalizedNumber);
        return index >= 0 ? vehiclesByNumber.get(sortedNumbers.get(index)) : null;
    }

    public synchronized Vehicle getMinimumVehicleByRegistrationNumber() {
        return vehicles.isEmpty() ? null : Collections.min(vehicles);
    }

    public synchronized Vehicle getMaximumVehicleByRegistrationNumber() {
        return vehicles.isEmpty() ? null : Collections.max(vehicles);
    }

    public synchronized int countVehiclesByOwnerName(String ownerName) {
        if (ownerName == null) {
            return 0;
        }

        ArrayList<String> normalizedOwnerNames = new ArrayList<>();
        for (Vehicle vehicle : vehicles) {
            String registeredOwnerName = vehicle.getOwnerName();
            normalizedOwnerNames.add(registeredOwnerName == null
                    ? null
                    : registeredOwnerName.toLowerCase(Locale.ROOT));
        }
        return Collections.frequency(
                normalizedOwnerNames, ownerName.toLowerCase(Locale.ROOT));
    }

    public synchronized int getTotalVehicles() {
        return vehicles.size();
    }

    private String normalizeVehicleNumber(String vehicleNumber) {
        if (vehicleNumber == null || vehicleNumber.trim().isEmpty()) {
            throw new IllegalArgumentException("Vehicle number cannot be empty.");
        }
        return vehicleNumber.trim().toUpperCase(Locale.ROOT);
    }

    private List<Vehicle> sortVehicles(java.util.Comparator<Vehicle> comparator) {
        ArrayList<Vehicle> sortedVehicles = new ArrayList<>(vehicles);
        Collections.sort(sortedVehicles, comparator);
        return Collections.unmodifiableList(sortedVehicles);
    }
}
