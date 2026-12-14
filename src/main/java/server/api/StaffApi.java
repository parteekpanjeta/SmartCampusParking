package server.api;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import dao.StaffDAO;
import model.Staff;
import model.VehicleType;
import server.ApiException;
import server.AppContext;
import server.Request;
import server.Response;
import server.Router;

/** Staff member management endpoints. */
public final class StaffApi {

    private static final Pattern CODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9/_-]{1,29}$");
    private static final String CODE_HINT = "Use 2-30 letters, digits, '-', '_' or '/'.";

    private final AppContext app;
    private final StaffDAO dao = new StaffDAO();

    private StaffApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final StaffApi api = new StaffApi(app);
        router.add("GET", "/api/staff", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.list(req);
            }
        }));
        router.add("POST", "/api/staff", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.create(req);
            }
        }));
        router.add("PUT", "/api/staff/{id}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.update(req);
            }
        }));
        router.add("DELETE", "/api/staff/{id}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.delete(req);
            }
        }));
    }

    private Object list(Request req) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Staff item : dao.findAll(req.queryParam("q"))) {
            rows.add(toMap(item));
        }
        return rows;
    }

    private Object create(Request req) throws Exception {
        String name = req.text("name", 100);
        String code = req.pattern("employeeId", CODE, CODE_HINT);
        String department = req.text("department", 100);
        String number = VehicleApi.normalize(req.pattern("registrationNo",
                VehicleApi.REGISTRATION, VehicleApi.REGISTRATION_HINT));
        VehicleType type = req.enumValue("vehicleType", VehicleType.class);
        int id = app.vehicles.registerStaffWithVehicle(name, code, department, number, type);
        return Response.created(toMap(dao.findById(id)));
    }

    private Object update(Request req) throws SQLException {
        int id = req.pathInt("id");
        String name = req.text("name", 100);
        String code = req.pattern("employeeId", CODE, CODE_HINT);
        String department = req.text("department", 100);
        boolean found;
        try {
            found = dao.update(id, name, code, department);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new ApiException(409, "Another staff member already uses employee ID " + code + ".");
        }
        if (!found) {
            throw new ApiException(404, "Staff member not found.");
        }
        return toMap(dao.findById(id));
    }

    private Object delete(Request req) throws SQLException {
        int id = req.pathInt("id");
        try {
            if (!dao.delete(id)) {
                throw new ApiException(404, "Staff member not found.");
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new ApiException(409, "This staff member still has registered vehicles. "
                    + "Delete those vehicles first.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deleted", true);
        return body;
    }

    private static Map<String, Object> toMap(Staff item) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", item.getId());
        map.put("name", item.getName());
        map.put("employeeId", item.getEmployeeId());
        map.put("department", item.getDepartment());
        map.put("vehicleCount", item.getVehicleCount());
        return map;
    }
}
