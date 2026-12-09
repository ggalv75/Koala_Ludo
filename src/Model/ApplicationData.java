package Model;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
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
            if (!questions.isInitialized()) {
                questions.importOnce(seed == null ? QuestionRepository.fromResources() : seed);
            }
            ApplicationData data = new ApplicationData(root, database, questions);
            data.loadQuestionBank();
            data.administrators.needsInitialSetup();
            return data;
        } catch (IOException | SQLException | RuntimeException error) {
            database.close();
            throw error;
        }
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
