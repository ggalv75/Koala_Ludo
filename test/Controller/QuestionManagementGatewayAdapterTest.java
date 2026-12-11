package Controller;

import static org.junit.jupiter.api.Assertions.*;
import Model.*;
import View.QuestionDialog.QuestionManagementView;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestionManagementGatewayAdapterTest {
    @TempDir Path directory;
    private static QuestionRepository seed;
    private ApplicationData data;
    private QuestionManagementGatewayAdapter adapter;

    @BeforeAll static void loadSeed() throws Exception { seed = QuestionRepository.fromResources(); }
    private static char[] password() { return "Only-A-Test-Admin-Password-27!".toCharArray(); }

    @BeforeEach void setUp() throws Exception {
        data = ApplicationData.open(directory, seed);
        data.administrators().initializeFirstAdministrator("dor-admin", password());
        adapter = new QuestionManagementGatewayAdapter(data.questionManagement());
    }

    @AfterEach void tearDown() { if (data != null) data.close(); }
    private void login() { assertTrue(data.authentication().authenticate("dor-admin", password())); }
    private static QuestionManagementView.QuestionDraft draft(String text, int correct) {
        return new QuestionManagementView.QuestionDraft("בדיקות", text,
                List.of("א", "ב", "ג", "ד"), QuestionLevel.EASY, correct);
    }

    @Test void rejectsMissingService() {
        assertThrows(NullPointerException.class, () -> new QuestionManagementGatewayAdapter(null));
    }

    @Test void mapsAdministrativeQuestionFieldsAndReturnsImmutableData() throws Exception {
        login();
        var rows = adapter.getAllQuestions();
        assertEquals(seed.size(), rows.size());
        var first = rows.get(0);
        Question original = seed.findById(first.id()).orElseThrow();
        assertEquals(original.topic(), first.draft().topic());
        assertEquals(original.text(), first.draft().text());
        assertEquals(original.options(), first.draft().options());
        assertEquals(original.level(), first.draft().level());
        assertTrue(seed.isCorrect(first.id(), first.draft().correctIndex()));
        assertThrows(UnsupportedOperationException.class, rows::clear);
        assertThrows(UnsupportedOperationException.class, () -> first.draft().options().clear());
    }

    @Test void delegatesAddUpdateAndDeleteToTheAuthorizedService() throws Exception {
        login();
        adapter.addQuestion(draft("נוספה דרך המסך", 1));
        var added = adapter.getAllQuestions().stream()
                .filter(row -> row.draft().text().equals("נוספה דרך המסך")).findFirst().orElseThrow();
        assertEquals(1, added.draft().correctIndex());
        adapter.updateQuestion(added.id(), draft("נערכה דרך המסך", 3));
        var updated = data.questionManagement().findById(added.id()).orElseThrow();
        assertEquals("נערכה דרך המסך", updated.draft().text());
        assertEquals(3, updated.draft().correctIndex());
        adapter.deleteQuestion(added.id());
        assertTrue(data.questionManagement().findById(added.id()).isEmpty());
    }

    @Test void deniesEveryOperationBeforeLogin() {
        int id = seed.findAll().get(0).id();
        assertAll(
                () -> assertThrows(SecurityException.class, adapter::getAllQuestions),
                () -> assertThrows(SecurityException.class, () -> adapter.addQuestion(draft("חדשה", 0))),
                () -> assertThrows(SecurityException.class, () -> adapter.updateQuestion(id, draft("עריכה", 0))),
                () -> assertThrows(SecurityException.class, () -> adapter.deleteQuestion(id)));
    }

    @Test void retainedAdapterCannotBeUsedAfterLogout() {
        login();
        data.authentication().logout();
        assertThrows(SecurityException.class, adapter::getAllQuestions);
        assertThrows(SecurityException.class, () -> adapter.addQuestion(draft("חדשה", 0)));
    }

    @Test void modelRejectsInvalidFormDataBeforeWriting() throws Exception {
        login();
        assertThrows(IllegalArgumentException.class, () -> adapter.addQuestion(
                new QuestionManagementView.QuestionDraft("בדיקות", "שאלה",
                        List.of("א", "ב"), QuestionLevel.EASY, 0)));
        assertEquals(seed.size(), adapter.getAllQuestions().size());
    }
}
