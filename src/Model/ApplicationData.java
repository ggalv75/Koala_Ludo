package Model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

/** Owns the persistent database, administrator session and question services. */
public final class ApplicationData implements AutoCloseable {
    private final Path directory;
    private final KoalaDatabase database;
    private final DatabaseQuestionRepository questions;
    private final DatabaseAdminCredentialStore administrators;
    private final AuthenticationService authentication;
    private final QuestionManagementService management;
    private volatile boolean closed;

    private ApplicationData(Path directory, KoalaDatabase database,
                            DatabaseQuestionRepository questions) {
        this.directory = directory;
        this.database = database;
        this.questions = questions;
        administrators = new DatabaseAdminCredentialStore(database);
        authentication = new AuthenticationService(administrators);
        management = new QuestionManagementService(authentication, questions);
    }

    /** A stable user-specific location, independent of the JAR's working directory. */
    public static ApplicationData openDefault() throws IOException, SQLException {
        return open(Path.of(System.getProperty("user.home"), ".koala-ludo"));
    }

    /** The bundled bank is a validated seed; existing database content is never overwritten. */
    public static ApplicationData open(Path directory) throws IOException, SQLException {
        return openInternal(directory, null);
    }

    /** Explicit directory and seed allow isolated integration tests. */
    public static ApplicationData open(Path directory, QuestionRepository seed)
            throws IOException, SQLException {
        return openInternal(directory, Objects.requireNonNull(seed, "seed"));
    }

    private static ApplicationData openInternal(Path directory, QuestionRepository seed)
            throws IOException, SQLException {
        Path root = Objects.requireNonNull(directory, "directory").toAbsolutePath().normalize();
        Path databaseBase = root.resolve("data").resolve("koala");
        Path keyFile = root.resolve("keys").resolve("koala-db.key");
        char[] key = DatabaseKeyStore.loadOrCreate(databaseBase, keyFile);
        KoalaDatabase database;
        try {
            database = new KoalaDatabase(databaseBase, key);
        } finally {
            Arrays.fill(key, '\0');
        }
        try {
            DatabaseQuestionRepository questions = new DatabaseQuestionRepository(database);
            // Tests that pass an explicit seed have no bundled file to fingerprint.
            String fingerprint = seed == null ? bundledSeedFingerprint() : null;
            if (!questions.isInitialized()) {
                QuestionRepository bank = seed == null ? QuestionRepository.fromResources() : seed;
                questions.importOnce(bank);
                questions.applySeedUpdates(bank, fingerprint);
            } else if (seed != null || questions.seedUpdateNeeded(fingerprint)) {
                applyNewSeedQuestions(questions, seed, fingerprint);
            }
            ApplicationData data = new ApplicationData(root, database, questions);
            data.loadQuestionBank();
            if (data.administrators.needsInitialSetup()) {
                char[] code = DatabaseKeyStore.loadOrCreateSetupCode(data.setupCodeFile());
                Arrays.fill(code, '\0');
            }
            return data;
        } catch (IOException | SQLException | RuntimeException error) {
            database.close();
            throw error;
        }
    }

    /**
     * A newer JAR may bundle more questions. Only questions this database
     * never received are added; edits and deletions are kept. Without the
     * seed key the game keeps the current bank and tries again next launch.
     */
    /**
     * Adds only seed questions that this database has not received before.
     * Existing edits and deletions are preserved.
     */
    private static void applyNewSeedQuestions(DatabaseQuestionRepository questions,
                                              QuestionRepository seed, String fingerprint)
            throws IOException, SQLException {
        QuestionRepository bank = seed == null
                ? QuestionRepository.fromResources()
                : seed;

        questions.applySeedUpdates(bank, fingerprint);
    }

    /** SHA-256 of the bundled questions.json; reading it needs no seed key. */
    static String bundledSeedFingerprint() throws IOException {
        try (InputStream stream = ApplicationData.class.getResourceAsStream("/questions.json")) {
            if (stream == null) throw new IOException("Missing classpath resource: /questions.json");
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes()));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by every Java runtime", impossible);
        }
    }

    /** Where the one-time administrator setup code is written on first run. */
    public Path setupCodeFile() {
        return directory.resolve("keys").resolve("admin-setup.key");
    }

    /**
     * First-run setup, allowed only with the one-time code from setupCodeFile().
     * The code file is deleted once the administrator exists.
     * The caller clears all three arrays.
     */
    public void initializeFirstAdministrator(String username, char[] password, char[] setupCode)
            throws IOException, SQLException {
        requireOpen();
        Objects.requireNonNull(setupCode, "setupCode");
        Path codeFile = setupCodeFile();
        char[] expected = DatabaseKeyStore.loadExisting(codeFile);
        try {
            if (!sameCode(expected, setupCode)) {
                throw new IllegalArgumentException("Invalid administrator setup code");
            }
            administrators.initializeFirstAdministrator(username, password);
        } finally {
            Arrays.fill(expected, '\0');
        }
        Files.deleteIfExists(codeFile);
    }

    /** Constant-time comparison; surrounding spaces from copy and paste are ignored. */
    private static boolean sameCode(char[] expected, char[] given) {
        int start = 0;
        int end = given.length;
        while (start < end && Character.isWhitespace(given[start])) start++;
        while (end > start && Character.isWhitespace(given[end - 1])) end--;
        int difference = expected.length ^ (end - start);
        for (int i = 0; i < expected.length; i++) {
            char other = start + i < end ? given[start + i] : 0;
            difference |= expected[i] ^ other;
        }
        return difference == 0;
    }

    public Path directory() {
        requireOpen();
        return directory;
    }

    /** Only the first-run setup should use account initialization. */
    public DatabaseAdminCredentialStore administrators() {
        requireOpen();
        return administrators;
    }

    public AuthenticationService authentication() {
        requireOpen();
        return authentication;
    }

    public QuestionManagementService questionManagement() {
        requireOpen();
        return management;
    }

    /** Call once for each new game; do not reload a running game's questions. */
    public QuestionRepository loadQuestionBank() throws IOException, SQLException {
        requireOpen();
        return QuestionRepository.fromDatabase(questions);
    }

    private void requireOpen() {
        if (closed) throw new IllegalStateException("Application data has been closed");
    }

    @Override
    public void close() {
        synchronized (authentication) {
            if (closed) return;
            closed = true;
            authentication.logout();
            database.close();
        }
    }
}
