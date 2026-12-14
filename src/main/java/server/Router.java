package server;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import exception.BusinessRuleException;
import exception.PersistenceException;

/** Maps "METHOD /path/{param}" to handlers, enforces login, and turns exceptions into JSON errors. */
public final class Router {

    /** A request handler; the return value becomes the JSON response body. */
    public interface Handler {
        Object handle(Request request) throws Exception;
    }

    private static final class Route {
        final String method;
        final Pattern pattern;
        final List<String> names;
        final boolean authRequired;
        final Handler handler;

        Route(String method, Pattern pattern, List<String> names, boolean authRequired, Handler handler) {
            this.method = method;
            this.pattern = pattern;
            this.names = names;
            this.authRequired = authRequired;
            this.handler = handler;
        }
    }

    private final List<Route> routes = new ArrayList<>();
    private final Sessions sessions;

    public Router(Sessions sessions) {
        this.sessions = sessions;
    }

    public void add(String method, String path, boolean authRequired, Handler handler) {
        List<String> names = new ArrayList<>();
        Matcher m = Pattern.compile("\\{(\\w+)}").matcher(path);
        StringBuffer regex = new StringBuffer("^");
        int last = 0;
        while (m.find()) {
            regex.append(Pattern.quote(path.substring(last, m.start())));
            regex.append("([^/]+)");
            names.add(m.group(1));
            last = m.end();
        }
        regex.append(Pattern.quote(path.substring(last))).append("$");
        routes.add(new Route(method, Pattern.compile(regex.toString()), names, authRequired, handler));
    }

    public void dispatch(HttpExchange exchange) throws IOException {
        try {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");

            String path = exchange.getRequestURI().getRawPath();
            String method = exchange.getRequestMethod();

            Set<String> allowed = new LinkedHashSet<>();
            Route match = null;
            Map<String, String> params = new LinkedHashMap<>();
            for (Route route : routes) {
                Matcher m = route.pattern.matcher(path);
                if (!m.matches()) {
                    continue;
                }
                allowed.add(route.method);
                if (route.method.equals(method) && match == null) {
                    match = route;
                    for (int i = 0; i < route.names.size(); i++) {
                        params.put(route.names.get(i), Request.decode(m.group(i + 1)));
                    }
                }
            }

            if (match == null) {
                if (allowed.isEmpty()) {
                    throw new ApiException(404, "No such API endpoint.");
                }
                exchange.getResponseHeaders().set("Allow", String.join(", ", allowed));
                throw new ApiException(405, "Method not allowed.");
            }

            Request request = new Request(exchange, params);

            if (!"GET".equals(method)
                    && !"fetch".equals(exchange.getRequestHeaders().getFirst("X-Requested-With"))) {
                throw new ApiException(403, "Missing X-Requested-With header.");
            }
            if (match.authRequired && !sessions.validate(request.cookie(Sessions.COOKIE_NAME))) {
                throw new ApiException(401, "Please log in.");
            }

            Object result = match.handler.handle(request);
            if (result instanceof Response) {
                Response response = (Response) result;
                send(exchange, response.getStatus(), response.getBody());
            } else {
                send(exchange, 200, result);
            }

        } catch (ApiException e) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("error", e.getMessage());
            body.putAll(e.getExtra());
            send(exchange, e.getStatus(), body);
        } catch (BusinessRuleException e) {
            int status = e.getKind() == BusinessRuleException.Kind.NOT_FOUND ? 404
                    : e.getKind() == BusinessRuleException.Kind.CONFLICT ? 409 : 422;
            send(exchange, status, error(e.getMessage()));
        } catch (SQLIntegrityConstraintViolationException e) {
            send(exchange, 409, error("That change conflicts with existing data "
                    + "(duplicate value, or the record is still referenced elsewhere)."));
        } catch (SQLException | PersistenceException e) {
            e.printStackTrace();
            send(exchange, 500, error("A database error occurred. Please try again."));
        } catch (Exception e) {
            e.printStackTrace();
            send(exchange, 500, error("Unexpected server error."));
        } finally {
            exchange.close();
        }
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        return body;
    }

    private static void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = Json.stringify(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
