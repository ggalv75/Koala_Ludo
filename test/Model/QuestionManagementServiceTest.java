package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestionManagementServiceTest {

    @TempDir
    Path directory;

    private static String passwordHash;

    private KoalaDatabase database;
    private DatabaseQuestionRepository repository;
    private AuthenticationService authentication;
    private QuestionManagementService service;

    private int easyId;

    @BeforeAll
    static void prepareCredentials() {
        passwordHash = PasswordHasher.hash(password());
    }

    private static char[] password() {
        return "Only-A-Test-Admin-Password-27!".toCharArray();
    }

    private static QuestionDraft draft(
            QuestionLevel level,
            String text,
            int correctIndex) {

        return new QuestionDraft(
                "בדיקות",
                text,
                List.of("א", "ב", "ג", "ד"),
                level,
                correctIndex);
    }

    @BeforeEach
    void setUp() throws Exception {
        database = new KoalaDatabase(
                directory.resolve("koala"),
                "Test-Management-Database-Key-0123456789"
                        .toCharArray());

        repository = new DatabaseQuestionRepository(database);

        easyId = repository.add(
                draft(QuestionLevel.EASY, "שאלה קלה", 0)).id();

        repository.add(
                draft(QuestionLevel.MEDIUM, "שאלה בינונית", 1));

        repository.add(
                draft(QuestionLevel.HARD, "שאלה קשה", 2));

        authentication = new AuthenticationService(username ->
                "dor-admin".equals(username)
                        ? Optional.of(passwordHash)
                        : Optional.empty());

        service = new QuestionManagementService(
                authentication, repository);
    }

    @AfterEach
    void tearDown() {
        if (authentication != null) {
            authentication.logout();
        }

        if (database != null) {
            database.close();
        }
    }

    private void login() {
        assertTrue(authentication.authenticate(
                "dor-admin", password()));
    }

    @Test
    void unauthenticatedUserCannotListQuestionsOrAnswers() {
        assertThrows(
                SecurityException.class,
                service::getAllQuestions);
    }

    @Test
    void unauthenticatedUserCannotReadOneQuestion() {
        assertThrows(
                SecurityException.class,
                () -> service.findById(easyId));
    }

    @Test
    void unauthenticatedUserCannotAddQuestion() throws Exception {
        assertThrows(
                SecurityException.class,
                () -> service.addQuestion(
                        draft(QuestionLevel.EASY, "חדשה", 0)));

        assertEquals(3, repository.findAll().size());
    }

    @Test
    void unauthenticatedUserCannotUpdateQuestion() throws Exception {
        var original = repository.findById(easyId).orElseThrow();

        assertThrows(
                SecurityException.class,
                () -> service.updateQuestion(
                        easyId,
                        draft(QuestionLevel.EASY, "עריכה", 1)));

        assertEquals(
                original,
                repository.findById(easyId).orElseThrow());
    }

    @Test
    void unauthenticatedUserCannotDeleteQuestion() throws Exception {
        assertThrows(
                SecurityException.class,
                () -> service.deleteQuestion(easyId));

        assertTrue(repository.findById(easyId).isPresent());
    }

    @Test
    void authenticatedAdministratorCanCompleteCrudWorkflow()
            throws Exception {

        login();

        assertEquals(3, service.getAllQuestions().size());

        var added = service.addQuestion(
                draft(QuestionLevel.MEDIUM, "חדשה", 0));

        assertEquals(
                added,
                service.findById(added.id()).orElseThrow());

        QuestionDraft edited =
                draft(QuestionLevel.HARD, "עודכנה", 3);

        service.updateQuestion(added.id(), edited);

        assertEquals(
                edited,
                service.findById(added.id()).orElseThrow().draft());

        service.deleteQuestion(added.id());

        assertTrue(service.findById(added.id()).isEmpty());
        assertEquals(3, service.getAllQuestions().size());
    }

    @Test
    void logoutBlocksEveryManagementOperation() {
        login();
        authentication.logout();

        assertAll(
                () -> assertThrows(
                        SecurityException.class,
                        service::getAllQuestions),

                () -> assertThrows(
                        SecurityException.class,
                        () -> service.findById(easyId)),

                () -> assertThrows(
                        SecurityException.class,
                        () -> service.addQuestion(
                                draft(QuestionLevel.EASY, "חדשה", 0))),

                () -> assertThrows(
                        SecurityException.class,
                        () -> service.updateQuestion(
                                easyId,
                                draft(QuestionLevel.EASY, "עריכה", 0))),

                () -> assertThrows(
                        SecurityException.class,
                        () -> service.deleteQuestion(easyId))
        );
    }

    @Test
    void failedReauthenticationRevokesManagementAccess() {
        login();

        assertFalse(authentication.authenticate(
                "dor-admin", "wrong".toCharArray()));

        assertThrows(
                SecurityException.class,
                service::getAllQuestions);

        assertThrows(
                SecurityException.class,
                () -> service.deleteQuestion(easyId));
    }

    @Test
    void checksAuthorizationBeforeProcessingInvalidInput() {
        assertThrows(
                SecurityException.class,
                () -> service.addQuestion(null));

        assertThrows(
                SecurityException.class,
                () -> service.updateQuestion(-1, null));

        assertThrows(
                SecurityException.class,
                () -> service.deleteQuestion(-1));
    }

    @Test
    void returnedListCannotBeModified() throws Exception {
        login();

        var result = service.getAllQuestions();

        assertThrows(
                UnsupportedOperationException.class,
                result::clear);

        assertEquals(3, service.getAllQuestions().size());
    }

    @Test
    void cannotDeleteLastQuestionAtADifficulty() throws Exception {
        login();

        assertThrows(
                IllegalStateException.class,
                () -> service.deleteQuestion(easyId));

        assertTrue(service.findById(easyId).isPresent());
    }

    @Test
    void cannotMoveLastQuestionToAnotherDifficulty()
            throws Exception {

        login();

        var original = service.findById(easyId).orElseThrow();

        assertThrows(
                IllegalStateException.class,
                () -> service.updateQuestion(
                        easyId,
                        draft(QuestionLevel.HARD, "מעבר רמה", 0)));

        assertEquals(
                original,
                service.findById(easyId).orElseThrow());
    }

    @Test
    void canDeleteWhenAnotherQuestionOfTheSameDifficultyRemains()
            throws Exception {

        login();

        var another = service.addQuestion(
                draft(QuestionLevel.EASY, "עוד שאלה קלה", 1));

        service.deleteQuestion(easyId);

        assertTrue(service.findById(easyId).isEmpty());

        assertEquals(
                another,
                service.findById(another.id()).orElseThrow());
    }

    @Test
    void canChangeDifficultyWhenAnotherQuestionRemains()
            throws Exception {

        login();

        service.addQuestion(
                draft(QuestionLevel.EASY, "עוד שאלה קלה", 1));

        service.updateQuestion(
                easyId,
                draft(QuestionLevel.HARD, "מעבר רמה", 2));

        assertEquals(
                QuestionLevel.HARD,
                service.findById(easyId).orElseThrow().draft().level());
    }

    @Test
    void checksAuthorizationBeforeAttemptingDatabaseAccess() {
        database.close();

        assertThrows(
                SecurityException.class,
                service::getAllQuestions);
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(
                NullPointerException.class,
                () -> new QuestionManagementService(
                        null, repository));

        assertThrows(
                NullPointerException.class,
                () -> new QuestionManagementService(
                        authentication, null));
    }
}