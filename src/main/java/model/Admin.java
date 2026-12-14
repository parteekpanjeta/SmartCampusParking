package model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class Admin {

    private static final String DEFAULT_USERNAME = "admin";
    private static final String DEFAULT_PASSWORD = "admin123";

    private final String adminId;
    private final String username;
    // Only a digest is kept in memory, never the plain-text password.
    private final byte[] passwordHash;
    private final boolean usingDefaultCredentials;

    public Admin(String adminId, String username, String password) {
        this(adminId, username, password, false);
    }

    private Admin(String adminId, String username, String password, boolean usingDefaults) {
        this.adminId = adminId;
        this.username = username;
        this.passwordHash = hash(password);
        this.usingDefaultCredentials = usingDefaults;
    }

    /**
     * Reads ADMIN_USERNAME / ADMIN_PASSWORD from the environment.
     * Falls back to a development default (admin / admin123) when they are not set.
     */
    public static Admin fromEnvironment(String adminId) {
        String user = System.getenv("ADMIN_USERNAME");
        String pass = System.getenv("ADMIN_PASSWORD");
        boolean defaults = user == null || user.isEmpty() || pass == null || pass.isEmpty();
        return new Admin(adminId,
                defaults ? DEFAULT_USERNAME : user,
                defaults ? DEFAULT_PASSWORD : pass,
                defaults);
    }

    public boolean isUsingDefaultCredentials() {
        return usingDefaultCredentials;
    }

    public String getAdminId() {
        return adminId;
    }

    public String getUsername() {
        return username;
    }

    public boolean login(String enteredUsername, String enteredPassword) {
        if (enteredUsername == null || enteredPassword == null) {
            return false;
        }
        boolean userOk = username.equals(enteredUsername);
        // Constant-time comparison of the digests.
        boolean passOk = MessageDigest.isEqual(passwordHash, hash(enteredPassword));
        return userOk && passOk;
    }

    private static byte[] hash(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available.", e);
        }
    }

    public void displayAdminDetails() {
        System.out.println("\n========== ADMIN DETAILS ==========");
        System.out.println("Admin ID: " + adminId);
        System.out.println("Username: " + username);
        System.out.println("===================================");
    }
}
