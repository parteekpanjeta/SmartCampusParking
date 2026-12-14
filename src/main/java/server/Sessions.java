package server;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side login sessions identified by an unguessable random token. */
public class Sessions {

    public static final String COOKIE_NAME = "SCP_SESSION";
    private static final long IDLE_TIMEOUT_MILLIS = 2L * 60 * 60 * 1000;
    public static final long MAX_AGE_SECONDS = 8L * 60 * 60;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> lastSeen = new ConcurrentHashMap<>();

    public String create() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        lastSeen.put(token, System.currentTimeMillis());
        return token;
    }

    /** @return true if the token is known and has not been idle for too long (and refreshes it) */
    public boolean validate(String token) {
        if (token == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long seen = lastSeen.get(token);
        if (seen == null) {
            return false;
        }
        if (now - seen > IDLE_TIMEOUT_MILLIS) {
            lastSeen.remove(token);
            return false;
        }
        lastSeen.put(token, now);
        return true;
    }

    public void destroy(String token) {
        if (token != null) {
            lastSeen.remove(token);
        }
    }
}
