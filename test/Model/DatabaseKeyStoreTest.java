package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseKeyStoreTest {

    @TempDir
    Path directory;

    private Path databaseBase() {
        return directory.resolve("data").resolve("koala");
    }

    private Path keyFile() {
        return directory.resolve("keys").resolve("koala-db.key");
    }

    @Test
    void createsA256BitKeyForNewDatabase() throws Exception {
        char[] key = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        try {
            assertTrue(Files.isRegularFile(keyFile()));

            assertEquals(
                    32,
                    Base64.getDecoder()
                            .decode(new String(key)).length);
        } finally {
            Arrays.fill(key, '\0');
        }
    }

    @Test
    void reloadsTheSameKeyWithoutRewritingTheFile() throws Exception {
        char[] first = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        byte[] before = Files.readAllBytes(keyFile());

        char[] second = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        try {
            assertArrayEquals(first, second);
            assertNotSame(first, second);

            assertArrayEquals(
                    before, Files.readAllBytes(keyFile()));
        } finally {
            Arrays.fill(first, '\0');
            Arrays.fill(second, '\0');
            Arrays.fill(before, (byte) 0);
        }
    }

    @Test
    void independentlyCreatedStoresUseDifferentKeys() throws Exception {
        char[] first = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        char[] second = DatabaseKeyStore.loadOrCreate(
                directory.resolve("another-db"),
                directory.resolve("another.key"));

        try {
            assertFalse(Arrays.equals(first, second));
        } finally {
            Arrays.fill(first, '\0');
            Arrays.fill(second, '\0');
        }
    }

    @Test
    void savedKeyReopensTheEncryptedDatabaseAndPreservesData()
            throws Exception {

        char[] first = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        try (KoalaDatabase database = new KoalaDatabase(
                    databaseBase(), first);
             Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate(
                    "INSERT INTO app_metadata "
                            + "(entry_name, entry_value) "
                            + "VALUES ('key-test', 'saved')");
        } finally {
            Arrays.fill(first, '\0');
        }

        char[] second = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        try (KoalaDatabase reopened = new KoalaDatabase(
                    databaseBase(), second);
             Connection connection = reopened.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT entry_value FROM app_metadata "
                             + "WHERE entry_name = 'key-test'")) {

            assertTrue(rows.next());
            assertEquals("saved", rows.getString(1));
        } finally {
            Arrays.fill(second, '\0');
        }
    }

    @Test
    void missingKeyForExistingDatabaseDoesNotCreateAReplacement()
            throws Exception {

        char[] original =
                "Temporary-Test-Database-Key-0123456789".toCharArray();

        try (KoalaDatabase database = new KoalaDatabase(
                databaseBase(), original)) {

            assertNotNull(database);
        } finally {
            Arrays.fill(original, '\0');
        }

        assertThrows(
                IOException.class,
                () -> DatabaseKeyStore.loadOrCreate(
                        databaseBase(), keyFile()));

        assertFalse(Files.exists(keyFile()));
        assertFalse(Files.exists(keyFile().getParent()));
    }

    @Test
    void damagedKeyIsNotOverwritten() throws Exception {
        Files.createDirectories(keyFile().getParent());
        Files.writeString(keyFile(), "damaged-key-file");

        assertThrows(
                IOException.class,
                () -> DatabaseKeyStore.loadOrCreate(
                        databaseBase(), keyFile()));

        assertEquals(
                "damaged-key-file",
                Files.readString(keyFile()));
    }

    @Test
    void rejectsCorrectHeaderWithWrongKeyLength() throws Exception {
        Files.createDirectories(keyFile().getParent());

        String invalid = "KOALA-DB-KEY-1\n"
                + Base64.getEncoder()
                        .encodeToString(new byte[16])
                + "\n";

        Files.writeString(keyFile(), invalid);

        assertThrows(
                IOException.class,
                () -> DatabaseKeyStore.loadOrCreate(
                        databaseBase(), keyFile()));

        assertEquals(invalid, Files.readString(keyFile()));
    }

    @Test
    void rejectsDirectoryInsteadOfAKeyFile() throws Exception {
        Files.createDirectories(keyFile());

        assertThrows(
                IOException.class,
                () -> DatabaseKeyStore.loadOrCreate(
                        databaseBase(), keyFile()));
    }

    @Test
    void newlyCreatedKeyHasOwnerOnlyPermissions() throws Exception {
        char[] key = DatabaseKeyStore.loadOrCreate(
                databaseBase(), keyFile());

        Arrays.fill(key, '\0');

        if (Files.getFileStore(keyFile())
                .supportsFileAttributeView("posix")) {

            assertEquals(
                    PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(keyFile()));
        } else {
            var view = Files.getFileAttributeView(
                    keyFile(), AclFileAttributeView.class);

            assertNotNull(view);

            var entries = view.getAcl();
            var owner = Files.getOwner(keyFile());

            assertFalse(entries.isEmpty());

            assertTrue(entries.stream().allMatch(entry ->
                    entry.type() == AclEntryType.ALLOW
                            && entry.principal().equals(owner)));
        }
    }
}