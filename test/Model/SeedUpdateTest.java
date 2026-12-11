package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Omer's review on PR 30: a larger bundled bank must reach existing databases without overwriting them. */
class SeedUpdateTest {

    @TempDir
    Path directory;

    private KoalaDatabase database;
    private DatabaseQuestionRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        database = new KoalaDatabase(directory.resolve("koala"),
                "Test-Question-Database-Key-0123456789".toCharArray());
        repository = new DatabaseQuestionRepository(database);
    }

    @AfterEach
    void closeDatabase() {
        if (database != null) database.close();
    }

    /** A plaintext bank with ids 1..count, levels in turn, answer index id % 4. */
    private QuestionRepository bank(int count) throws Exception {
        StringBuilder json = new StringBuilder("{\"questions\": [");
        QuestionLevel[] levels = QuestionLevel.values();
        for (int id = 1; id <= count; id++) {
            if (id > 1) json.append(',');
            json.append("{\"id\": ").append(id)
                    .append(", \"topic\": \"t\", \"text\": \"seed ").append(id)
                    .append("\", \"options\": [\"a\", \"b\", \"c\", \"d\"], \"level\": \"")
                    .append(levels[id % levels.length].name())
                    .append("\", \"correctOptionIndex\": ").append(id % 4).append('}');
        }
        Path file = directory.resolve("bank-" + count + ".json");
        Files.writeString(file, json.append("]}"), StandardCharsets.UTF_8);
        return QuestionRepository.fromFile(file, new Random(0));
    }

    private static QuestionDraft adminDraft(String text) {
        return new QuestionDraft("admin", text, List.of("a", "b", "c", "d"), QuestionLevel.EASY, 1);
    }

    private List<String> texts() throws Exception {
        return repository.findAll().stream().map(entry -> entry.draft().text()).toList();
    }

    @Test
    void largerBankAddsOnlyTheNewQuestions() throws Exception {
        repository.importOnce(bank(36));
        repository.applySeedUpdates(bank(36), "v1");

        assertEquals(4, repository.applySeedUpdates(bank(40), "v2"));
        assertEquals(40, repository.findAll().size());
        assertTrue(texts().contains("seed 40"));
        assertEquals(0, repository.applySeedUpdates(bank(40), "v2"));
    }

    @Test
    void administratorChangesSurviveTheUpdate() throws Exception {
        repository.importOnce(bank(36));
        repository.update(5, adminDraft("edited by admin"));
        repository.delete(7);
        DatabaseQuestionRepository.Entry added = repository.add(adminDraft("added by admin"));
        assertEquals(37, added.id());

        assertEquals(4, repository.applySeedUpdates(bank(40), "v2"));

        List<String> texts = texts();
        assertTrue(texts.contains("edited by admin"));
        assertFalse(texts.contains("seed 5"));
        assertFalse(texts.contains("seed 7"), "a deleted seed question must not come back");
        assertEquals("added by admin", repository.findById(37).orElseThrow().draft().text());
        assertEquals(36 - 1 + 1 + 4, texts.size());
        DatabaseQuestionRepository.Entry seed37 = repository.findAll().stream()
                .filter(entry -> entry.draft().text().equals("seed 37")).findFirst().orElseThrow();
        assertEquals(37 % 4, seed37.draft().correctIndex());
    }

    @Test
    void databasesFromBeforeTheMappingTableAreBackfilled() throws Exception {
        repository.importOnce(bank(36));
        repository.delete(3);
        try (Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM seed_questions");
        }

        assertEquals(4, repository.applySeedUpdates(bank(40), "v2"));
        assertFalse(texts().contains("seed 3"));
        assertEquals(39, repository.findAll().size());
    }

    @Test
    void fingerprintTellsWhetherTheSeedChanged() throws Exception {
        repository.importOnce(bank(36));
        assertTrue(repository.seedUpdateNeeded("v1"));
        repository.applySeedUpdates(bank(36), "v1");
        assertFalse(repository.seedUpdateNeeded("v1"));
        assertTrue(repository.seedUpdateNeeded("v2"));
    }

    @Test
    void firstAdministratorNeedsTheOneTimeCode() throws Exception {
        database.close();
        database = null;
        try (ApplicationData data = ApplicationData.open(directory.resolve("app"), bank(36))) {
            Path codeFile = data.setupCodeFile();
            assertTrue(Files.isRegularFile(codeFile));
            char[] password = "Only-A-Test-Admin-Password-27!".toCharArray();

            assertThrows(IllegalArgumentException.class, () -> data.initializeFirstAdministrator(
                    "admin", password.clone(), "wrong-code".toCharArray()));
            assertTrue(data.administrators().needsInitialSetup());

            char[] code = (" " + Files.readAllLines(codeFile).get(1) + "\n").toCharArray();
            data.initializeFirstAdministrator("admin", password.clone(), code);

            assertFalse(data.administrators().needsInitialSetup());
            assertFalse(Files.exists(codeFile), "the one-time code is removed after setup");
            assertTrue(data.authentication().authenticate("admin", password.clone()));
        }
    }
}
