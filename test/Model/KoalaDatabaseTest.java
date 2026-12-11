package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KoalaDatabaseTest {

    @TempDir
    Path directory;

    // Test data only. The application's key will not be hard-coded.
    private static char[] testKey() {
        return "Test-Only-Database-Key-0123456789-ABC".toCharArray();
    }

    @Test
    void createsRequiredTables() throws Exception {
        try (KoalaDatabase database = new KoalaDatabase(
                    directory.resolve("koala"), testKey());
             Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {

            for (String table : new String[]{
                    "app_metadata", "admin_accounts", "questions"}) {

                try (ResultSet rows = statement.executeQuery(
                        "SELECT COUNT(*) FROM " + table)) {

                    assertTrue(rows.next());
                    assertEquals(0, rows.getInt(1));
                }
            }
        }
    }

    @Test
    void preservesDataAfterClosingAndReopening() throws Exception {
        Path base = directory.resolve("nested").resolve("koala");
        String expected = "נתוני בדיקה שנשמרים בין הפעלות";

        try (KoalaDatabase database = new KoalaDatabase(base, testKey());
             Connection connection = database.openConnection();
             PreparedStatement insert = connection.prepareStatement(
                     "INSERT INTO app_metadata "
                             + "(entry_name, entry_value) VALUES (?, ?)")) {

            insert.setString(1, "persistence-test");
            insert.setString(2, expected);

            assertEquals(1, insert.executeUpdate());
        }

        assertTrue(Files.isRegularFile(Path.of(base + ".mv.db")));

        try (KoalaDatabase reopened = new KoalaDatabase(base, testKey());
             Connection connection = reopened.openConnection();
             PreparedStatement select = connection.prepareStatement(
                     "SELECT entry_value FROM app_metadata "
                             + "WHERE entry_name = ?")) {

            select.setString(1, "persistence-test");

            try (ResultSet rows = select.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(expected, rows.getString(1));
                assertFalse(rows.next());
            }
        }
    }

    @Test
    void rejectsWrongEncryptionKeyWithoutDamagingExistingDatabase()
            throws Exception {

        Path base = directory.resolve("koala");

        try (KoalaDatabase database = new KoalaDatabase(base, testKey())) {
            assertNotNull(database);
        }

        assertThrows(SQLException.class, () -> {
            try (KoalaDatabase ignored = new KoalaDatabase(
                    base,
                    "Wrong-Test-Database-Key-0123456789-ABC".toCharArray())) {

                fail("Opening the encrypted database must fail");
            }
        });

        try (KoalaDatabase reopened = new KoalaDatabase(base, testKey());
             Connection connection = reopened.openConnection()) {

            assertFalse(connection.isClosed());
        }
    }

    @Test
    void refusesNewConnectionsAfterCloseAndDoesNotModifyCallerKey()
            throws Exception {

        char[] key = testKey();
        char[] original = key.clone();

        KoalaDatabase database = new KoalaDatabase(
                directory.resolve("koala"), key);

        try {
            assertArrayEquals(original, key);
        } finally {
            database.close();
        }

        assertArrayEquals(original, key);

        assertThrows(
                IllegalStateException.class,
                database::openConnection);

        assertDoesNotThrow(database::close);
    }

    @Test
    void rejectsInvalidConfigurationBeforeCreatingDatabase() {
        Path base = directory.resolve("invalid");

        assertAll(
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> new KoalaDatabase(
                                base, "short".toCharArray())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> new KoalaDatabase(
                                base,
                                "Invalid key with spaces 01234567890123456789"
                                        .toCharArray())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> new KoalaDatabase(
                                directory.resolve("invalid.mv.db"),
                                testKey())),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> new KoalaDatabase(
                                directory.resolve("invalid;settings"),
                                testKey()))
        );

        assertFalse(Files.exists(Path.of(base + ".mv.db")));
    }
}