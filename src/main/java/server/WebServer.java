package server;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

import server.api.AuthApi;
import server.api.DashboardApi;
import server.api.HistoryApi;
import server.api.ParkingApi;
import server.api.SlotApi;
import server.api.StaffApi;
import server.api.StudentApi;
import server.api.VehicleApi;

/**
 * Web entry point: serves the frontend and the JSON API from one origin (no CORS needed).
 *
 * Environment: PORT (8080), BIND_ADDRESS (127.0.0.1), FRONTEND_DIR (./frontend),
 * plus DB_PASSWORD / DB_USER / DB_URL and ADMIN_USERNAME / ADMIN_PASSWORD.
 */
public final class WebServer {

    private WebServer() {
    }

    /** Builds (but does not start) the server. Use port 0 for any free port. */
    public static HttpServer create(AppContext app, String bindAddress, int port, Path frontendDir)
            throws IOException {

        Router router = new Router(app.sessions);
        AuthApi.register(router, app);
        StudentApi.register(router, app);
        StaffApi.register(router, app);
        VehicleApi.register(router, app);
        SlotApi.register(router, app);
        ParkingApi.register(router, app);
        HistoryApi.register(router, app);
        DashboardApi.register(router, app);

        HttpServer server = HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
        server.createContext("/api/", router::dispatch);
        server.createContext("/", new StaticFileHandler(frontendDir));
        // Daemon workers: they never keep the JVM alive once the server has been stopped.
        ExecutorService executor = Executors.newFixedThreadPool(8, new ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger();

            @Override
            public Thread newThread(Runnable task) {
                Thread thread = new Thread(task, "web-worker-" + counter.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
        });
        server.setExecutor(executor);
        return server;
    }

    public static void main(String[] args) throws IOException {
        String bind = env("BIND_ADDRESS", "127.0.0.1");
        int port = Integer.parseInt(env("PORT", "8080"));
        Path frontend = Paths.get(env("FRONTEND_DIR", "frontend"));

        AppContext app = new AppContext();
        HttpServer server;
        try {
            server = create(app, bind, port, frontend);
        } catch (BindException e) {
            System.err.println("ERROR: Address already in use (" + bind + ":" + port + ").");
            System.err.println("Another Smart Campus Parking server or process is already listening on port " + port + ".");
            System.err.println("Stop that process or set a different PORT (e.g. $env:PORT=8081 in PowerShell) and try again.");
            System.exit(1);
            return;
        }
        server.start();

        System.out.println("======================================");
        System.out.println("  Smart Campus Parking - web server");
        System.out.println("======================================");
        System.out.println("Open http://" + ("0.0.0.0".equals(bind) ? "localhost" : bind) + ":" + port + "/");
        System.out.println("Frontend: " + (new StaticFileHandler(frontend).usesFolder()
                ? frontend.toAbsolutePath() : "bundled in the jar"));
        if (app.admin.isUsingDefaultCredentials()) {
            System.out.println("NOTE: using the default admin login. Set ADMIN_USERNAME and ADMIN_PASSWORD for real use.");
        }
        try {
            app.requireDatabase();
        } catch (ApiException e) {
            System.out.println("WARNING: " + e.getMessage());
            System.out.println("The server keeps running and will retry the database on each request.");
        }

        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() {
                server.stop(1);
            }
        }));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
