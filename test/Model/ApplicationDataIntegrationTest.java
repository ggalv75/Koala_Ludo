package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApplicationDataIntegrationTest {

    @TempDir
    Path directory;

    private static QuestionRepository seed;

    @BeforeAll
    static void loadSeed() throws Exception {
        seed = QuestionRepository.fromResources(new Random(1));
    }

    private static char[] password() {
        return "Only-A-Test-Admin-Password-27!".toCharArray();
    }

    private static void configureAndLogin(ApplicationData data)
            throws Exception {
        data.administrators().initializeFirstAdministrator(
                "dor-admin", password());

        assertTrue(data.authentication().authenticate(
                "dor-admin", password()));
    }

    private static QuestionDraft draft(
            Question question, String text, int correctIndex) {
        return new QuestionDraft(
                question.topic(),
                text,
                question.options(),
                question.level(),
                correctIndex);
    }

    @Test
    void opensAndInitializesPersistentDataWithoutLoggingIn()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertEquals(
                    directory.toAbsolutePath().normalize(),
                    data.directory());

            assertEquals(seed.size(), data.loadQuestionBank().size());
            assertTrue(data.administrators().needsInitialSetup());
            assertFalse(data.authentication().isAuthenticated());

            assertThrows(
                    SecurityException.class,
                    () -> data.questionManagement().getAllQuestions());

            assertTrue(Files.isRegularFile(
                    directory.resolve("data/koala.mv.db")));

            assertTrue(Files.isRegularFile(
                    directory.resolve("keys/koala-db.key")));
        }
    }

    @Test
    void administratorAndEditedQuestionsSurviveReopening()
            throws Exception {
        Question question = seed.findAll().get(0);
        QuestionDraft changed = draft(
                question, "שאלה שנערכה ונשמרה", 3);

        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            configureAndLogin(data);
            data.questionManagement().updateQuestion(
                    question.id(), changed);
        }

        try (ApplicationData reopened =
                     ApplicationData.open(directory, seed)) {
            assertFalse(reopened.administrators().needsInitialSetup());
            assertFalse(reopened.authentication().isAuthenticated());

            assertTrue(reopened.authentication().authenticate(
                    "dor-admin", password()));

            assertEquals(
                    changed,
                    reopened.questionManagement()
                            .findById(question.id())
                            .orElseThrow()
                            .draft());
        }
    }

    @Test
    void oldGameSnapshotKeepsItsQuestionAndAnswerAfterAnEdit()
            throws Exception {
        Question question = seed.findAll().get(0);

        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            configureAndLogin(data);

            QuestionRepository oldGame = data.loadQuestionBank();

            int originalIndex = data.questionManagement()
                    .findById(question.id())
                    .orElseThrow()
                    .draft()
                    .correctIndex();

            int newIndex = (originalIndex + 1) % 4;

            data.questionManagement().updateQuestion(
                    question.id(),
                    draft(question, "שאלה מעודכנת למשחק הבא", newIndex));

            QuestionRepository nextGame = data.loadQuestionBank();

            assertEquals(
                    question,
                    oldGame.findById(question.id()).orElseThrow());

            assertTrue(oldGame.isCorrect(question.id(), originalIndex));
            assertFalse(oldGame.isCorrect(question.id(), newIndex));

            assertEquals(
                    "שאלה מעודכנת למשחק הבא",
                    nextGame.findById(question.id())
                            .orElseThrow()
                            .text());

            assertTrue(nextGame.isCorrect(question.id(), newIndex));
        }
    }

    @Test
    void deletedQuestionRemainsOnlyInAnAlreadyLoadedGame()
            throws Exception {
        Question question = seed.findAll().get(0);

        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            configureAndLogin(data);

            QuestionRepository oldGame = data.loadQuestionBank();

            data.questionManagement().deleteQuestion(question.id());

            assertTrue(oldGame.findById(question.id()).isPresent());
            assertTrue(
                    data.loadQuestionBank()
                            .findById(question.id())
                            .isEmpty());
        }
    }

    @Test
    void reopeningDoesNotRestoreDeletedQuestionsOrRemoveAddedQuestions()
            throws Exception {
        int deletedId = seed.findAll().get(0).id();
        int addedId;

        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            configureAndLogin(data);

            data.questionManagement().deleteQuestion(deletedId);

            addedId = data.questionManagement().addQuestion(
                    new QuestionDraft(
                            "בדיקות",
                            "שאלה חדשה",
                            List.of("א", "ב", "ג", "ד"),
                            QuestionLevel.HARD,
                            2))
                    .id();
        }

        try (ApplicationData reopened =
                     ApplicationData.open(directory, seed)) {
            QuestionRepository bank = reopened.loadQuestionBank();

            assertTrue(bank.findById(deletedId).isEmpty());

            assertEquals(
                    "שאלה חדשה",
                    bank.findById(addedId).orElseThrow().text());

            assertEquals(seed.size(), bank.size());
        }
    }

    @Test
    void closingRevokesSessionAndBlocksFurtherApplicationDataAccess()
            throws Exception {
        ApplicationData data = ApplicationData.open(directory, seed);
        configureAndLogin(data);

        AuthenticationService authentication = data.authentication();
        QuestionManagementService management = data.questionManagement();

        data.close();

        assertFalse(authentication.isAuthenticated());

        assertThrows(
                SecurityException.class,
                management::getAllQuestions);

        assertThrows(
                IllegalStateException.class,
                data::authentication);

        assertThrows(
                IllegalStateException.class,
                data::loadQuestionBank);

        assertDoesNotThrow(data::close);
    }

    @Test
    void reloadingKeyDoesNotChangeItAcrossApplicationLaunches()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertNotNull(data);
        }

        Path keyFile = directory.resolve("keys/koala-db.key");
        byte[] original = Files.readAllBytes(keyFile);

        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertArrayEquals(original, Files.readAllBytes(keyFile));
        } finally {
            Arrays.fill(original, (byte) 0);
        }
    }

    @Test
    void missingKeyForExistingDatabaseStopsOpeningWithoutCreatingAnother()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertNotNull(data);
        }

        Path keyFile = directory.resolve("keys/koala-db.key");
        Files.delete(keyFile);

        assertThrows(
                IOException.class,
                () -> ApplicationData.open(directory, seed));

        assertFalse(Files.exists(keyFile));

        assertTrue(Files.isRegularFile(
                directory.resolve("data/koala.mv.db")));
    }

    @Test
    void corruptKeyIsNotSilentlyReplacedDuringOpening()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertNotNull(data);
        }

        Path keyFile = directory.resolve("keys/koala-db.key");
        Files.writeString(keyFile, "damaged-key");

        assertThrows(
                IOException.class,
                () -> ApplicationData.open(directory, seed));

        assertEquals("damaged-key", Files.readString(keyFile));
    }

    @Test
    void missingQuestionDifficultyDoesNotFallBackToTheOriginalJson()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory, seed)) {
            assertNotNull(data);
        }

        char[] key = DatabaseKeyStore.loadOrCreate(
                directory.resolve("data/koala"),
                directory.resolve("keys/koala-db.key"));

        try (KoalaDatabase database = new KoalaDatabase(
                     directory.resolve("data/koala"), key);
             Connection connection = database.openConnection();
             Statement statement = connection.createStatement()) {

            statement.executeUpdate(
                    "DELETE FROM questions WHERE question_level = 'HARD'");
        } finally {
            Arrays.fill(key, '\0');
        }

        assertThrows(
                IOException.class,
                () -> ApplicationData.open(directory, seed));
    }

    @Test
    void initializedDatabaseReopensWithoutTheReleaseSeedKey()
            throws Exception {
        try (ApplicationData data = ApplicationData.open(directory)) {
            configureAndLogin(data);
        }

        String previous = System.getProperty(
                QuestionSeedCipher.KEY_FILE_PROPERTY);

        try {
            System.setProperty(
                    QuestionSeedCipher.KEY_FILE_PROPERTY,
                    directory.resolve("missing-seed.key").toString());

            try (ApplicationData reopened =
                         ApplicationData.open(directory)) {
                assertEquals(
                        seed.size(),
                        reopened.loadQuestionBank().size());

                assertTrue(reopened.authentication().authenticate(
                        "dor-admin", password()));
            }
        } finally {
            restoreSeedKeyProperty(previous);
        }
    }

    @Test
    void missingFirstRunSeedKeyAllowsRetryWithoutReplacingTheInstallationKey()
            throws Exception {
        String previous = System.getProperty(
                QuestionSeedCipher.KEY_FILE_PROPERTY);

        try {
            System.setProperty(
                    QuestionSeedCipher.KEY_FILE_PROPERTY,
                    directory.resolve("missing-seed.key").toString());

            assertThrows(
                    QuestionSeedCipher.MissingSeedKeyException.class,
                    () -> ApplicationData.open(directory));
        } finally {
            restoreSeedKeyProperty(previous);
        }

        Path localKey = directory.resolve("keys/koala-db.key");
        byte[] beforeRetry = Files.readAllBytes(localKey);

        try (ApplicationData data = ApplicationData.open(directory)) {
            assertEquals(seed.size(), data.loadQuestionBank().size());

            assertArrayEquals(
                    beforeRetry,
                    Files.readAllBytes(localKey));
        }
    }

    private static void restoreSeedKeyProperty(String previous) {
        if (previous == null) {
            System.clearProperty(QuestionSeedCipher.KEY_FILE_PROPERTY);
        } else {
            System.setProperty(
                    QuestionSeedCipher.KEY_FILE_PROPERTY, previous);
        }
    }
}