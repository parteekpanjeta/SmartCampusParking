package server;

import java.util.LinkedHashMap;
import java.util.Map;

/** An error that is reported to the client as JSON with the given HTTP status. */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final transient Map<String, Object> extra = new LinkedHashMap<>();

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException with(String key, Object value) {
        extra.put(key, value);
        return this;
    }

    public int getStatus() {
        return status;
    }

    public Map<String, Object> getExtra() {
        return extra;
    }
}
