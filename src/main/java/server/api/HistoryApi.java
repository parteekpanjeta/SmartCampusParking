package server.api;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import dao.ParkingQueryDAO;
import model.VehicleType;
import server.ApiException;
import server.AppContext;
import server.Request;
import server.Router;

/** Parking history with search and filters. */
public final class HistoryApi {

    private enum RecordStatus { ACTIVE, COMPLETED }

    private static final int DEFAULT_LIMIT = 500;
    private static final int MAX_LIMIT = 2000;

    private final ParkingQueryDAO dao = new ParkingQueryDAO();

    private HistoryApi() {
    }

    public static void register(Router router, AppContext app) {
        final HistoryApi api = new HistoryApi();
        router.add("GET", "/api/history", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                RecordStatus status = req.enumQuery("status", RecordStatus.class);
                return api.dao.searchHistory(req.queryParam("q"),
                        status == null ? null : status.name(),
                        req.enumQuery("vehicleType", VehicleType.class),
                        date(req.queryParam("from"), "from"),
                        date(req.queryParam("to"), "to"),
                        limit(req.queryParam("limit")));
            }
        }));
    }

    private static LocalDate date(String value, String name) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "'" + name + "' must be a date like 2026-12-31.");
        }
    }

    private static int limit(String value) {
        if (value == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int n = Integer.parseInt(value);
            if (n < 1) {
                throw new NumberFormatException();
            }
            return Math.min(n, MAX_LIMIT);
        } catch (NumberFormatException e) {
            throw new ApiException(400, "'limit' must be a positive number.");
        }
    }
}
