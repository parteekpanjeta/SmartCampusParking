package server.api;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dao.ParkingQueryDAO;
import exception.ParkingFullException;
import exception.VehicleNotFoundException;
import model.Vehicle;
import server.ApiException;
import server.AppContext;
import server.Request;
import server.Router;

/** Parking allocation, release, status and waiting list. All rules live in ParkingService. */
public final class ParkingApi {

    private final AppContext app;
    private final ParkingQueryDAO query = new ParkingQueryDAO();

    private ParkingApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final ParkingApi api = new ParkingApi(app);
        router.add("GET", "/api/parking/active", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.query.findActiveParking();
            }
        }));
        router.add("POST", "/api/parking/allocate", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.allocate(registration(req));
            }
        }));
        router.add("POST", "/api/parking/release", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.release(registration(req));
            }
        }));
        router.add("GET", "/api/parking/status/{registrationNo}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.status(VehicleApi.normalize(req.pathParam("registrationNo")));
            }
        }));
        router.add("GET", "/api/parking/waiting", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.waitingList();
            }
        }));
        router.add("POST", "/api/parking/waiting/process", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.processWaiting();
            }
        }));
    }

    private static String registration(Request req) {
        return VehicleApi.normalize(req.pattern("registrationNo", VehicleApi.REGISTRATION,
                VehicleApi.REGISTRATION_HINT));
    }

    private Object allocate(String number) throws Exception {
        Vehicle vehicle = app.vehicles.findRegistered(number);
        if (vehicle == null) {
            throw new ApiException(404, "Vehicle " + number + " is not registered.");
        }
        if (app.parkingService.isParked(number)) {
            throw new ApiException(409, "Vehicle " + number + " is already parked.");
        }

        try {
            app.parkingService.parkVehicle(vehicle);
        } catch (ParkingFullException e) {
            throw new ApiException(409, e.getMessage()).with("waitingListed", true);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("registrationNo", number);
        body.put("slotNumber", query.findActiveSlotNumber(number));
        body.put("message", "Vehicle " + number + " parked successfully.");
        return body;
    }

    private Object release(String number) throws Exception {
        Map<String, Object> before = query.findLatestRecord(number);
        try {
            app.parkingService.releaseVehicle(number);
        } catch (VehicleNotFoundException e) {
            throw new ApiException(404, e.getMessage());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("registrationNo", number);
        body.put("slotNumber", before == null ? null : before.get("slotNumber"));
        body.put("message", "Vehicle " + number + " released.");
        return body;
    }

    private Object status(String number) throws SQLException {
        Map<String, Object> details = new VehicleLookup().find(number);
        if (details == null) {
            throw new ApiException(404, "Vehicle " + number + " is not registered.");
        }
        Map<String, Object> latest = query.findLatestRecord(number);
        boolean parked = latest != null && "ACTIVE".equals(latest.get("status"));

        Map<String, Object> body = new LinkedHashMap<>(details);
        body.put("parked", parked);
        body.put("waiting", app.parkingService.getWaitingVehicleNumbers().contains(number));
        body.put("currentParking", parked ? latest : null);
        body.put("lastParking", !parked ? latest : null);
        return body;
    }

    private Object waitingList() throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        int position = 1;
        for (String number : app.parkingService.getWaitingVehicleNumbers()) {
            Vehicle vehicle = app.vehicleService.searchByVehicleNumber(number);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("position", position++);
            row.put("registrationNo", number);
            row.put("ownerName", vehicle == null ? null : vehicle.getOwnerName());
            row.put("vehicleTypeLabel", vehicle == null ? null : vehicle.getVehicleType().toString());
            rows.add(row);
        }
        return rows;
    }

    private Object processWaiting() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        try {
            boolean processed = app.parkingService.processNextWaitingVehicle();
            body.put("processed", processed);
            body.put("message", processed
                    ? "A waiting vehicle was parked."
                    : "No vehicles are waiting.");
        } catch (ParkingFullException e) {
            throw new ApiException(409, e.getMessage());
        }
        return body;
    }

    /** Small adapter so status() reads vehicle details from the database. */
    private static final class VehicleLookup {
        Map<String, Object> find(String number) throws SQLException {
            return new dao.VehicleDAO().findDetails(number);
        }
    }
}
