package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthenticationServiceTest {

    private static final String ADMIN = "dor-admin";
    private static String passwordHash;

    private AuthenticationService service;

    @BeforeAll
    static void prepareCredentials() {
        passwordHash = PasswordHasher.hash(password());
    }

    @BeforeEach
    void setUp() {
        service = new AuthenticationService(username ->
                ADMIN.equals(username)
                        ? Optional.of(passwordHash)
                        : Optional.empty());
    }

    private static char[] password() {
        return "Only-A-Test-Password-27!".toCharArray();
    }

    @Test
    void startsWithoutAdministratorPrivileges() {
        assertFalse(service.isAuthenticated());
        assertTrue(service.currentAdministrator().isEmpty());

        assertThrows(
                SecurityException.class,
                service::requireAdministrator);
    }

    @Test
    void validCredentialsCreateAdministratorSession() {
        assertTrue(service.authenticate(ADMIN, password()));
        assertTrue(service.isAuthenticated());

        assertEquals(
                Optional.of(ADMIN),
                service.currentAdministrator());

        assertDoesNotThrow(service::requireAdministrator);
    }

    @Test
    void rejectsWrongPassword() {
        assertFalse(service.authenticate(
                ADMIN, "wrong-password".toCharArray()));

        assertFalse(service.isAuthenticated());

        assertThrows(
                SecurityException.class,
                service::requireAdministrator);
    }

    @Test
    void rejectsUnknownUsernameEvenWithCorrectPassword() {
        assertFalse(service.authenticate(
                "ordinary-player", password()));

        assertFalse(service.isAuthenticated());
    }

    @Test
    void usernameComparisonIsCaseSensitive() {
        assertFalse(service.authenticate(
                "DOR-ADMIN", password()));
    }

    @Test
    void stripsSurroundingUsernameWhitespace() {
        assertTrue(service.authenticate(
                "  " + ADMIN + "  ", password()));

        assertEquals(
                Optional.of(ADMIN),
                service.currentAdministrator());
    }

    @Test
    void rejectsNullAndBlankUsernamesBeforeAccessingStorage() {
        AuthenticationService guarded =
                new AuthenticationService(username -> {
                    fail("Storage must not be accessed for missing usernames");
                    return Optional.empty();
                });

        assertFalse(guarded.authenticate(null, password()));
        assertFalse(guarded.authenticate("", password()));
        assertFalse(guarded.authenticate("   ", password()));
    }

    @Test
    void rejectsNullAndEmptyPasswordsBeforeAccessingStorage() {
        AuthenticationService guarded =
                new AuthenticationService(username -> {
                    fail("Storage must not be accessed for missing passwords");
                    return Optional.empty();
                });

        assertFalse(guarded.authenticate(ADMIN, null));
        assertFalse(guarded.authenticate(ADMIN, new char[0]));
    }

    @Test
    void logoutRevokesAdministratorPrivileges() {
        assertTrue(service.authenticate(ADMIN, password()));

        service.logout();

        assertFalse(service.isAuthenticated());
        assertTrue(service.currentAdministrator().isEmpty());

        assertThrows(
                SecurityException.class,
                service::requireAdministrator);
    }

    @Test
    void failedLoginRevokesPreviousSession() {
        assertTrue(service.authenticate(ADMIN, password()));

        assertFalse(service.authenticate(
                ADMIN, "wrong".toCharArray()));

        assertThrows(
                SecurityException.class,
                service::requireAdministrator);
    }

    @Test
    void storageFailureRevokesPreviousSession() {
        AtomicBoolean unavailable = new AtomicBoolean();

        AuthenticationService changing =
                new AuthenticationService(username -> {
                    if (unavailable.get()) {
                        throw new IllegalStateException(
                                "Storage unavailable");
                    }

                    return Optional.of(passwordHash);
                });

        assertTrue(changing.authenticate(ADMIN, password()));

        unavailable.set(true);

        assertThrows(
                IllegalStateException.class,
                () -> changing.authenticate(ADMIN, password()));

        assertFalse(changing.isAuthenticated());

        assertThrows(
                SecurityException.class,
                changing::requireAdministrator);
    }

    @Test
    void rejectsMalformedStoredHash() {
        AuthenticationService invalid =
                new AuthenticationService(username ->
                        Optional.of("not-a-valid-hash"));

        assertFalse(invalid.authenticate(ADMIN, password()));

        assertThrows(
                SecurityException.class,
                invalid::requireAdministrator);
    }

    @Test
    void doesNotModifyCallersPassword() {
        char[] candidate = password();
        char[] original = candidate.clone();

        assertTrue(service.authenticate(ADMIN, candidate));

        assertArrayEquals(original, candidate);
    }

    @Test
    void rejectsMissingCredentialStore() {
        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(null));
    }
}