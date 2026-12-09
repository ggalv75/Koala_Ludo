package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseQuestionRepositoryTest {

    @TempDir
    Path directory;

    private static QuestionRepository seed;

    private KoalaDatabase database;
    private DatabaseQuestionRepository repository;

    @BeforeAll
    static void loadSeed() throws Exception {
        seed = QuestionRepository.fromResources(new Random(1));
    }

    private static char[] testKey() {
        return "Test-Question-Database-Key-0123456789".toCharArray();
    }

    @BeforeEach
    void setUp() throws Exception {
        database = new KoalaDatabase(
                directory.resolve("koala"), testKey());

        repository = new DatabaseQuestionRepository(database);
    }

    @AfterEach
    void closeDatabase() {
        if (database != null) {
            database.close();
        }
    }

    private static QuestionDraft draft(
            String text, int correctIndex) {

        return new QuestionDraft(
                "בדיקות",
                text,
                List.of("א", "ב", "ג", "ד"),
                QuestionLevel.MEDIUM,
                correctIndex);
    }

    @Test
    void importsEveryQuestionWithItsOriginalIdAndAnswer()
            throws Exception {

        assertEquals(seed.size(), repository.importOnce(seed));
        assertEquals(seed.size(), repository.findAll().size());

        for (Question question : seed.findAll()) {
            var stored = repository.findById(
                    question.id()).orElseThrow();

            assertEquals(question, stored.publicQuestion());

            assertTrue(seed.isCorrect(
                    question.id(), stored.draft().correctIndex()));
        }
    }

    @Test
    void importingAgainDoesNotOverwriteEditsOrRestoreDeletedQuestions()
            throws Exception {

        repository.importOnce(seed);

        int editedId = seed.findAll().get(0).id();
        int deletedId = seed.findAll().get(1).id();

        QuestionDraft changed = draft("שאלה שנערכה", 2);

        repository.update(editedId, changed);
        repository.delete(deletedId);

        assertEquals(0, repository.importOnce(seed));

        assertEquals(
                changed,
                repository.findById(editedId).orElseThrow().draft());

        assertTrue(repository.findById(deletedId).isEmpty());
        assertEquals(seed.size() - 1, repository.findAll().size());
    }

    @Test
    void newQuestionGetsAnIdBeyondImportedIds() throws Exception {
        repository.importOnce(seed);

        int maximum = seed.findAll().stream()
                .mapToInt(Question::id)
                .max()
                .orElseThrow();

        var added = repository.add(draft("שאלה חדשה", 1));

        assertTrue(added.id() > maximum);

        assertEquals(
                added,
                repository.findById(added.id()).orElseThrow());

        assertEquals(seed.size() + 1, repository.findAll().size());
    }

    @Test
    void addedQuestionsRemainAfterReopeningDatabase()
            throws Exception {

        var added = repository.add(draft("שאלה שנשמרת", 3));

        database.close();

        database = new KoalaDatabase(
                directory.resolve("koala"), testKey());

        repository = new DatabaseQuestionRepository(database);

        assertEquals(
                added,
                repository.findById(added.id()).orElseThrow());
    }

    @Test
    void updatesAllFieldsIncludingCorrectAnswer() throws Exception {
        var original = repository.add(draft("לפני עריכה", 0));

        QuestionDraft changed = new QuestionDraft(
                "ארכיטקטורה",
                "אחרי עריכה",
                List.of("ראשונה", "שנייה", "שלישית", "רביעית"),
                QuestionLevel.HARD,
                3);

        repository.update(original.id(), changed);

        assertEquals(
                changed,
                repository.findById(original.id())
                        .orElseThrow().draft());

        assertEquals(1, repository.findAll().size());
    }

    @Test
    void deletesOnlyTheSelectedQuestion() throws Exception {
        var first = repository.add(draft("ראשונה", 0));
        var second = repository.add(draft("שנייה", 1));

        repository.delete(first.id());

        assertTrue(repository.findById(first.id()).isEmpty());
        assertEquals(List.of(second), repository.findAll());
    }

    @Test
    void storesQuotesAndSqlLookingTextAsData() throws Exception {
        String text =
                "מהי משמעות 'בדיקה'? '; DROP TABLE questions; --";

        var added = repository.add(draft(text, 2));

        assertEquals(
                text,
                repository.findById(added.id())
                        .orElseThrow().draft().text());

        assertEquals(1, repository.findAll().size());
    }

    @Test
    void invalidQuestionDataIsRejectedBeforeWriting()
            throws Exception {

        assertAll(
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> repository.add(draft("   ", 0))),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> repository.add(draft("בדיקה", 4))),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> repository.add(new QuestionDraft(
                                "בדיקות",
                                "בדיקה",
                                List.of("א", "ב"),
                                QuestionLevel.EASY,
                                0))),

                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> repository.add(new QuestionDraft(
                                "x".repeat(256),
                                "בדיקה",
                                List.of("א", "ב", "ג", "ד"),
                                QuestionLevel.EASY,
                                0)))
        );

        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void updatingUnknownQuestionDoesNotCreateOne()
            throws Exception {

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.update(
                        999, draft("לא קיימת", 0)));

        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void deletingUnknownQuestionDoesNotAffectExistingQuestions()
            throws Exception {

        var original = repository.add(draft("קיימת", 0));

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.delete(999));

        assertEquals(List.of(original), repository.findAll());
    }

    @Test
    void refusesImportIntoNonemptyUnmarkedDatabase()
            throws Exception {

        var original = repository.add(draft("נתונים קיימים", 0));

        assertThrows(
                SQLException.class,
                () -> repository.importOnce(seed));

        assertEquals(List.of(original), repository.findAll());
    }

    @Test
    void failedImportRollsBackQuestionsAndAllowsAValidRetry()
            throws Exception {

        List<String> entries = new ArrayList<>();

        for (int id = 1; id <= 30; id++) {
            String topic = id == 2
                    ? "x".repeat(256)
                    : "Testing";

            entries.add(
                    "{\"id\":" + id
                            + ",\"topic\":\"" + topic
                            + "\",\"text\":\"Question " + id
                            + "\",\"level\":\""
                            + QuestionLevel.values()[(id - 1) % 3].name()
                            + "\",\"options\":[\"A\",\"B\",\"C\",\"D\"],"
                            + "\"correctOptionIndex\":0}");
        }

        Path invalidSeedFile =
                directory.resolve("invalid-seed.json");

        Files.writeString(
                invalidSeedFile,
                "{\"questions\":["
                        + String.join(",", entries)
                        + "]}");

        QuestionRepository invalidSeed =
                QuestionRepository.fromFile(
                        invalidSeedFile, new Random(1));

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.importOnce(invalidSeed));

        assertTrue(repository.findAll().isEmpty());

        assertEquals(seed.size(), repository.importOnce(seed));
        assertEquals(seed.size(), repository.findAll().size());
    }
}