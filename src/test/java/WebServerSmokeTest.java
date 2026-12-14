import com.sun.net.httpserver.HttpServer;
import server.ApiException;
import server.AppContext;
import server.Json;
import server.WebServer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Web layer checks that need no database: JSON handling, static files, login and sessions,
 * request validation and the error responses. Run: java -cp target/classes:target/test-classes WebServerSmokeTest
 */
public class WebServerSmokeTest {

    private static String base;
    private static String cookie;

    public static void main(String[] args) throws Exception {
        testJson();

        Path frontend = Paths.get("frontend");
        if (!Files.isDirectory(frontend)) {
            frontend = Paths.get("SmartCampusParking/frontend");
        }
        AppContext app = new AppContext();
        HttpServer server = WebServer.create(app, "127.0.0.1", 0, frontend);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        try {
            testStaticFiles();
            testAuthentication();
            testValidationAndErrors();
            testDatabaseUnavailable();
            testLoginLockout();
        } finally {
            server.stop(0);
        }
        System.out.println("WebServerSmokeTest passed.");
    }

    private static void testJson() {
        Map<String, Object> parsed = Json.parseObject(
                "{\"a\": 1, \"b\": [true, null, 2.5, \"x\\n\\u00e9\"], \"c\": {\"d\": \"q\\\"\"}}");
        check(Long.valueOf(1).equals(parsed.get("a")), "integer parsed as long");
        check(((List<?>) parsed.get("b")).size() == 4, "array parsed");
        check("x\n\u00e9".equals(((List<?>) parsed.get("b")).get(3)), "escapes parsed");
        check("{\"k\":\"a\\\"b\\\\c\\n\",\"n\":[1,null,true]}".equals(
                Json.stringify(new java.util.LinkedHashMap<String, Object>() {{
                    put("k", "a\"b\\c\n");
                    put("n", Arrays.asList(1, null, true));
                }})), "stringify escapes quotes, backslashes and newlines");
        check(Json.stringify("</script>\u2028").contains("\\u2028"), "line separator escaped");
        for (String bad : new String[] {"{", "{\"a\":}", "[1,]", "{\"a\":1} x", "nul", "\"abc", "{'a':1}", "[\"\\q\"]"}) {
            try {
                Json.parse(bad);
                throw new AssertionError("accepted invalid JSON: " + bad);
            } catch (IllegalArgumentException expected) {
                // good
            }
        }
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            deep.append('[');
        }
        try {
            Json.parse(deep.toString());
            throw new AssertionError("accepted absurd nesting");
        } catch (IllegalArgumentException expected) {
            // good
        }
        try {
            Json.parseObject("[1]");
            throw new AssertionError("array accepted as body object");
        } catch (IllegalArgumentException expected) {
            // good
        }
        check(new ApiException(409, "x").with("k", 1).getExtra().containsKey("k"), "ApiException extras");
    }

    private static void testStaticFiles() throws Exception {
        Resp r = get("/login.html", false);
        check(r.status == 200 && r.type.startsWith("text/html"), "login.html served as HTML");
        check(r.body.contains("Welcome back"), "login.html content");
        check(get("/css/style.css", false).type.startsWith("text/css"), "css content type");
        check(get("/js/api.js", false).type.startsWith("text/javascript"), "js content type");
        check(get("/", false).status == 200, "/ serves index.html");
        Resp students = get("/students.html", false);
        check(students.status == 200 && students.body.contains("id=\"vehicle-fields\""),
                "student dialog includes vehicle details");
        check(students.body.contains("Electric Vehicle") && students.body.contains("name=\"registrationNo\""),
                "student dialog offers the requested vehicle fields and types");
        Resp staff = get("/staff.html", false);
        check(staff.status == 200 && staff.body.contains("id=\"vehicle-fields\""),
                "staff dialog includes vehicle details");
        check(staff.body.contains("Staff Details") && staff.body.contains("Electric Vehicle"),
                "staff dialog offers required details and vehicle types");
        check(get("/nothing.html", false).status == 404, "unknown file is 404");
        check(get("/%2e%2e/pom.xml", false).status == 404, "encoded path traversal blocked");
        check(get("/js/..%2f..%2fpom.xml", false).status == 404, "encoded slash traversal blocked");
        check(get("/.git/config", false).status == 404, "dot paths blocked");
        check(get("/js/api.js", false).csp.contains("default-src 'self'"), "CSP header present");
        check(send("POST", "/login.html", null, false, true).status == 405, "static files are read-only");
    }

    private static void testAuthentication() throws Exception {
        check(get("/api/students", false).status == 401, "API requires login");
        check(get("/api/session", false).body.contains("\"authenticated\":false"), "session: anonymous");
        check(send("POST", "/api/login", "{\"username\":\"admin\",\"password\":\"admin123\"}", false, false).status == 403,
                "POST without X-Requested-With is refused");
        check(send("POST", "/api/login", "{\"username\":\"admin\",\"password\":\"nope\"}", false, true).status == 401,
                "wrong password");
        Resp ok = send("POST", "/api/login", "{\"username\":\"admin\",\"password\":\"admin123\"}", false, true);
        check(ok.status == 200 && ok.setCookie != null, "login succeeds and sets a cookie");
        check(ok.setCookie.contains("HttpOnly") && ok.setCookie.contains("SameSite=Strict"), "cookie flags");
        cookie = ok.setCookie.split(";")[0];
        check(get("/api/session", true).body.contains("\"authenticated\":true"), "session: logged in");
        Resp out = send("POST", "/api/logout", "{}", true, true);
        check(out.status == 200, "logout");
        check(get("/api/session", true).body.contains("\"authenticated\":false"), "old cookie is dead after logout");
        ok = send("POST", "/api/login", "{\"username\":\"admin\",\"password\":\"admin123\"}", false, true);
        cookie = ok.setCookie.split(";")[0];
    }

    private static void testValidationAndErrors() throws Exception {
        check(send("POST", "/api/login", "{bad", false, true).status == 400, "malformed JSON is 400");
        check(send("POST", "/api/login", "[]", false, true).status == 400, "non-object body is 400");
        check(sendRaw("POST", "/api/login", "x=1", "text/plain", false).status == 415, "wrong content type is 415");
        check(send("POST", "/api/login", "{\"username\":\"\",\"password\":\"x\"}", false, true).status == 422, "blank username is 422");
        check(send("DELETE", "/api/login", null, false, true).status == 405, "wrong method is 405");
        check(get("/api/nope", true).status == 404, "unknown endpoint is 404");
        StringBuilder big = new StringBuilder("{\"username\":\"");
        for (int i = 0; i < 70000; i++) {
            big.append('a');
        }
        big.append("\"}");
        check(send("POST", "/api/login", big.toString(), false, true).status == 413, "oversized body is 413");
    }

    private static void testDatabaseUnavailable() throws Exception {
        if (System.getenv("DB_PASSWORD") != null) {
            return;   // a real database is configured; this check only applies without one
        }
        Resp r = get("/api/students", true);
        check(r.status == 503 && r.body.contains("database is not available"), "no database -> clear 503: " + r.body);
        check(get("/api/dashboard", true).status == 503, "dashboard also 503 without a database");
        check(get("/api/session", true).status == 200, "login and session still work without a database");
    }

    private static void testLoginLockout() throws Exception {
        int last = 0;
        for (int i = 0; i < 7; i++) {
            last = send("POST", "/api/login", "{\"username\":\"admin\",\"password\":\"wrong" + i + "\"}", false, true).status;
        }
        check(last == 429, "repeated failures are rate limited");
    }

    // ------------------------------------------------------------------ HTTP helpers

    private static final class Resp {
        int status;
        String body;
        String type = "";
        String csp = "";
        String setCookie;
    }

    private static Resp get(String path, boolean withCookie) throws Exception {
        return sendRaw("GET", path, null, null, withCookie);
    }

    private static Resp send(String method, String path, String body, boolean withCookie, boolean ajax) throws Exception {
        return doSend(method, path, body, body == null ? null : "application/json", withCookie, ajax);
    }

    private static Resp sendRaw(String method, String path, String body, String type, boolean withCookie) throws Exception {
        return doSend(method, path, body, type, withCookie, true);
    }

    private static Resp doSend(String method, String path, String body, String type, boolean withCookie, boolean ajax)
            throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setRequestMethod(method);
        c.setInstanceFollowRedirects(false);
        if (ajax) {
            c.setRequestProperty("X-Requested-With", "fetch");
        }
        if (withCookie && cookie != null) {
            c.setRequestProperty("Cookie", cookie);
        }
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", type);
            c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        }
        Resp r = new Resp();
        r.status = c.getResponseCode();
        r.type = c.getContentType() == null ? "" : c.getContentType();
        r.csp = c.getHeaderField("Content-Security-Policy") == null ? "" : c.getHeaderField("Content-Security-Policy");
        r.setCookie = c.getHeaderField("Set-Cookie");
        InputStream in = r.status >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
        }
        r.body = new String(out.toByteArray(), StandardCharsets.UTF_8);
        return r;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
