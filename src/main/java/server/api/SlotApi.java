package server.api;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Map;
import java.util.regex.Pattern;

import dao.ParkingSlotDAO;
import model.VehicleType;
import server.ApiException;
import server.AppContext;
import server.Request;
import server.Response;
import server.Router;

/** Parking slot listing and creation. */
public final class SlotApi {

    private static final Pattern SLOT_CODE = Pattern.compile("^[A-Za-z0-9-]{1,10}$");
    private static final String SLOT_HINT = "Use up to 10 letters, digits or '-'.";

    private enum SlotStatus { AVAILABLE, OCCUPIED }

    private final AppContext app;
    private final ParkingSlotDAO dao = new ParkingSlotDAO();

    private SlotApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final SlotApi api = new SlotApi(app);
        router.add("GET", "/api/slots", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                SlotStatus status = req.enumQuery("status", SlotStatus.class);
                OwnerKind owner = req.enumQuery("ownerType", OwnerKind.class);
                return api.dao.findSlots(status == null ? null : status.name(),
                        owner == null ? null : owner.name(),
                        req.enumQuery("vehicleType", VehicleType.class));
            }
        }));
        router.add("POST", "/api/slots", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.create(req);
            }
        }));
    }

    private Object create(Request req) throws SQLException {
        String slotNumber = req.pattern("slotNumber", SLOT_CODE, SLOT_HINT).toUpperCase();
        String zone = req.pattern("zone", SLOT_CODE, SLOT_HINT).toUpperCase();
        OwnerKind owner = req.enumValue("ownerType", OwnerKind.class);
        VehicleType type = req.enumValue("vehicleType", VehicleType.class);

        try {
            dao.addSlot(slotNumber, zone, owner.name(), type);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new ApiException(409, "Slot " + slotNumber + " already exists.");
        }

        // Keep the in-memory capacity check in line with the database.
        Map<VehicleType, Integer> counts = dao.countByVehicleType();
        Integer total = counts.get(type);
        if (total != null) {
            app.parkingService.ensureCapacity(type, total);
        }
        for (Map<String, Object> slot : dao.findSlots(null, owner.name(), type)) {
            if (slotNumber.equals(slot.get("slotNumber"))) {
                return Response.created(slot);
            }
        }
        throw new ApiException(500, "Slot was created but could not be read back.");
    }
}
