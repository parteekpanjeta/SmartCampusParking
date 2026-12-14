package server.api;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import server.ApiException;
import server.AppContext;
import server.Request;
import server.Router;
import server.Sessions;

/** Login, logout and session status. */
public final class AuthApi {

    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_MILLIS = 60_000L;

    private final AppContext app;
    private final Map<String, Deque<Long>> failures = new HashMap<>();

    private AuthApi(AppContext app) {
        this.app = app;
    }

    public static void register(Router router, AppContext app) {
        final AuthApi api = new AuthApi(app);
        router.add("POST", "/api/login", false, new Router.Handler() {
            public Object handle(Request req) {
                return api.login(req);
            }
        });
        router.add("POST", "/api/logout", false, new Router.Handler() {
            public Object handle(Request req) {
                return api.logout(req);
            }
        });
        router.add("GET", "/api/session", false, new Router.Handler() {
            public Object handle(Request req) {
                return api.session(req);
            }
        });
    }

    private Object login(Request req) {
        String ip = req.clientIp();
        checkNotLocked(ip);

        String username = req.text("username", 50);
        Object rawPassword = req.body().get("password");
        String password = rawPassword instanceof String ? (String) rawPassword : "";

        if (password.isEmpty() || !app.admin.login(username, password)) {
            recordFailure(ip);
            throw new ApiException(401, "Invalid username or password.");
        }

        synchronized (failures) {
            failures.remove(ip);
        }
        String token = app.sessions.create();
        req.setHeader("Set-Cookie", Sessions.COOKIE_NAME + "=" + token
                + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + Sessions.MAX_AGE_SECONDS);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", true);
        body.put("username", app.admin.getUsername());
        return body;
    }

    private Object logout(Request req) {
        app.sessions.destroy(req.cookie(Sessions.COOKIE_NAME));
        req.setHeader("Set-Cookie", Sessions.COOKIE_NAME + "=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", false);
        return body;
    }

    private Object session(Request req) {
        boolean ok = app.sessions.validate(req.cookie(Sessions.COOKIE_NAME));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", ok);
        if (ok) {
            body.put("username", app.admin.getUsername());
            body.put("defaultCredentials", app.admin.isUsingDefaultCredentials());
        }
        return body;
    }

    private void checkNotLocked(String ip) {
        synchronized (failures) {
            Deque<Long> times = failures.get(ip);
            if (times == null) {
                return;
            }
            long now = System.currentTimeMillis();
            while (!times.isEmpty() && now - times.peekFirst() > WINDOW_MILLIS) {
                times.pollFirst();
            }
            if (times.size() >= MAX_FAILURES) {
                throw new ApiException(429, "Too many failed login attempts. Wait a minute and try again.");
            }
        }
    }

    private void recordFailure(String ip) {
        synchronized (failures) {
            Deque<Long> times = failures.get(ip);
            if (times == null) {
                times = new ArrayDeque<>();
                failures.put(ip, times);
            }
            times.addLast(System.currentTimeMillis());
        }
    }
}
