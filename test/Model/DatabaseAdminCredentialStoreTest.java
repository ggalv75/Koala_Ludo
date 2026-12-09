package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseAdminCredentialStoreTest {

    @TempDir
    Path directory;

    private KoalaDatabase database;
    private DatabaseAdminCredentialStore store;

    private static char[] key() {
        return "Test-Administrator-Database-Key-0123456789"
                .toCharArray();
    }

    private static char[] password() {
        return "Only-A-Test-Admin-Password-27!".toCharArray();
    }

    @BeforeEach
    void setUp() throws Exception {
        database = new KoalaDatabase(
                directory.resolve("koala"), key());

        store = new DatabaseAdminCredentialStore(database);
    }

    @AfterEach
    void tearDown() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void newDatabaseRequiresInitialSetup() throws Exception {
        assertTrue(store.needsInitialSetup());
        assertTrue(store.findPasswordHash("dor-admin").isEmpty());
    }

    @Test
    void firstSetupStoresAHashAndCompletesSetup() throws Exception {
        store.initializeFirstAdministrator(
                "dor-admin", password());

        assertFalse(store.needsInitialSetup());

        String stored = store.findPasswordHash(
                "dor-admin").orElseThrow();

        assertNotEquals(new String(password()), stored);
        assertTrue(PasswordHasher.verify(password(), stored));
    }

    @Test
    void worksWithExistingAuthenticationService() throws Exception {
        store.initializeFirstAdministrator(
                "dor-admin", password());

        AuthenticationService authentication =
                new AuthenticationService(store);

        assertFalse(authentication.isAuthenticated());

        assertTrue(authentication.authenticate(
                "dor-admin", password()));

        assertFalse(authentication.authenticate(
                "dor-admin", "wrong".toCharArray()));

        assertFalse(authentication.authenticate(
                "ordinary-player", password()));
    }

    @Test
    void administratorRemainsAvailableAfterReopening()
            throws Exception {

        store.initializeFirstAdministrator(
                "dor-admin", password());

        database.close();

        database = new KoalaDatabase(
                directory.resolve("koala"), key());

        store = new DatabaseAdminCredentialStore(database);

        assertFalse(store.needsInitialSetup());

        assertTrue(new AuthenticationService(store)
                .authenticate("dor-admin", password()));
    }

    @Test
    void cannotReplaceFirstAdministratorOrAddAnotherThroughSetup()
            throws Exception {

        store.initializeFirstAdministrator(
                "dor-admin", password());

        String originalHash = store.findPasswordHash(
                "dor-admin").orElseThrow();

        assertThrows(
                IllegalStateException.class,
                () -> store.initializeFirstAdministrator(
                        "another-admin", password()));

        assertEquals(
                originalHash,
                store.findPasswordHash("dor-admin").orElseThrow());

        assertTrue(store.findPasswordHash(
                "another-admin").isEmpty());
    }

    @Test
    void sqlLookingUsernamesAreHandledAsLiteralData()
            throws Exception {

        String username = "dor-admin' OR '1'='1";

        store.initializeFirstAdministrator(username, password());

        AuthenticationService authentication =
                new AuthenticationService(store);

        assertFalse(authentication.authenticate(
                "dor-admin", password()));

        assertTrue(authentication.authenticate(
                username, password()));
    }

    @Test
    void rejectsInvalidUsernamesWithoutCompletingSetup()
            throws Exception {

        assertAll(
                () -> assertThrows(
                        NullPointerException.class,
                        () -> store.initializeFirstAdministrator(
                                null, password())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "   ", password())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "x".repeat(101), password())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "dor\u0000admin", password()))
        );

        assertTrue(store.needsInitialSetup());
    }

    @Test
    void rejectsInvalidPasswordsWithoutCompletingSetup()
            throws Exception {

        assertAll(
                () -> assertThrows(
                        NullPointerException.class,
                        () -> store.initializeFirstAdministrator(
                                "dor-admin", null)),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "dor-admin",
                                "short".toCharArray())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "dor-admin",
                                " ".repeat(12).toCharArray())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> store.initializeFirstAdministrator(
                                "dor-admin",
                                new char[1025]))
        );

        assertTrue(store.needsInitialSetup());
    }

    @Test
    void normalizesUsernameWhitespace() throws Exception {
        store.initializeFirstAdministrator(
                "  dor-admin  ", password());

        assertTrue(store.findPasswordHash(
                "dor-admin").isPresent());

        assertTrue(store.findPasswordHash(
                "  dor-admin  ").isPresent());

        assertTrue(store.findPasswordHash(
                "DOR-ADMIN").isEmpty());
    }

    @Test
    void doesNotModifyCallersPasswordArray() throws Exception {
        char[] candidate = password();
        char[] original = candidate.clone();

        store.initializeFirstAdministrator(
                "dor-admin", candidate);

        assertArrayEquals(original, candidate);
    }

    @Test
    void completedSetupWithMissingAccountDoesNotAllowNewOwner()
            throws Exception {

        try (Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate(
                    "INSERT INTO app_metadata "
                            + "(entry_name, entry_value) "
                            + "VALUES ('admin-initialized-v1', '1')");
        }

        assertThrows(
                IllegalStateException.class,
                store::needsInitialSetup);

        assertThrows(
                IllegalStateException.class,
                () -> store.initializeFirstAdministrator(
                        "another-admin", password()));

        assertTrue(store.findPasswordHash(
                "another-admin").isEmpty());
    }

    @Test
    void failedAccountInsertRollsBackSetupMarker()
            throws Exception {

        try (Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate(
                    "ALTER TABLE admin_accounts "
                            + "ADD CONSTRAINT test_blocked_username "
                            + "CHECK (username <> 'blocked')");
        }

        assertThrows(
                SQLException.class,
                () -> store.initializeFirstAdministrator(
                        "blocked", password()));

        assertTrue(store.needsInitialSetup());

        store.initializeFirstAdministrator(
                "dor-admin", password());

        assertFalse(store.needsInitialSetup());
    }

    @Test
    void concurrentSetupAttemptsCannotRegisterTwoFirstAdministrators()
            throws Exception {

        var executor = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);

        try {
            Callable<Boolean> first =
                    () -> attemptSetup("first-admin", barrier);

            Callable<Boolean> second =
                    () -> attemptSetup("second-admin", barrier);

            var firstResult = executor.submit(first);
            var secondResult = executor.submit(second);

            boolean firstWon =
                    firstResult.get(30, TimeUnit.SECONDS);

            boolean secondWon =
                    secondResult.get(30, TimeUnit.SECONDS);

            assertNotEquals(firstWon, secondWon);

            assertEquals(
                    firstWon,
                    store.findPasswordHash(
                            "first-admin").isPresent());

            assertEquals(
                    secondWon,
                    store.findPasswordHash(
                            "second-admin").isPresent());

            assertFalse(store.needsInitialSetup());

        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attemptSetup(
            String username, CyclicBarrier barrier) throws Exception {

        var independentStore =
                new DatabaseAdminCredentialStore(database);

        barrier.await(30, TimeUnit.SECONDS);

        try {
            independentStore.initializeFirstAdministrator(
                    username, password());

            return true;

        } catch (IllegalStateException | SQLException alreadyInitialized) {
            return false;
        }
    }

    @Test
    void rejectsMissingDatabase() {
        assertThrows(
                NullPointerException.class,
                () -> new DatabaseAdminCredentialStore(null));
    }

    @Test
    void databaseFailureRevokesPreviousAuthentication()
            throws Exception {

        store.initializeFirstAdministrator(
                "dor-admin", password());

        AuthenticationService authentication =
                new AuthenticationService(store);

        assertTrue(authentication.authenticate(
                "dor-admin", password()));

        database.close();

        assertThrows(
                IllegalStateException.class,
                () -> authentication.authenticate(
                        "dor-admin", password()));

        assertFalse(authentication.isAuthenticated());
    }
}