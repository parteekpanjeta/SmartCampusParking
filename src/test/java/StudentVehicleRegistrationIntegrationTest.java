import com.sun.net.httpserver.HttpServer;
import database.DatabaseConnection;
import server.AppContext;
import server.Json;
import server.WebServer;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

/** Database-backed end-to-end checks for combined student/staff and vehicle registration. */
public class StudentVehicleRegistrationIntegrationTest {

    private final HttpClient client = HttpClient.newHttpClient();
    private String base;
    private String cookie;

    public static void main(String[] args) throws Exception {
        new StudentVehicleRegistrationIntegrationTest().run();
    }

    private void run() throws Exception {
        String suffix = Long.toUnsignedString(System.currentTimeMillis(), 36).toUpperCase();
        String carReg = "T" + suffix + "C";
        String bikeReg = "T" + suffix + "B";
        String electricReg = "T" + suffix + "E";
        String duplicateEnrollmentReg = "T" + suffix + "D";
        String databaseCollisionReg = "T" + suffix + "R";
        String staffCarReg = "T" + suffix + "S";
        String staffBikeReg = "T" + suffix + "K";
        String staffElectricReg = "T" + suffix + "V";
        String duplicateStaffReg = "T" + suffix + "X";
        String staffDatabaseCollisionReg = "T" + suffix + "Y";
        String carEnrollment = "CAR" + suffix;
        String bikeEnrollment = "BIKE" + suffix;
        String electricEnrollment = "EV" + suffix;
        String duplicatePlateEnrollment = "PLATE" + suffix;
        String databaseCollisionEnrollment = "RACE" + suffix;
        String staffCarCode = "STCAR" + suffix;
        String staffBikeCode = "STBIKE" + suffix;
        String staffElectricCode = "STEV" + suffix;
        String staffPlateCode = "STPLATE" + suffix;
        String staffCollisionCode = "STRACE" + suffix;
        HttpServer server = WebServer.create(new AppContext(), "127.0.0.1", 0, Paths.get("frontend"));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        try {
            login();
            assertStatus("vehicle fields are required", 422, post("/api/students", studentBody(
                    "Missing Vehicle", "MISS" + suffix, "QA", null, null)));
            assertStatus("invalid registration number is rejected", 422, post("/api/students", studentBody(
                    "Invalid Plate", "BAD" + suffix, "QA", "A1", "CAR")));
            assertStatus("staff vehicle fields are required", 422, post("/api/staff", staffBody(
                    "Missing Staff Vehicle", "MISSST" + suffix, "QA", null, null)));

            Map<String, Object> car = assertStatus("student and car register together", 201,
                    post("/api/students", studentBody("Smoke Student", carEnrollment, "QA", carReg, "CAR")));
            int carId = number(car.get("id"));
            check(number(car.get("vehicleCount")) == 1, "new student response has vehicleCount 1");
            verifyVehicle(carReg, carId, "Smoke Student", "CAR");

            Map<String, Object> bike = assertStatus("student and bike register together", 201,
                    post("/api/students", studentBody("Bike Student", bikeEnrollment, "QA", bikeReg, "BIKE")));
            int bikeId = number(bike.get("id"));
            verifyVehicle(bikeReg, bikeId, "Bike Student", "BIKE");

            Map<String, Object> electric = assertStatus("student and electric vehicle register together", 201,
                    post("/api/students", studentBody("EV Student", electricEnrollment, "QA", electricReg, "ELECTRIC_CAR")));
            int electricId = number(electric.get("id"));
            verifyVehicle(electricReg, electricId, "EV Student", "ELECTRIC");

            List<?> carSearch = list(get("/api/vehicles?q=" + carReg));
            check(carSearch.size() == 1, "vehicle appears in Vehicle Management");
            Map<?, ?> carView = (Map<?, ?>) carSearch.get(0);
            check(carEnrollment.equals(studentCode(carId)), "vehicle is linked to the generated student id");
            check("Smoke Student".equals(carView.get("ownerName")), "vehicle owner name is the student name");
            check("STUDENT".equals(carView.get("ownerType")), "vehicle owner type is STUDENT");
            check(number(carView.get("ownerId")) == carId, "vehicle list exposes the correct student id");
            check(number(firstStudent(carEnrollment).get("vehicleCount")) == 1, "student vehicle count is updated");

            assertStatus("duplicate vehicle number is rejected", 409, post("/api/students", studentBody(
                    "Duplicate Plate", duplicatePlateEnrollment, "QA", carReg.toLowerCase(), "BIKE")));
            check(list(get("/api/students?q=" + duplicatePlateEnrollment)).isEmpty(),
                    "duplicate vehicle failure rolls back student insert");

            assertStatus("duplicate enrollment number is rejected", 409, post("/api/students", studentBody(
                    "Duplicate Enrollment", carEnrollment, "QA", duplicateEnrollmentReg, "CAR")));
            check(list(get("/api/vehicles?q=" + duplicateEnrollmentReg)).isEmpty(),
                    "duplicate enrollment failure inserts no vehicle");

            insertVehicleOutsideApplication(databaseCollisionReg, carId, "Smoke Student");
            try {
                assertStatus("database duplicate during vehicle insert is rejected", 409,
                        post("/api/students", studentBody("Rolled Back Student", databaseCollisionEnrollment,
                                "QA", databaseCollisionReg, "BIKE")));
                check(list(get("/api/students?q=" + databaseCollisionEnrollment)).isEmpty(),
                        "vehicle insert failure rolls back the student row");
            } finally {
                assertStatus("database duplicate fixture cleanup", 200, delete("/api/vehicles/" + databaseCollisionReg));
            }

            Map<String, Object> edited = assertStatus("student editing still works", 200,
                    put("/api/students/" + carId, studentBody("Edited Student", carEnrollment, "QA", null, null)));
            check(number(edited.get("vehicleCount")) == 1, "editing student keeps existing vehicle association");
            check("Edited Student".equals(((Map<?, ?>) list(get("/api/vehicles?q=" + carReg)).get(0)).get("ownerName")),
                    "vehicle owner name follows the edited student name");

            Map<String, Object> staffCar = assertStatus("staff and car register together", 201,
                    post("/api/staff", staffBody("Smoke Staff", staffCarCode, "QA", staffCarReg, "CAR")));
            int staffCarId = number(staffCar.get("id"));
            check(number(staffCar.get("vehicleCount")) == 1, "new staff response has vehicleCount 1");
            verifyStaffVehicle(staffCarReg, staffCarId, "Smoke Staff", "CAR");

            Map<String, Object> staffBike = assertStatus("staff and bike register together", 201,
                    post("/api/staff", staffBody("Bike Staff", staffBikeCode, "QA", staffBikeReg, "BIKE")));
            int staffBikeId = number(staffBike.get("id"));
            verifyStaffVehicle(staffBikeReg, staffBikeId, "Bike Staff", "BIKE");

            Map<String, Object> staffElectric = assertStatus("staff and electric vehicle register together", 201,
                    post("/api/staff", staffBody("EV Staff", staffElectricCode, "QA", staffElectricReg, "ELECTRIC_CAR")));
            int staffElectricId = number(staffElectric.get("id"));
            verifyStaffVehicle(staffElectricReg, staffElectricId, "EV Staff", "ELECTRIC");

            List<?> staffVehicleRows = list(get("/api/vehicles?q=" + staffCarReg));
            check(staffVehicleRows.size() == 1, "staff vehicle appears in Vehicle Management");
            Map<?, ?> staffVehicleView = (Map<?, ?>) staffVehicleRows.get(0);
            check("STAFF".equals(staffVehicleView.get("ownerType")), "vehicle list marks staff owner type");
            check(number(staffVehicleView.get("ownerId")) == staffCarId, "vehicle list uses generated staff id");
            check(number(firstStaff(staffCarCode).get("vehicleCount")) == 1, "staff vehicle count is updated");

            assertStatus("duplicate staff vehicle number is rejected", 409, post("/api/staff", staffBody(
                    "Duplicate Staff Plate", staffPlateCode, "QA", staffCarReg.toLowerCase(), "BIKE")));
            check(list(get("/api/staff?q=" + encode(staffPlateCode))).isEmpty(),
                    "duplicate vehicle failure creates no staff record");

            assertStatus("duplicate employee ID is rejected", 409, post("/api/staff", staffBody(
                    "Duplicate Employee", staffCarCode, "QA", duplicateStaffReg, "CAR")));
            check(list(get("/api/vehicles?q=" + duplicateStaffReg)).isEmpty(),
                    "duplicate employee failure inserts no vehicle");

            insertStaffVehicleOutsideApplication(staffDatabaseCollisionReg, staffCarId, "Smoke Staff");
            try {
                assertStatus("database duplicate during staff vehicle insert is rejected", 409,
                        post("/api/staff", staffBody("Rolled Back Staff", staffCollisionCode, "QA",
                                staffDatabaseCollisionReg, "BIKE")));
                check(list(get("/api/staff?q=" + encode(staffCollisionCode))).isEmpty(),
                        "staff vehicle insert failure rolls back staff row");
            } finally {
                assertStatus("staff database duplicate fixture cleanup", 200,
                        delete("/api/vehicles/" + staffDatabaseCollisionReg));
            }

            assertStatus("newly registered staff vehicle parks", 200,
                    post("/api/parking/allocate", Map.of("registrationNo", staffCarReg)));
            assertStatus("newly registered staff vehicle exits", 200,
                    post("/api/parking/release", Map.of("registrationNo", staffCarReg)));
            assertStatus("newly registered student vehicle still parks", 200,
                    post("/api/parking/allocate", Map.of("registrationNo", carReg)));
            assertStatus("newly registered student vehicle still exits", 200,
                    post("/api/parking/release", Map.of("registrationNo", carReg)));
            List<?> history = list(get("/api/history?q=" + carReg));
            check(!history.isEmpty() && "COMPLETED".equals(((Map<?, ?>) history.get(0)).get("status")),
                    "student vehicle parking history remains available");
            List<?> staffHistory = list(get("/api/history?q=" + staffCarReg));
            check(!staffHistory.isEmpty() && "COMPLETED".equals(((Map<?, ?>) staffHistory.get(0)).get("status")),
                    "staff vehicle parking history contains the completed visit");

            cleanupUnparkedVehicle(bikeReg, bikeId);
            cleanupUnparkedVehicle(electricReg, electricId);
            cleanupUnparkedStaffVehicle(staffBikeReg, staffBikeId);
            cleanupUnparkedStaffVehicle(staffElectricReg, staffElectricId);
        } finally {
            server.stop(0);
        }
        System.out.println("StudentVehicleRegistrationIntegrationTest passed. "
                + "The student and staff car test records remain because parking history is retained.");
    }

    private void login() throws Exception {
        String username = System.getenv("ADMIN_USERNAME");
        String password = System.getenv("ADMIN_PASSWORD");
        if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
            username = "admin";
            password = "admin123";
        }
        HttpResponse<String> response = send("POST", "/api/login",
                Map.of("username", username, "password", password), null);
        assertStatus("admin login", 200, response);
        cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
    }

    private void verifyVehicle(String registrationNo, int studentId, String ownerName, String dbType) throws Exception {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT owner_name, owner_type, student_id, vehicle_type FROM vehicles WHERE registration_no = ?")) {
            ps.setString(1, registrationNo);
            try (ResultSet rs = ps.executeQuery()) {
                check(rs.next(), registrationNo + " exists in vehicles");
                check(ownerName.equals(rs.getString("owner_name")), registrationNo + " stores the student name");
                check("STUDENT".equals(rs.getString("owner_type")), registrationNo + " stores owner_type STUDENT");
                check(rs.getInt("student_id") == studentId, registrationNo + " stores the generated student_id");
                check(dbType.equals(rs.getString("vehicle_type")), registrationNo + " stores vehicle type code " + dbType);
            }
        }
    }

    private void verifyStaffVehicle(String registrationNo, int staffId, String ownerName, String dbType)
            throws Exception {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT owner_name, owner_type, staff_id, vehicle_type FROM vehicles WHERE registration_no = ?")) {
            ps.setString(1, registrationNo);
            try (ResultSet rs = ps.executeQuery()) {
                check(rs.next(), registrationNo + " exists in vehicles");
                check(ownerName.equals(rs.getString("owner_name")), registrationNo + " stores the staff name");
                check("STAFF".equals(rs.getString("owner_type")), registrationNo + " stores owner_type STAFF");
                check(rs.getInt("staff_id") == staffId, registrationNo + " stores the generated staff_id");
                check(dbType.equals(rs.getString("vehicle_type")), registrationNo + " stores vehicle type code " + dbType);
            }
        }
    }

    private String studentCode(int studentId) throws Exception {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT enrollment_no FROM students WHERE student_id = ?")) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                check(rs.next(), "student exists in students");
                return rs.getString(1);
            }
        }
    }

    private void insertVehicleOutsideApplication(String registrationNo, int studentId, String ownerName)
            throws Exception {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "INSERT INTO vehicles (registration_no, owner_name, owner_type, student_id, staff_id, vehicle_type) "
                             + "VALUES (?, ?, 'STUDENT', ?, NULL, 'CAR')")) {
            ps.setString(1, registrationNo);
            ps.setString(2, ownerName);
            ps.setInt(3, studentId);
            ps.executeUpdate();
        }
    }

    private void insertStaffVehicleOutsideApplication(String registrationNo, int staffId, String ownerName)
            throws Exception {
        try (Connection con = DatabaseConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "INSERT INTO vehicles (registration_no, owner_name, owner_type, student_id, staff_id, vehicle_type) "
                             + "VALUES (?, ?, 'STAFF', NULL, ?, 'CAR')")) {
            ps.setString(1, registrationNo);
            ps.setString(2, ownerName);
            ps.setInt(3, staffId);
            ps.executeUpdate();
        }
    }

    private Map<String, Object> firstStudent(String enrollmentNo) throws Exception {
        List<?> rows = list(get("/api/students?q=" + encode(enrollmentNo)));
        check(rows.size() == 1, "student is listed after registration");
        @SuppressWarnings("unchecked")
        Map<String, Object> row = (Map<String, Object>) rows.get(0);
        return row;
    }

    private Map<String, Object> firstStaff(String employeeId) throws Exception {
        List<?> rows = list(get("/api/staff?q=" + encode(employeeId)));
        check(rows.size() == 1, "staff member is listed after registration");
        @SuppressWarnings("unchecked")
        Map<String, Object> row = (Map<String, Object>) rows.get(0);
        return row;
    }

    private void cleanupUnparkedVehicle(String registrationNo, int studentId) throws Exception {
        assertStatus("test vehicle cleanup " + registrationNo, 200,
                delete("/api/vehicles/" + encode(registrationNo)));
        assertStatus("test student cleanup " + studentId, 200, delete("/api/students/" + studentId));
    }

    private void cleanupUnparkedStaffVehicle(String registrationNo, int staffId) throws Exception {
        assertStatus("test staff vehicle cleanup " + registrationNo, 200,
                delete("/api/vehicles/" + encode(registrationNo)));
        assertStatus("test staff cleanup " + staffId, 200, delete("/api/staff/" + staffId));
    }

    private static Map<String, Object> studentBody(String name, String enrollmentNo, String department,
                                                   String registrationNo, String vehicleType) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", name);
        body.put("enrollmentNo", enrollmentNo);
        body.put("department", department);
        if (registrationNo != null) {
            body.put("registrationNo", registrationNo);
        }
        if (vehicleType != null) {
            body.put("vehicleType", vehicleType);
        }
        return body;
    }

    private static Map<String, Object> staffBody(String name, String employeeId, String department,
                                                  String registrationNo, String vehicleType) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", name);
        body.put("employeeId", employeeId);
        body.put("department", department);
        if (registrationNo != null) {
            body.put("registrationNo", registrationNo);
        }
        if (vehicleType != null) {
            body.put("vehicleType", vehicleType);
        }
        return body;
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send("GET", path, null, cookie);
    }

    private HttpResponse<String> post(String path, Map<String, Object> body) throws Exception {
        return send("POST", path, body, cookie);
    }

    private HttpResponse<String> put(String path, Map<String, Object> body) throws Exception {
        return send("PUT", path, body, cookie);
    }

    private HttpResponse<String> delete(String path) throws Exception {
        return send("DELETE", path, null, cookie);
    }

    private HttpResponse<String> send(String method, String path, Map<String, Object> body, String sessionCookie)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Accept", "application/json")
                .header("X-Requested-With", "fetch");
        if (sessionCookie != null) {
            request.header("Cookie", sessionCookie);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(Json.stringify(body)));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Map<String, Object> assertStatus(String label, int status, HttpResponse<String> response) {
        check(response.statusCode() == status,
                label + " expected " + status + " but got " + response.statusCode() + ": " + response.body());
        if (response.body().isEmpty()) {
            return Map.of();
        }
        if (response.body().startsWith("{")) {
            return Json.parseObject(response.body());
        }
        return Map.of();
    }

    private static List<?> list(HttpResponse<String> response) {
        check(response.statusCode() == 200,
                "list request expected 200 but got " + response.statusCode() + ": " + response.body());
        Object parsed = Json.parse(response.body());
        check(parsed instanceof List<?>, "list response is a JSON array");
        return (List<?>) parsed;
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
