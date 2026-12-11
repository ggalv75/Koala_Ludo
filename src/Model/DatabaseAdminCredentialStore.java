package Model;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Optional;

/**
 * Stores administrator password hashes
 * in the encrypted application database.
 */
public final class DatabaseAdminCredentialStore
        implements AuthenticationService.AdminCredentialStore {

    public static final int MIN_PASSWORD_LENGTH = 12;

    private static final String SETUP_MARKER =
            "admin-initialized-v1";

    private final KoalaDatabase database;

    public DatabaseAdminCredentialStore(KoalaDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    /**
     * A completed setup with missing accounts requires recovery,
     * not registration of a new owner.
     */
    public boolean needsInitialSetup() throws SQLException {
        try (Connection connection = database.openConnection()) {
            boolean accounts = hasAccounts(connection);
            boolean initialized = hasSetupMarker(connection);

            if (initialized && !accounts) {
                throw new IllegalStateException(
                        "Administrator account is missing "
                                + "after completed setup");
            }

            return !accounts && !initialized;
        }
    }

    /**
     * Used only by the first-run setup.
     * Does not log the administrator in.
     *
     * The account and setup marker commit together.
     * A unique marker prevents two concurrent setup attempts
     * from registering different first owners.
     *
     * The caller clears the original password array.
     */
    public void initializeFirstAdministrator(
            String username, char[] password) throws SQLException {

        String normalized = validateUsername(username);
        validatePassword(password);

        String hash = PasswordHasher.hash(password);

        try (Connection connection = database.openConnection()) {
            connection.setAutoCommit(false);

            try {
                if (hasAccounts(connection)
                        || hasSetupMarker(connection)) {

                    throw new IllegalStateException(
                            "Administrator setup is already complete");
                }

                try (PreparedStatement marker =
                             connection.prepareStatement(
                                     "INSERT INTO app_metadata "
                                             + "(entry_name, entry_value) "
                                             + "VALUES (?, ?)")) {

                    marker.setString(1, SETUP_MARKER);
                    marker.setString(2, "1");
                    marker.executeUpdate();
                }

                try (PreparedStatement insert =
                             connection.prepareStatement(
                                     "INSERT INTO admin_accounts "
                                             + "(username, password_hash) "
                                             + "VALUES (?, ?)")) {

                    insert.setString(1, normalized);
                    insert.setString(2, hash);
                    insert.executeUpdate();
                }

                connection.commit();

            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    error.addSuppressed(rollbackFailure);
                }

                if (error instanceof SQLException sql
                        && "23505".equals(sql.getSQLState())) {

                    throw new IllegalStateException(
                            "Administrator setup is already complete",
                            error);
                }

                throw error;
            }
        }
    }

    /**
     * Called by AuthenticationService, not by a View.
     * Never returns a plain password.
     */
    @Override
    public Optional<String> findPasswordHash(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }

        String normalized = username.strip();

        if (normalized.length() > 100) {
            return Optional.empty();
        }

        try (Connection connection = database.openConnection();
             PreparedStatement query = connection.prepareStatement(
                     "SELECT password_hash FROM admin_accounts "
                             + "WHERE username = ?")) {

            query.setString(1, normalized);

            try (ResultSet rows = query.executeQuery()) {
                return rows.next()
                        ? Optional.of(rows.getString(1))
                        : Optional.empty();
            }

        } catch (SQLException error) {
            // The existing authentication interface cannot throw
            // a checked SQLException.
            throw new IllegalStateException(
                    "Cannot read administrator credentials", error);
        }
    }

    private static String validateUsername(String username) {
        String normalized = Objects.requireNonNull(
                username, "username").strip();

        if (normalized.isEmpty()
                || normalized.length() > 100
                || normalized.chars()
                        .anyMatch(Character::isISOControl)) {

            throw new IllegalArgumentException(
                    "Administrator username must contain "
                            + "1 to 100 non-control characters");
        }

        return normalized;
    }

    private static void validatePassword(char[] password) {
        Objects.requireNonNull(password, "password");

        boolean nonWhitespace = false;

        for (char ch : password) {
            if (!Character.isWhitespace(ch)) {
                nonWhitespace = true;
            }
        }

        if (password.length < MIN_PASSWORD_LENGTH
                || password.length > 1024
                || !nonWhitespace) {

            throw new IllegalArgumentException(
                    "Administrator password must contain "
                            + "12 to 1024 characters and not be blank");
        }
    }

    private static boolean hasAccounts(Connection connection)
            throws SQLException {

        try (Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery(
                     "SELECT username FROM admin_accounts "
                             + "FETCH FIRST 1 ROW ONLY")) {

            return rows.next();
        }
    }

    private static boolean hasSetupMarker(Connection connection)
            throws SQLException {

        try (PreparedStatement query = connection.prepareStatement(
                "SELECT entry_value FROM app_metadata "
                        + "WHERE entry_name = ?")) {

            query.setString(1, SETUP_MARKER);

            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }
}