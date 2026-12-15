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
    private static final String SEED_FINGERPRINT = "questions-seed-fingerprint-v2";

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
                    rememberSource(connection, question.id(), sourceHash(draftOf(seed, question)));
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
     * last received. The v2 key forces one pass even if the old importer already saw this file.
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
     * Adds new source ids and refreshes only mapped, unchanged originals.
     * Missing rows are tombstones. A source id need not equal the local id.
     * The method still returns only the number of insertions.
     * If the resulting bank lacks a difficulty, roll back the whole revision
     * and return zero. Keep the old fingerprint so a later launch can retry.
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
                        QuestionDraft incoming = draftOf(seed, question);
                        String hash = sourceHash(incoming);
                        if (applied.contains(question.id())) {
                            refreshOriginal(connection, question.id(), incoming, hash);
                            continue;
                        }

                        bind(insert, incoming, 1);
                        insert.executeUpdate();

                        try (ResultSet keys = insert.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException(
                                        "Database did not return a question id");
                            }

                            recordSeed(connection,
                                    question.id(), keys.getInt(1));
                            rememberSource(connection, question.id(), hash);
                        }

                        added++;
                    }
                }

                // Check the final state, including any new replacement questions.
                // A separate connection would only see the old committed bank.
                if (!hasEveryDifficulty(connection)) {
                    connection.rollback();
                    return 0;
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

    private static boolean hasEveryDifficulty(Connection connection) throws SQLException {
        var missing = java.util.EnumSet.allOf(QuestionLevel.class);
        try (Statement statement = connection.createStatement();
             ResultSet levels = statement.executeQuery(
                     "SELECT DISTINCT question_level FROM questions")) {
            while (levels.next()) {
                missing.remove(QuestionLevel.valueOf(levels.getString(1)));
            }
        }
        return missing.isEmpty();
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

    private static QuestionDraft draftOf(QuestionRepository bank, Question q) {
        return new QuestionDraft(q.topic(), q.text(), q.options(), q.level(), correctIndex(bank, q.id()));
    }

    // Length-prefixed UTF-8 avoids delimiter collisions in multiline questions.
    private static String sourceHash(QuestionDraft draft) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            List<String> values = new ArrayList<>(List.of(draft.topic(), draft.text(), draft.level().name()));
            values.addAll(draft.options());
            values.add(Integer.toString(draft.correctIndex()));
            for (String value : values) {
                byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rememberSource(Connection c, int sourceId, String hash) throws SQLException {
        try (PreparedStatement statement = c.prepareStatement(
                "UPDATE seed_questions SET source_hash=? WHERE seed_id=?")) {
            statement.setString(1, hash);
            statement.setInt(2, sourceId);
            statement.executeUpdate();
        }
    }

    private static void refreshOriginal(Connection c, int sourceId, QuestionDraft next,
                                        String nextHash) throws SQLException {
        // An inner join skips deleted rows and local additions.
        try (PreparedStatement query = c.prepareStatement("""
                SELECT q.*, s.source_hash FROM seed_questions s
                JOIN questions q ON q.id=s.question_id
                WHERE s.seed_id=? AND s.admin_edited=FALSE FOR UPDATE
                """)) {
            query.setInt(1, sourceId);
            try (ResultSet rows = query.executeQuery()) {
                if (!rows.next()) return;
                Entry local = readEntry(rows);
                String actual = sourceHash(local.draft());
                String previous = rows.getString("source_hash");
                if (previous == null) {
                    if (!LegacySeed.matches(sourceId, actual)) {
                        markEdited(c, local.id());
                        return;
                    }
                } else if (!previous.equals(actual)) {
                    markEdited(c, local.id());
                    return;
                }
                if (!actual.equals(nextHash)) writeQuestion(c, local.id(), next);
                if (!nextHash.equals(previous)) rememberSource(c, sourceId, nextHash);
            }
        }
    }

    private static void markEdited(Connection c, int id) throws SQLException {
        try (PreparedStatement change = c.prepareStatement(
                "UPDATE seed_questions SET admin_edited=TRUE WHERE question_id=?")) {
            change.setInt(1, id);
            change.executeUpdate();
        }
    }

    synchronized void update(int id, QuestionDraft draft) throws SQLException {
        Objects.requireNonNull(draft, "draft");
        try (Connection c = database.openConnection()) {
            c.setAutoCommit(false);
            try {
                writeQuestion(c, id, draft);
                markEdited(c, id);
                c.commit();
            } catch (SQLException | RuntimeException error) {
                try { c.rollback(); } catch (SQLException failure) { error.addSuppressed(failure); }
                throw error;
            }
        }
    }

    private static void writeQuestion(Connection connection, int id, QuestionDraft draft)
            throws SQLException {
        try (PreparedStatement update = connection.prepareStatement("""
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
