package server;

import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** One HTTP request, with validated accessors for path parameters, query string and JSON body. */
public final class Request {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final HttpExchange exchange;
    private final Map<String, String> pathParams;
    private final Map<String, String> query;
    private Map<String, Object> body;

    Request(HttpExchange exchange, Map<String, String> pathParams) {
        this.exchange = exchange;
        this.pathParams = pathParams;
        this.query = parseQuery(exchange.getRequestURI().getRawQuery());
    }

    public String method() {
        return exchange.getRequestMethod();
    }

    public String clientIp() {
        return exchange.getRemoteAddress().getAddress().getHostAddress();
    }

    public String cookie(String name) {
        String header = exchange.getRequestHeaders().getFirst("Cookie");
        if (header == null) {
            return null;
        }
        for (String part : header.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals(name)) {
                return kv[1];
            }
        }
        return null;
    }

    public void setHeader(String name, String value) {
        exchange.getResponseHeaders().add(name, value);
    }

    // ------------------------------------------------------------ path & query

    public String pathParam(String name) {
        return pathParams.get(name);
    }

    public int pathInt(String name) {
        try {
            return Integer.parseInt(pathParams.get(name));
        } catch (NumberFormatException e) {
            throw new ApiException(400, "'" + name + "' must be a number.");
        }
    }

    /** Optional query parameter; blank means absent. */
    public String queryParam(String name) {
        String value = query.get(name);
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    // -------------------------------------------------------------- JSON body

    public Map<String, Object> body() {
        if (body != null) {
            return body;
        }
        String type = exchange.getRequestHeaders().getFirst("Content-Type");
        if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            throw new ApiException(415, "Content-Type must be application/json.");
        }
        try {
            body = Json.parseObject(readBody());
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, e.getMessage());
        }
        return body;
    }

    private String readBody() {
        try (InputStream in = exchange.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > MAX_BODY_BYTES) {
                    throw new ApiException(413, "Request body is too large.");
                }
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ApiException(400, "Could not read the request body.");
        }
    }

    /** Required text field: trimmed, non-empty, at most {@code maxLength} characters, no control characters. */
    public String text(String field, int maxLength) {
        String value = optionalText(field, maxLength);
        if (value == null) {
            throw new ApiException(422, label(field) + " is required.");
        }
        return value;
    }

    /** Optional text field; returns null if missing or blank. */
    public String optionalText(String field, int maxLength) {
        Object raw = body().get(field);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof String)) {
            throw new ApiException(422, label(field) + " must be text.");
        }
        String value = ((String) raw).trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new ApiException(422, label(field) + " must be at most " + maxLength + " characters.");
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new ApiException(422, label(field) + " contains invalid characters.");
            }
        }
        return value;
    }

    /** Text field that must match {@code pattern}. */
    public String pattern(String field, Pattern pattern, String hint) {
        String value = text(field, 40);
        if (!pattern.matcher(value).matches()) {
            throw new ApiException(422, label(field) + " is invalid. " + hint);
        }
        return value;
    }

    /** Required positive whole number. */
    public int positiveInt(String field) {
        Object raw = body().get(field);
        if (raw instanceof Number && ((Number) raw).doubleValue() == Math.rint(((Number) raw).doubleValue())) {
            long value = ((Number) raw).longValue();
            if (value > 0 && value <= Integer.MAX_VALUE) {
                return (int) value;
            }
        } else if (raw instanceof String) {
            try {
                int value = Integer.parseInt(((String) raw).trim());
                if (value > 0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // fall through to the error below
            }
        }
        throw new ApiException(422, label(field) + " must be a positive whole number.");
    }

    /** Required value of an enum (matched case-insensitively against the constant names). */
    public <E extends Enum<E>> E enumValue(String field, Class<E> type) {
        String value = text(field, 40).toUpperCase(Locale.ROOT);
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(value)) {
                return constant;
            }
        }
        throw new ApiException(422, label(field) + " is not a valid value.");
    }

    /** Optional enum query parameter (null if absent, 400 if present but unknown). */
    public <E extends Enum<E>> E enumQuery(String name, Class<E> type) {
        String value = queryParam(name);
        if (value == null) {
            return null;
        }
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(value)) {
                return constant;
            }
        }
        throw new ApiException(400, "Unknown value for '" + name + "'.");
    }

    private static String label(String field) {
        StringBuilder sb = new StringBuilder();
        for (char c : field.toCharArray()) {
            if (Character.isUpperCase(c)) {
                sb.append(' ').append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        String text = sb.toString().replaceAll(" no$", " number");
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    // ----------------------------------------------------------------- helpers

    static String decode(String raw) {
        try {
            return URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            throw new ApiException(400, "Malformed URL.");
        }
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            try {
                String key = URLDecoder.decode(kv[0], "UTF-8");
                String value = kv.length > 1 ? URLDecoder.decode(kv[1], "UTF-8") : "";
                map.put(key, value);
            } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                throw new ApiException(400, "Malformed query string.");
            }
        }
        return map;
    }
}
