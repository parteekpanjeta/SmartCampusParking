package server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Serves the frontend (HTML, CSS, JS) from a folder, or from the jar if the folder is missing. */
public final class StaticFileHandler implements HttpHandler {

    private static final Map<String, String> TYPES = new HashMap<>();

    static {
        TYPES.put("html", "text/html; charset=utf-8");
        TYPES.put("css", "text/css; charset=utf-8");
        TYPES.put("js", "text/javascript; charset=utf-8");
        TYPES.put("json", "application/json; charset=utf-8");
        TYPES.put("svg", "image/svg+xml");
        TYPES.put("png", "image/png");
        TYPES.put("ico", "image/x-icon");
        TYPES.put("txt", "text/plain; charset=utf-8");
    }

    private final Path root;   // null => read from the classpath

    public StaticFileHandler(Path frontendDir) {
        this.root = frontendDir != null && Files.isDirectory(frontendDir)
                ? frontendDir.toAbsolutePath().normalize() : null;
    }

    public boolean usesFolder() {
        return root != null;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            if (!"GET".equals(method) && !"HEAD".equals(method)) {
                exchange.getResponseHeaders().set("Allow", "GET, HEAD");
                respond(exchange, 405, "text/plain; charset=utf-8", "Method not allowed".getBytes("UTF-8"));
                return;
            }

            String rel = URLDecoder.decode(exchange.getRequestURI().getRawPath().replace("+", "%2B"), "UTF-8");
            if (rel.endsWith("/")) {
                rel += "index.html";
            }
            while (rel.startsWith("/")) {
                rel = rel.substring(1);
            }
            if (rel.isEmpty()) {
                rel = "index.html";
            }
            if (rel.indexOf('\0') >= 0 || rel.contains("..") || rel.startsWith(".")) {
                respond(exchange, 404, "text/plain; charset=utf-8", "Not found".getBytes("UTF-8"));
                return;
            }

            byte[] data = read(rel);
            if (data == null) {
                respond(exchange, 404, "text/plain; charset=utf-8", "Not found".getBytes("UTF-8"));
                return;
            }

            String ext = rel.contains(".") ? rel.substring(rel.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
            String type = TYPES.get(ext);
            if (type == null) {
                respond(exchange, 404, "text/plain; charset=utf-8", "Not found".getBytes("UTF-8"));
                return;
            }
            respond(exchange, 200, type, "HEAD".equals(method) ? null : data, data.length);

        } catch (IllegalArgumentException e) {
            respond(exchange, 400, "text/plain; charset=utf-8", "Bad request".getBytes("UTF-8"));
        } finally {
            exchange.close();
        }
    }

    private byte[] read(String rel) throws IOException {
        if (root != null) {
            Path file = root.resolve(rel).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                return null;
            }
            return Files.readAllBytes(file);
        }
        try (InputStream in = StaticFileHandler.class.getResourceAsStream("/frontend/" + rel)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static void respond(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        respond(exchange, status, type, body, body.length);
    }

    private static void respond(HttpExchange exchange, int status, String type, byte[] body, int length)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("X-Frame-Options", "DENY");
        exchange.getResponseHeaders().set("Referrer-Policy", "same-origin");
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
                        + "frame-ancestors 'none'; form-action 'self'");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        if (body == null) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        exchange.sendResponseHeaders(status, length == 0 ? -1 : length);
        if (length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }
}
