package server.api;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import dao.VehicleDAO;
import model.VehicleType;
import server.ApiException;
import server.AppContext;
import server.Request;
import server.Response;
import server.Router;

/** Vehicle registration and lookup endpoints. */
public final class VehicleApi {

    static final Pattern REGISTRATION = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9 -]{1,18}[A-Za-z0-9]$");
    static final String REGISTRATION_HINT = "Use 3-20 letters, digits, spaces or '-'.";

    private final AppContext app;
    private final VehicleDAO dao = new VehicleDAO();

    private VehicleApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final VehicleApi api = new VehicleApi(app);
        router.add("GET", "/api/vehicles", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.dao.search(req.queryParam("q"),
                        req.enumQuery("vehicleType", VehicleType.class),
                        ownerTypeQuery(req));
            }
        }));
        router.add("GET", "/api/vehicles/{registrationNo}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.get(req.pathParam("registrationNo"));
            }
        }));
        router.add("POST", "/api/vehicles", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.create(req);
            }
        }));
        router.add("PUT", "/api/vehicles/{registrationNo}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.update(req);
            }
        }));
        router.add("DELETE", "/api/vehicles/{registrationNo}", true, app.db(new Router.Handler() {
            public Object handle(Request req) throws Exception {
                return api.delete(req);
            }
        }));
    }

    private static String ownerTypeQuery(Request req) {
        OwnerKind kind = req.enumQuery("ownerType", OwnerKind.class);
        return kind == null ? null : kind.name();
    }

    private Object get(String registrationNo) throws SQLException {
        Map<String, Object> details = dao.findDetails(normalize(registrationNo));
        if (details == null) {
            throw new ApiException(404, "Vehicle " + normalize(registrationNo) + " is not registered.");
        }
        return details;
    }

    private Object create(Request req) throws Exception {
        String number = normalize(req.pattern("registrationNo", REGISTRATION, REGISTRATION_HINT));
        app.vehicles.register(number, req.enumValue("ownerType", OwnerKind.class).name(),
                req.positiveInt("ownerId"), req.enumValue("vehicleType", VehicleType.class),
                req.optionalText("ownerName", 100));
        return Response.created(dao.findDetails(number));
    }

    private Object update(Request req) throws Exception {
        String number = normalize(req.pathParam("registrationNo"));
        app.vehicles.update(number, req.enumValue("ownerType", OwnerKind.class).name(),
                req.positiveInt("ownerId"), req.enumValue("vehicleType", VehicleType.class),
                req.optionalText("ownerName", 100));
        return dao.findDetails(number);
    }

    private Object delete(Request req) throws Exception {
        app.vehicles.delete(normalize(req.pathParam("registrationNo")));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deleted", true);
        return body;
    }

    static String normalize(String registrationNo) {
        return registrationNo.trim().toUpperCase(Locale.ROOT);
    }
}
