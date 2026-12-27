package View;

import Model.QuestionLevel;
import Model.QuestionManagementService.RuleViolation;
import View.QuestionManagementView;
import View.QuestionManagementView.AdminQuestion;
import View.QuestionManagementView.QuestionDraft;
import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit tests of the administrator question-management View (FR-55–FR-59). */
class QuestionManagementViewTest {

    private static final QuestionDraft FIRST = new QuestionDraft(
            "בדיקות", "מהי בדיקת יחידה?", List.of("א", "ב", "ג", "ד"),
            QuestionLevel.EASY, 1);
    private static final QuestionDraft SECOND = new QuestionDraft(
            "תכנון", "מהי תבנית עיצוב?", List.of("א1", "ב1", "ג1", "ד1"),
            QuestionLevel.MEDIUM, 2);
    private static final QuestionDraft NEW = new QuestionDraft(
            "תחזוקה", "מהי תחזוקה מתקנת?", List.of("תיקון", "הרחבה", "תיעוד", "הקמה"),
            QuestionLevel.HARD, 0);

    private QuestionManagementView view;
    private InMemoryGateway gateway;
    private boolean confirmDelete;
    private int confirmationCalls;

    /** Create a fresh View and isolated data for every test on the Swing EDT. */
    @BeforeEach
    void setUp() throws Exception {
        onEdt(() -> {
            gateway = new InMemoryGateway();
            confirmDelete = true;
            confirmationCalls = 0;
            view = new QuestionManagementView(gateway, () -> { }, () -> {
                confirmationCalls++;
                return confirmDelete;
            });
        });
    }

    @Test
    @DisplayName("UT-D-01: load the existing question list")
    void loadsQuestionsIntoReadOnlyTable() throws Exception {
        onEdt(() -> {
            assertEquals(2, table().getRowCount());
            assertEquals(5, table().getColumnCount());
            assertEquals(10, table().getValueAt(0, 0));
            assertEquals(FIRST.topic(), table().getValueAt(0, 1));
            assertEquals(FIRST.text(), table().getValueAt(0, 2));
            assertEquals("קלה", table().getValueAt(0, 3));
            assertEquals(FIRST.options().get(1), table().getValueAt(0, 4));
            assertFalse(table().isCellEditable(0, 2));
            assertMessage("נטענו 2 שאלות.", false);
        });
    }

    @Test
    @DisplayName("UT-D-02: show the selected question details")
    void displaysSelectedQuestionDetails() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            assertForm(SECOND);
            assertFalse(field("question").isEditable());
            assertFalse(button("שמירה").isEnabled());
            assertTrue(button("עריכה").isEnabled());
            assertTrue(button("מחיקה").isEnabled());
        });
    }

    @Test
    void longAnswersWrapAndRemainReadableInTheBundledBank() throws Exception {
        var bank = Model.QuestionRepository.fromResources(new java.util.Random(1));
        onEdt(() -> {
            gateway.rows.clear();
            for (var question : bank.findAll()) {
                gateway.rows.add(new AdminQuestion(question.id(), new QuestionDraft(
                        question.topic(), question.text(), question.options(), question.level(), 0)));
            }
            for (int[] dimensions : new int[][] {{1204, 801}, {984, 681}}) {
                view = new QuestionManagementView(gateway, () -> {});
                view.setSize(dimensions[0], dimensions[1]);
                view.applyComponentOrientation(java.awt.ComponentOrientation.RIGHT_TO_LEFT);
                layoutTree(view);
                layoutTree(view);
                assertEquals(bank.findAll().size(), table().getRowCount());
                for (int row = 0; row < table().getRowCount(); row++) {
                    table().setRowSelectionInterval(row, row);
                    layoutTree(view);
                    layoutTree(view);
                    int id = ((Number) table().getValueAt(row, 0)).intValue();
                    var original = bank.findById(id).orElseThrow();
                    for (int option = 0; option < 4; option++) {
                        var field = named(javax.swing.JTextArea.class, "option" + option);
                        assertEquals(original.options().get(option), field.getText());
                        assertTrue(field.getLineWrap());
                        assertTrue(field.getWrapStyleWord());
                        assertNull(field.getToolTipText());
                        var viewport = (javax.swing.JViewport) field.getParent();
                        assertTrue(viewport.getExtentSize().height >= field.getPreferredSize().height,
                                "Question " + id + ", answer " + (option + 1) + " does not fit");
                    }
                }
            }
        });
    }

    @Test
    void editingWrappedAnswerPreservesFullText() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(0, 0);
            click("עריכה");
            String answer = "תשובה ארוכה במיוחד שנפרסת על פני מספר שורות בתצוגה מבלי לשנות את הטקסט שנשמר במאגר השאלות.";
            field("option0").setText(answer);
            click("שמירה");
            assertEquals(answer, gateway.find(10).draft().options().get(0));
            assertEquals(answer, field("option0").getText());
            assertEquals(FIRST.options().subList(1, 4), gateway.find(10).draft().options().subList(1, 4));
        });
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) layoutTree(nested);
        }
    }

    @Test
    @DisplayName("UT-D-03: enter add mode")
    void startsAddWithAnEmptyEditableForm() throws Exception {
        onEdt(() -> {
            click("הוספה");
            assertEquals("", field("topic").getText());
            assertEquals("", field("question").getText());
            for (int i = 0; i < 4; i++) {
                assertEquals("", field("option" + i).getText());
                assertTrue(field("option" + i).isEditable());
            }
            assertEquals(-1, combo("level").getSelectedIndex());
            assertEquals(-1, combo("correct").getSelectedIndex());
            assertTrue(field("question").isEditable());
            assertTrue(button("שמירה").isEnabled());
            assertTrue(button("ביטול").isEnabled());
            assertFalse(table().isEnabled());
            assertFalse(button("מחיקה").isEnabled());
            assertEquals(0, gateway.addCalls);
        });
    }

    @Test
    @DisplayName("UT-D-04: save a valid new question")
    void addsValidQuestionAndRefreshesList() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            click("שמירה");
            assertEquals(1, gateway.addCalls);
            assertEquals(NEW, gateway.find(30).draft());
            assertEquals(3, table().getRowCount());
            assertEquals(NEW.text(), table().getValueAt(2, 2));
            assertFalse(button("שמירה").isEnabled());
            assertMessage("השאלה נשמרה בהצלחה.", false);
        });
    }

    @Test
    @DisplayName("UT-D-05: reject blank question text")
    void rejectsBlankQuestionText() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            field("question").setText("   ");
            click("שמירה");
            assertRejected("יש להזין נוסח שאלה.");
        });
    }

    @Test
    @DisplayName("UT-D-06: reject a missing answer")
    void rejectsMissingAnswer() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            field("option2").setText("");
            click("שמירה");
            assertRejected("יש למלא את כל ארבע התשובות.");
        });
    }

    @Test
    @DisplayName("UT-D-07: reject an unselected correct answer")
    void rejectsMissingCorrectAnswer() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            combo("correct").setSelectedIndex(-1);
            click("שמירה");
            assertRejected("יש לבחור תשובה נכונה אחת.");
        });
    }

    @Test
    @DisplayName("UT-D-08: reject an unselected difficulty level")
    void rejectsMissingDifficulty() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            combo("level").setSelectedIndex(-1);
            click("שמירה");
            assertRejected("יש לבחור רמת קושי.");
        });
    }

    @Test
    @DisplayName("UT-D-09: edit the selected question")
    void updatesSelectedQuestionById() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            click("עריכה");
            assertForm(SECOND);
            fillForm(NEW);
            click("שמירה");
            assertEquals(1, gateway.updateCalls);
            assertEquals(20, gateway.lastUpdatedId);
            assertEquals(NEW, gateway.find(20).draft());
            assertEquals(FIRST, gateway.find(10).draft());
            assertEquals(2, table().getRowCount());
            assertEquals(NEW.text(), table().getValueAt(1, 2));
            assertEquals(1, table().getSelectedRow());
            assertEquals(0, gateway.addCalls);
            assertMessage("השאלה נשמרה בהצלחה.", false);
        });
    }

    @Test
    @DisplayName("UT-D-10: delete after confirmation")
    void deletesOnlyTheSelectedQuestionAfterConfirmation() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            click("מחיקה");
            assertEquals(1, confirmationCalls);
            assertEquals(1, gateway.deleteCalls);
            assertEquals(20, gateway.lastDeletedId);
            assertEquals(List.of(new AdminQuestion(10, FIRST)), gateway.rows);
            assertEquals(1, table().getRowCount());
            assertEquals(10, table().getValueAt(0, 0));
            assertMessage("השאלה נמחקה בהצלחה.", false);
        });
    }

    @Test
    @DisplayName("UT-D-11: cancel a deletion")
    void cancellationPreventsDeletion() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            confirmDelete = false;
            click("מחיקה");
            assertEquals(1, confirmationCalls);
            assertEquals(0, gateway.deleteCalls);
            assertEquals(SECOND, gateway.find(20).draft());
            assertEquals(2, table().getRowCount());
            assertForm(SECOND);
        });
    }

    @Test
    @DisplayName("UT-D-12: cancel editing without saving")
    void cancellingEditRestoresOriginalValues() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            click("עריכה");
            fillForm(NEW);
            click("ביטול");
            assertEquals(0, gateway.updateCalls);
            assertEquals(0, gateway.addCalls);
            assertEquals(SECOND, gateway.find(20).draft());
            assertForm(SECOND);
            assertFalse(field("question").isEditable());
            assertTrue(table().isEnabled());
            assertMessage("העריכה בוטלה.", false);
        });
    }

    @Test
    @DisplayName("UT-D-13: handle a failed save")
    void saveFailureKeepsFormAndShowsSafeError() throws Exception {
        onEdt(() -> {
            gateway.failSave = true;
            click("הוספה");
            fillForm(NEW);
            click("שמירה");
            assertEquals(1, gateway.addCalls);
            assertEquals(2, gateway.rows.size());
            assertEquals(2, table().getRowCount());
            assertTrue(button("שמירה").isEnabled());
            assertForm(NEW);
            assertMessage("לא ניתן לשמור את השאלה. יש לבדוק הרשאה או נתונים.", true);
        });
    }

    @Test
    @DisplayName("UT-D-14: clear administrative data after access is denied")
    void failedAuthorizedRefreshClearsPreviouslyDisplayedData() throws Exception {
        onEdt(() -> {
            assertEquals(2, table().getRowCount());
            gateway.denyRead = true;
            click("רענון");
            assertEquals(0, table().getRowCount());
            assertEquals(-1, table().getSelectedRow());
            assertEquals("", field("topic").getText());
            assertEquals("", field("question").getText());
            for (int i = 0; i < 4; i++) assertEquals("", field("option" + i).getText());
            assertEquals(-1, combo("correct").getSelectedIndex());
            assertEquals(-1, combo("level").getSelectedIndex());
            assertFalse(button("עריכה").isEnabled());
            assertFalse(button("מחיקה").isEnabled());
            assertMessage("לא ניתן לטעון את השאלות. יש לבדוק הרשאה או לנסות שוב.", true);
            // The View clears its data; the stored questions remain unchanged.
            assertEquals(2, gateway.rows.size());
        });
    }

    @Test
    @DisplayName("UT-D-15: reject duplicate answers on add")
    void rejectsIdenticalAnswersOnAdd() throws Exception {
        onEdt(() -> {
            click("הוספה");
            fillForm(NEW);
            field("option1").setText(NEW.options().get(0));
            click("שמירה");
            assertRejected("כל ארבע התשובות חייבות להיות שונות זו מזו.");
        });
    }

    @Test
    @DisplayName("UT-D-16: reject duplicate answers after stripping spaces on edit")
    void rejectsDuplicateAnswersWhenEditing() throws Exception {
        onEdt(() -> {
            table().setRowSelectionInterval(1, 1);
            click("עריכה");
            field("option1").setText("  " + SECOND.options().get(0) + "  ");
            click("שמירה");
            assertRejected("כל ארבע התשובות חייבות להיות שונות זו מזו.");
            assertEquals(SECOND, gateway.find(20).draft());
        });
    }

    @Test
    @DisplayName("UT-D-17: explain why deletion of the last question is blocked")
    void showsSpecificLastQuestionDeleteError() throws Exception {
        onEdt(() -> {
            gateway.deleteFailure = new RuleViolation(RuleViolation.Reason.LAST_QUESTION_AT_LEVEL);
            table().setRowSelectionInterval(1, 1);
            click("מחיקה");
            assertEquals(1, gateway.deleteCalls);
            assertEquals(2, table().getRowCount());
            assertEquals(SECOND, gateway.find(20).draft());
            assertMessage("לא ניתן למחוק את השאלה האחרונה ברמת קושי זו. יש להשאיר לפחות שאלה אחת בכל רמת קושי.", true);
        });
    }

    @Test
    @DisplayName("UT-D-18: explain why the last question cannot change difficulty")
    void showsSpecificLastQuestionEditError() throws Exception {
        onEdt(() -> {
            gateway.updateFailure = new RuleViolation(RuleViolation.Reason.LAST_QUESTION_AT_LEVEL);
            table().setRowSelectionInterval(1, 1);
            click("עריכה");
            fillForm(NEW);
            click("שמירה");
            assertEquals(1, gateway.updateCalls);
            assertEquals(SECOND, gateway.find(20).draft());
            assertTrue(button("שמירה").isEnabled());
            assertForm(NEW);
            assertMessage("לא ניתן לשנות את רמת הקושי של השאלה האחרונה ברמה. יש להשאיר לפחות שאלה אחת בכל רמת קושי.", true);
        });
    }

    @Test
    @DisplayName("UT-D-19: handle an unexpected delete failure without exposing details")
    void unexpectedDeleteFailureRemainsGeneric() throws Exception {
        onEdt(() -> {
            gateway.deleteFailure = new IllegalStateException("Internal database error");
            table().setRowSelectionInterval(1, 1);
            click("מחיקה");
            assertEquals(2, table().getRowCount());
            assertEquals(SECOND, gateway.find(20).draft());
            assertMessage("לא ניתן למחוק את השאלה. יש לבדוק הרשאה או לנסות שוב.", true);
        });
    }

    @Test
    @DisplayName("UT-D-20: accept case-sensitive programming answers")
    void allowsDistinctCaseSensitiveAnswers() {
        assertEquals("", QuestionManagementView.QuestionManagementValidator.validate(
                "Java", "Which identifier is valid here?", List.of("Value", "value", "VALUE", "other"),
                QuestionLevel.HARD, 1));
    }

    /** Read the actual Swing components without reflection or production-code changes. */
    private <T extends Component> List<T> components(Container root, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container nested) result.addAll(components(nested, type));
        }
        return result;
    }

    private <T extends Component> T named(Class<T> type, String name) {
        return components(view, type).stream()
                .filter(c -> name.equals(c.getName())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing Swing component: " + name));
    }

    private JTable table() { return named(JTable.class, "questionsTable"); }

    private JTextComponent field(String name) { return named(JTextComponent.class, name); }

    private JComboBox<?> combo(String name) { return named(JComboBox.class, name); }

    private JButton button(String label) {
        return components(view, JButton.class).stream()
                .filter(b -> label.equals(b.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing button: " + label));
    }

    private void click(String label) {
        JButton b = button(label);
        assertTrue(b.isEnabled(), "Button disabled: " + label);
        b.doClick(0);
    }

    private void fillForm(QuestionDraft draft) {
        field("topic").setText(draft.topic());
        field("question").setText(draft.text());
        for (int i = 0; i < 4; i++) field("option" + i).setText(draft.options().get(i));
        combo("level").setSelectedItem(draft.level());
        combo("correct").setSelectedIndex(draft.correctIndex());
    }

    private void assertForm(QuestionDraft draft) {
        assertEquals(draft.topic(), field("topic").getText());
        assertEquals(draft.text(), field("question").getText());
        for (int i = 0; i < 4; i++) assertEquals(draft.options().get(i), field("option" + i).getText());
        assertEquals(draft.level(), combo("level").getSelectedItem());
        assertEquals(draft.correctIndex(), combo("correct").getSelectedIndex());
    }

    private void assertMessage(String expected, boolean error) {
        JLabel message = components(view, JLabel.class).stream()
                .filter(label -> expected.equals(label.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing feedback: " + expected));
        assertEquals(error ? Theme.KOALA_ERROR : Theme.KOALA_PRIMARY_DARK,
                message.getForeground());
    }

    private void assertRejected(String expectedFeedback) {
        assertEquals(0, gateway.addCalls);
        assertEquals(0, gateway.updateCalls);
        assertEquals(2, gateway.rows.size());
        assertEquals(2, table().getRowCount());
        assertTrue(button("שמירה").isEnabled());
        assertMessage(expectedFeedback, true);
    }

    /** Execute UI operations synchronously and propagate assertion failures to JUnit. */
    private static void onEdt(Runnable action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(action);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error error) throw error;
            if (cause instanceof Exception exception) throw exception;
            throw new AssertionError(cause);
        }
    }

    /** Test-only gateway: no SQL, files, real credentials or shared application state. */
    private static final class InMemoryGateway implements QuestionManagementView.Gateway {
        private final List<AdminQuestion> rows = new ArrayList<>(
                List.of(new AdminQuestion(10, FIRST), new AdminQuestion(20, SECOND)));
        private int nextId = 30;
        private int addCalls, updateCalls, deleteCalls;
        private int lastUpdatedId, lastDeletedId;
        private boolean failSave, denyRead;
        private RuntimeException updateFailure, deleteFailure;

        @Override
        public List<AdminQuestion> getAllQuestions() {
            if (denyRead) throw new SecurityException("Denied for test");
            return List.copyOf(rows);
        }

        @Override
        public void addQuestion(QuestionDraft draft) {
            addCalls++;
            if (failSave) throw new IllegalStateException("Test storage failure");
            rows.add(new AdminQuestion(nextId++, draft));
        }

        @Override
        public void updateQuestion(int id, QuestionDraft draft) {
            updateCalls++;
            lastUpdatedId = id;
            if (updateFailure != null) throw updateFailure;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).id() == id) {
                    rows.set(i, new AdminQuestion(id, draft));
                    return;
                }
            }
            throw new IllegalArgumentException("Unknown test question: " + id);
        }

        @Override
        public void deleteQuestion(int id) {
            deleteCalls++;
            lastDeletedId = id;
            if (deleteFailure != null) throw deleteFailure;
            if (!rows.removeIf(row -> row.id() == id))
                throw new IllegalArgumentException("Unknown test question: " + id);
        }

        private AdminQuestion find(int id) {
            return rows.stream().filter(row -> row.id() == id).findFirst().orElseThrow();
        }
    }
}
