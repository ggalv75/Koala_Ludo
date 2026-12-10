package Model;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Persists questions and their answer keys.
 *
 * CRUD methods are package-private: administrative access will go
 * through an authorization-checking Model service.
 */
public final class DatabaseQuestionRepository {

    private static final String IMPORT_MARKER = "questions-seed-v1";

    /** SHA-256 of the bundled questions.json that was last applied. */
    private static final String SEED_FINGERPRINT = "questions-seed-fingerprint";

    private static final String FIELDS =
            "topic, question_text, question_level, "
                    + "option_one, option_two, option_three, "
                    + "option_four, correct_index";

    private final KoalaDatabase database;

    /** Administrative data; not a player-facing question. */
    public record Entry(int id, QuestionDraft draft) {

        public Entry {
            if (id <= 0) {
                throw new IllegalArgumentException(
                        "Question id must be positive");
            }

            Objects.requireNonNull(draft, "draft");
        }

        /** Public question data, without the correct-answer index. */
        public Question publicQuestion() {
            return new Question(
                    id,
                    draft.topic(),
                    draft.text(),
                    draft.options(),
                    draft.level());
        }
    }

    public DatabaseQuestionRepository(KoalaDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    /** Lets startup avoid opening the distribution seed after a completed import. */
    synchronized boolean isInitialized() throws SQLException {
        try (Connection connection = database.openConnection()) {
            return imported(connection);
        }
    }

    /**
     * Run during startup, before exposing repositories to gameplay
     * or administration.
     *
     * Preserves source ids. Questions and the import marker commit
     * together. Subsequent calls return zero, even after questions
     * were edited or deleted.
     */
    public synchronized int importOnce(QuestionRepository seed)
            throws SQLException {

        Objects.requireNonNull(seed, "seed");

        try (Connection connection = database.openConnection()) {
            if (imported(connection)) {
                return 0;
            }

            if (questionCount(connection) != 0) {
                throw new SQLException(
                        "Refusing to seed a nonempty database "
                                + "without an import marker");
            }

            List<Question> source = seed.findAll();

            if (source.isEmpty()) {
                throw new IllegalArgumentException(
                        "Seed bank must not be empty");
            }

            long nextId = source.stream()
                    .mapToLong(Question::id)
                    .max()
                    .orElseThrow() + 1;

            if (nextId > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(
                        "Seed ids leave no room for new questions");
            }

            /*
             * H2 does not advance an identity for explicitly imported ids.
             * DDL commits implicitly, so reserve the sequence BEFORE
             * the data transaction.
             *
             * A failed import may leave an unused sequence range,
             * but no partial questions.
             */
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "ALTER TABLE questions ALTER COLUMN id "
                                + "RESTART WITH " + nextId);
            }

            connection.setAutoCommit(false);

            try {
                try (PreparedStatement insert =
                             connection.prepareStatement(
                                     "INSERT INTO questions (id, "
                                             + FIELDS
                                             + ") VALUES "
                                             + "(?, ?, ?, ?, ?, ?, ?, ?, ?)")) {

                    for (Question question : source) {
                        QuestionDraft draft = new QuestionDraft(
                                question.topic(),
                                question.text(),
                                question.options(),
                                question.level(),
                                correctIndex(seed, question.id()));

                        insert.setInt(1, question.id());
                        bind(insert, draft, 2);
                        insert.executeUpdate();
                    }
                }

                // The first import keeps seed ids, so each seed id maps to itself.
                for (Question question : source) {
                    recordSeed(connection, question.id(), question.id());
                }

                try (PreparedStatement marker =
                             connection.prepareStatement(
                                     "INSERT INTO app_metadata "
                                             + "(entry_name, entry_value) "
                                             + "VALUES (?, ?)")) {

                    marker.setString(1, IMPORT_MARKER);
                    marker.setString(
                            2, Integer.toString(source.size()));

                    marker.executeUpdate();
                }

                connection.commit();
                return source.size();

            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    error.addSuppressed(rollbackFailure);
                }

                throw error;
            }
        }
    }

    /**
     * True when the bundled bank differs from the one this database
     * last received. Reads no answers, so the seed key is not needed.
     */
    synchronized boolean seedUpdateNeeded(String fingerprint)
            throws SQLException {

        Objects.requireNonNull(fingerprint, "fingerprint");

        try (Connection connection = database.openConnection();
             PreparedStatement query = connection.prepareStatement(
                     "SELECT entry_value FROM app_metadata "
                             + "WHERE entry_name = ?")) {

            query.setString(1, SEED_FINGERPRINT);

            try (ResultSet rows = query.executeQuery()) {
                return !rows.next()
                        || !fingerprint.equals(rows.getString(1));
            }
        }
    }

    /**
     * Adds seed questions this database has not received yet.
     *
     * Never updates or deletes an existing row: after the first import
     * the questions belong to the administrator. A seed question the
     * administrator deleted is not added again. New questions get ids
     * from the database, so they never collide with questions the
     * administrator added.
     *
     * Everything commits together. Returns the number of added questions.
     * fingerprint may be null (tests with an explicit seed).
     */
    public synchronized int applySeedUpdates(
            QuestionRepository seed, String fingerprint)
            throws SQLException {

        Objects.requireNonNull(seed, "seed");

        try (Connection connection = database.openConnection()) {
            if (!imported(connection)) {
                throw new IllegalStateException(
                        "Run importOnce before applying seed updates");
            }

            connection.setAutoCommit(false);

            try {
                backfillLegacyImport(connection);

                Set<Integer> applied = appliedSeedIds(connection);
                int added = 0;

                try (PreparedStatement insert =
                             connection.prepareStatement(
                                     "INSERT INTO questions ("
                                             + FIELDS
                                             + ") VALUES "
                                             + "(?, ?, ?, ?, ?, ?, ?, ?)",
                                     Statement.RETURN_GENERATED_KEYS)) {

                    for (Question question : seed.findAll()) {
                        if (applied.contains(question.id())) {
                            continue;
                        }

                        bind(insert, new QuestionDraft(
                                question.topic(),
                                question.text(),
                                question.options(),
                                question.level(),
                                correctIndex(seed, question.id())), 1);

                        insert.executeUpdate();

                        try (ResultSet keys = insert.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException(
                                        "Database did not return a question id");
                            }

                            recordSeed(connection,
                                    question.id(), keys.getInt(1));
                        }

                        added++;
                    }
                }

                if (fingerprint != null) {
                    try (PreparedStatement marker =
                                 connection.prepareStatement(
                                         "MERGE INTO app_metadata "
                                                 + "(entry_name, entry_value) "
                                                 + "KEY (entry_name) "
                                                 + "VALUES (?, ?)")) {

                        marker.setString(1, SEED_FINGERPRINT);
                        marker.setString(2, fingerprint);
                        marker.executeUpdate();
                    }
                }

                connection.commit();
                return added;

            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    error.addSuppressed(rollbackFailure);
                }

                throw error;
            }
        }
    }

    /**
     * Databases created before seed_questions existed hold the
     * questions-seed-v1 marker only. That import kept the seed ids
     * 1..N (N is stored in the marker), so those ids count as applied,
     * including any the administrator deleted since.
     */
    private static void backfillLegacyImport(Connection connection)
            throws SQLException {

        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT COUNT(*) FROM seed_questions")) {

            rows.next();

            if (rows.getInt(1) > 0) {
                return;
            }
        }

        int legacyCount;

        try (PreparedStatement query = connection.prepareStatement(
                "SELECT entry_value FROM app_metadata "
                        + "WHERE entry_name = ?")) {

            query.setString(1, IMPORT_MARKER);

            try (ResultSet rows = query.executeQuery()) {
                rows.next();
                legacyCount = Integer.parseInt(rows.getString(1));
            }
        }

        try (PreparedStatement exists = connection.prepareStatement(
                "SELECT 1 FROM questions WHERE id = ?")) {

            for (int seedId = 1; seedId <= legacyCount; seedId++) {
                exists.setInt(1, seedId);

                try (ResultSet rows = exists.executeQuery()) {
                    recordSeed(connection, seedId,
                            rows.next() ? seedId : null);
                }
            }
        }
    }

    private static Set<Integer> appliedSeedIds(Connection connection)
            throws SQLException {

        Set<Integer> ids = new HashSet<>();

        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT seed_id FROM seed_questions")) {

            while (rows.next()) {
                ids.add(rows.getInt(1));
            }
        }

        return ids;
    }

    private static void recordSeed(
            Connection connection, int seedId, Integer questionId)
            throws SQLException {

        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO seed_questions (seed_id, question_id) "
                        + "VALUES (?, ?)")) {

            insert.setInt(1, seedId);

            if (questionId == null) {
                insert.setNull(2, java.sql.Types.INTEGER);
            } else {
                insert.setInt(2, questionId);
            }

            insert.executeUpdate();
        }
    }

    synchronized List<Entry> findAll() throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement query = connection.prepareStatement(
                     "SELECT * FROM questions ORDER BY id");
             ResultSet rows = query.executeQuery()) {

            List<Entry> result = new ArrayList<>();

            while (rows.next()) {
                result.add(readEntry(rows));
            }

            return List.copyOf(result);
        }
    }

    synchronized Optional<Entry> findById(int id)
            throws SQLException {

        try (Connection connection = database.openConnection();
             PreparedStatement query = connection.prepareStatement(
                     "SELECT * FROM questions WHERE id = ?")) {

            query.setInt(1, id);

            try (ResultSet rows = query.executeQuery()) {
                return rows.next()
                        ? Optional.of(readEntry(rows))
                        : Optional.empty();
            }
        }
    }

    synchronized Entry add(QuestionDraft draft)
            throws SQLException {

        Objects.requireNonNull(draft, "draft");

        try (Connection connection = database.openConnection();
             PreparedStatement insert = connection.prepareStatement(
                     "INSERT INTO questions ("
                             + FIELDS
                             + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {

            bind(insert, draft, 1);
            insert.executeUpdate();

            try (ResultSet keys = insert.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException(
                            "Database did not return a question id");
                }

                return new Entry(keys.getInt(1), draft);
            }
        }
    }

    synchronized void update(int id, QuestionDraft draft)
            throws SQLException {

        Objects.requireNonNull(draft, "draft");

        try (Connection connection = database.openConnection();
             PreparedStatement update = connection.prepareStatement("""
                     UPDATE questions
                     SET topic = ?,
                         question_text = ?,
                         question_level = ?,
                         option_one = ?,
                         option_two = ?,
                         option_three = ?,
                         option_four = ?,
                         correct_index = ?
                     WHERE id = ?
                     """)) {

            bind(update, draft, 1);
            update.setInt(9, id);

            if (update.executeUpdate() != 1) {
                throw new IllegalArgumentException(
                        "Unknown question: " + id);
            }
        }
    }

    synchronized void delete(int id) throws SQLException {
        try (Connection connection = database.openConnection();
             PreparedStatement delete = connection.prepareStatement(
                     "DELETE FROM questions WHERE id = ?")) {

            delete.setInt(1, id);

            if (delete.executeUpdate() != 1) {
                throw new IllegalArgumentException(
                        "Unknown question: " + id);
            }
        }
    }

    private static void bind(
            PreparedStatement statement,
            QuestionDraft draft,
            int first) throws SQLException {

        statement.setString(first, draft.topic());
        statement.setString(first + 1, draft.text());
        statement.setString(first + 2, draft.level().name());

        for (int i = 0; i < 4; i++) {
            statement.setString(
                    first + 3 + i, draft.options().get(i));
        }

        statement.setInt(first + 7, draft.correctIndex());
    }

    private static Entry readEntry(ResultSet rows)
            throws SQLException {

        return new Entry(
                rows.getInt("id"),
                new QuestionDraft(
                        rows.getString("topic"),
                        rows.getString("question_text"),
                        List.of(
                                rows.getString("option_one"),
                                rows.getString("option_two"),
                                rows.getString("option_three"),
                                rows.getString("option_four")),
                        QuestionLevel.valueOf(
                                rows.getString("question_level")),
                        rows.getInt("correct_index")));
    }

    private static int correctIndex(
            QuestionRepository seed, int id) {

        for (int i = 0; i < 4; i++) {
            if (seed.isCorrect(id, i)) {
                return i;
            }
        }

        throw new IllegalArgumentException(
                "Seed question has no correct answer: " + id);
    }

    private static boolean imported(Connection connection)
            throws SQLException {

        try (PreparedStatement query = connection.prepareStatement(
                "SELECT entry_value FROM app_metadata "
                        + "WHERE entry_name = ?")) {

            query.setString(1, IMPORT_MARKER);

            try (ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static int questionCount(Connection connection)
            throws SQLException {

        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT COUNT(*) FROM questions")) {

            rows.next();
            return rows.getInt(1);
        }
    }
}
