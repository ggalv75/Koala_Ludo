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

    /** Fails the login the given number of times with a wrong password. */
    private void failLogin(int times) {
        for (int i = 0; i < times; i++) {
            assertFalse(service.authenticate(ADMIN, "wrong".toCharArray()));
        }
    }

    @Test
    void lastAllowedAttemptStillAcceptsTheCorrectPassword() {
        failLogin(AuthenticationService.MAX_FAILED_ATTEMPTS - 1);

        assertEquals(1, service.remainingAttempts());
        assertTrue(service.authenticate(ADMIN, password()));
    }

    @Test
    void threeFailuresBlockEvenTheCorrectPassword() {
        failLogin(AuthenticationService.MAX_FAILED_ATTEMPTS);

        assertEquals(0, service.remainingAttempts());
        assertFalse(service.authenticate(ADMIN, password()));
        assertFalse(service.isAuthenticated());
        assertEquals(0, service.remainingAttempts(), "never below zero");
    }

    @Test
    void logoutDoesNotLiftTheBlock() {
        failLogin(AuthenticationService.MAX_FAILED_ATTEMPTS);

        service.logout(); // the Controller does this on every visit to the main menu

        assertEquals(0, service.remainingAttempts());
        assertFalse(service.authenticate(ADMIN, password()));
    }

    @Test
    void unknownUsernameCountsAsFailedAttempt() {
        assertFalse(service.authenticate("ordinary-player", password()));

        assertEquals(2, service.remainingAttempts());
    }

    @Test
    void successfulLoginResetsFailedAttempts() {
        failLogin(2);

        assertTrue(service.authenticate(ADMIN, password()));

        assertEquals(AuthenticationService.MAX_FAILED_ATTEMPTS, service.remainingAttempts());
    }

    @Test
    void missingDetailsAndStorageFailureAreNotFailedAttempts() {
        AuthenticationService unavailable = new AuthenticationService(username -> {
            throw new IllegalStateException("Storage unavailable");
        });

        assertFalse(unavailable.authenticate(" ", password()));
        assertFalse(unavailable.authenticate(ADMIN, new char[0]));
        assertThrows(
                IllegalStateException.class,
                () -> unavailable.authenticate(ADMIN, password()));

        assertEquals(AuthenticationService.MAX_FAILED_ATTEMPTS, unavailable.remainingAttempts());
    }

    @Test
    void rejectsMissingCredentialStore() {
        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationService(null));
    }
}