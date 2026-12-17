package Model;

import Controller.QuestionManagementGatewayAdapter;
import View.QuestionManagementView;
import Model.QuestionManagementService.RuleViolation;
import Model.QuestionManagementService.RuleViolation.Reason;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Additional regression tests for question management business rules using an isolated real database. */
class QuestionManagementPolicyTest {
    @TempDir Path directory;
    private static String passwordHash;
    private KoalaDatabase database;
    private DatabaseQuestionRepository repository;
    private AuthenticationService authentication;
    private QuestionManagementService service;
    private QuestionManagementGatewayAdapter gateway;
    private int easyId;

    @BeforeAll
    static void prepareCredentials() {
        passwordHash = PasswordHasher.hash(password());
    }

    private static char[] password() {
        return "Only-A-Test-Policy-Password-27!".toCharArray();
    }

    @BeforeEach
    void setUp() throws Exception {
        database = new KoalaDatabase(directory.resolve("koala"),
                "Test-Policy-Database-Key-0123456789".toCharArray());
        repository = new DatabaseQuestionRepository(database);
        easyId = repository.add(valid(QuestionLevel.EASY)).id();
        repository.add(valid(QuestionLevel.MEDIUM));
        repository.add(valid(QuestionLevel.HARD));
        authentication = new AuthenticationService(username ->
                "policy-admin".equals(username) ? Optional.of(passwordHash) : Optional.empty());
        service = new QuestionManagementService(authentication, repository);
        gateway = new QuestionManagementGatewayAdapter(service);
    }

    @AfterEach
    void tearDown() {
        if (authentication != null) authentication.logout();
        if (database != null) database.close();
    }

    private void login() {
        assertTrue(authentication.authenticate("policy-admin", password()));
    }

    private static QuestionDraft valid(QuestionLevel level) {
        return new QuestionDraft("בדיקות", "שאלה תקינה", List.of("א", "ב", "ג", "ד"), level, 0);
    }

    private static QuestionDraft duplicate() {
        return new QuestionDraft("בדיקות", "שאלה עם תשובות זהות",
                List.of("תשובה", "  תשובה  ", "ג", "ד"), QuestionLevel.EASY, 0);
    }

    @Test
    void duplicateAnswersCannotBeAddedThroughService() throws Exception {
        login();
        var before = repository.findAll();
        var error = assertThrows(RuleViolation.class, () -> service.addQuestion(duplicate()));
        assertEquals(Reason.DUPLICATE_ANSWERS, error.reason());
        assertEquals(before, repository.findAll());
    }

    @Test
    void duplicateAnswersCannotBeSavedWhenEditing() throws Exception {
        login();
        var before = repository.findById(easyId).orElseThrow();
        var error = assertThrows(RuleViolation.class, () -> service.updateQuestion(easyId, duplicate()));
        assertEquals(Reason.DUPLICATE_ANSWERS, error.reason());
        assertEquals(before, repository.findById(easyId).orElseThrow());
    }

    @Test
    void existingLegacyDuplicateRemainsReadableAndCanBeCorrected() throws Exception {
        // Simulate a bank that already contained a duplicate before this policy was added.
        int legacyId = repository.add(duplicate()).id();
        login();
        assertEquals(duplicate(), service.findById(legacyId).orElseThrow().draft());
        service.updateQuestion(legacyId, valid(QuestionLevel.EASY));
        assertEquals(valid(QuestionLevel.EASY), service.findById(legacyId).orElseThrow().draft());
    }

    @Test
    void lastQuestionCannotBeDeletedAndReasonReachesGateway() throws Exception {
        login();
        var error = assertThrows(RuleViolation.class, () -> gateway.deleteQuestion(easyId));
        assertEquals(Reason.LAST_QUESTION_AT_LEVEL, error.reason());
        assertTrue(repository.findById(easyId).isPresent());
        assertEquals(3, repository.findAll().size());
    }

    @Test
    void lastQuestionCannotChangeDifficultyAndReasonReachesGateway() throws Exception {
        login();
        var original = repository.findById(easyId).orElseThrow();
        var modified = new QuestionManagementView.QuestionDraft("בדיקות", "עריכה",
                List.of("א", "ב", "ג", "ד"), QuestionLevel.HARD, 1);
        var error = assertThrows(RuleViolation.class, () -> gateway.updateQuestion(easyId, modified));
        assertEquals(Reason.LAST_QUESTION_AT_LEVEL, error.reason());
        assertEquals(original, repository.findById(easyId).orElseThrow());
    }

    @Test
    void validCaseSensitiveAnswersStillSave() throws Exception {
        login();
        var valid = new QuestionDraft("Java", "Identifiers", List.of("Value", "value", "VALUE", "other"),
                QuestionLevel.HARD, 1);
        var stored = service.addQuestion(valid);
        assertEquals(valid, repository.findById(stored.id()).orElseThrow().draft());
    }

    @Test
    void permissionIsCheckedBeforeDuplicateValidation() throws Exception {
        assertThrows(SecurityException.class, () -> service.addQuestion(duplicate()));
        assertThrows(SecurityException.class, () -> service.updateQuestion(easyId, duplicate()));
        assertEquals(3, repository.findAll().size());
    }
}
