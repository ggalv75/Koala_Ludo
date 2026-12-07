package Model;

/**
 * Checks the details an administrator enters before the question management wizard opens
 * (SRS FR-54, NFR-03). The login screen depends only on this interface; the class that stores
 * the credentials securely (hashed, NFR-04) implements it.
 */
@FunctionalInterface
public interface AdminAuthenticator {

    /**
     * True when the user name and password belong to an authorized administrator.
     * The caller clears the password array after the call.
     */
    boolean authenticate(String username, char[] password);

    /** Refuses every login. Used until a real credential store is configured. */
    static AdminAuthenticator denyAll() {
        return (username, password) -> false;
    }
}
