package server.api;

import java.util.LinkedHashMap;
import java.util.Map;

import dao.AnalyticsDAO;
import server.AppContext;
import server.Request;
import server.Router;

/** Dashboard numbers and the reports page, both straight from MySQL. */
public final class DashboardApi {

    private final AppContext app;
    private final AnalyticsDAO dao = new AnalyticsDAO();

    private DashboardApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final DashboardApi api = new DashboardApi(app);
        router.add("GET", "/api/dashboard", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("stats", api.dao.dashboardStats());
                body.put("slotGroups", api.dao.slotGroups());
                body.put("vehicleCategories", api.dao.vehicleCategories());
                body.put("recentActivity", api.dao.recentActivity(10));
                body.put("waitingCount", api.app.parkingService.getWaitingVehicleCount());
                return body;
            }
        }));
        router.add("GET", "/api/reports", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("summary", api.dao.durationStats());
                body.put("dailyTraffic", api.dao.dailyTraffic(7));
                body.put("entriesByHour", api.dao.entriesByHour());
                body.put("topVehicles", api.dao.topVehicles(10));
                body.put("slotGroups", api.dao.slotGroups());
                body.put("vehicleCategories", api.dao.vehicleCategories());
                return body;
            }
        }));
    }
}
