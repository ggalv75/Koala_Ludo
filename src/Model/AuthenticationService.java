package Model;

import java.util.Objects;
import java.util.Optional;

/**
 * Authenticates the administrator and controls one desktop application's
 * administrator session. Independent of Swing and of the storage technology.
 */
public final class AuthenticationService implements AdminAuthenticator {

    /**
     * Returns a PasswordHasher representation for an authorized administrator.
     * Ordinary players must not have entries in this store.
     */
    @FunctionalInterface
    public interface AdminCredentialStore {
        Optional<String> findPasswordHash(String username);
    }

    // A non-secret dummy value ensures unknown names also perform password
    // derivation. It is never accepted as an administrator account.
    private static final String DUMMY_HASH =
            "pbkdf2-sha256$600000$AAAAAAAAAAAAAAAAAAAAAA==$"
            + "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    private final AdminCredentialStore credentials;
    private String authenticatedUsername;

    public AuthenticationService(AdminCredentialStore credentials) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
    }

    /**
     * Every attempt clears any previous session, including a storage failure.
     * Usernames are case-sensitive after trimming surrounding whitespace.
     * Passwords are not trimmed or modified; the caller clears their array.
     */
    @Override
    public synchronized boolean authenticate(String username, char[] password) {
        logout();

        if (username == null || username.strip().isEmpty()
                || password == null || password.length == 0) {
            return false;
        }

        String normalizedUsername = username.strip();

        Optional<String> stored = Objects.requireNonNull(
                credentials.findPasswordHash(normalizedUsername),
                "Credential store must return an Optional");

        boolean matches = PasswordHasher.verify(
                password, stored.orElse(DUMMY_HASH));

        if (stored.isEmpty() || !matches) {
            return false;
        }

        authenticatedUsername = normalizedUsername;
        return true;
    }

    public synchronized boolean isAuthenticated() {
        return authenticatedUsername != null;
    }

    public synchronized Optional<String> currentAdministrator() {
        return Optional.ofNullable(authenticatedUsername);
    }

    /** Every administrative service operation must call this before accessing data. */
    public synchronized void requireAdministrator() {
        if (!isAuthenticated()) {
            throw new SecurityException(
                    "Administrator authentication is required");
        }
    }

    /** Called when leaving question management or closing the application. */
    public synchronized void logout() {
        authenticatedUsername = null;
    }
}