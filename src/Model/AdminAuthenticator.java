package Model;

/**
 * Checks the details an administrator enters before the question management wizard opens
 * (SRS FR-54, NFR-03). The login screen depends only on this interface; the class that stores
 * the credentials securely (hashed, NFR-04) implements it.
 */
public interface AdminAuthenticator {

    /**
     * True when the user name and password belong to an authorized administrator.
     * The caller clears the password array after the call.
     */
    boolean authenticate(String username, char[] password);

    /** Failed logins still allowed before the login is blocked; 0 means it is blocked now. */
    int remainingAttempts();

    /** Refuses every login. Used until a real credential store is configured. */
    static AdminAuthenticator denyAll() {
        return new AdminAuthenticator() {
            @Override public boolean authenticate(String username, char[] password) { return false; }
            @Override public int remainingAttempts() { return 0; }
        };
    }
}
