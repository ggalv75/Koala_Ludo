package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import Model.PlayerColor;
import Model.Question;
import Model.QuestionLevel;
import Model.QuestionRepository;

/**
 * The question window always fits the screen: bank questions are shown in full on a laptop
 * screen, very long questions scroll with the confirm button still visible, and code is shown
 * left-to-right.
 */
class QuestionDialogTest {

    /** A 1366x768 laptop screen without the 40-pixel Windows task bar. */
    private static final Rectangle LAPTOP = new Rectangle(0, 0, 1366, 728);
    /** A 1920x1080 screen at 150% scaling, without the task bar. */
    private static final Rectangle SMALL = new Rectangle(0, 0, 1280, 680);

    private final List<QuestionDialog> opened = new ArrayList<>();

    @AfterEach
    void closeDialogs() throws Exception {
        SwingUtilities.invokeAndWait(() -> opened.forEach(QuestionDialog::dispose));
    }

    private QuestionDialog dialog(Question question, Rectangle screen) {
        QuestionDialog dialog = new QuestionDialog(null, question, "Gal", PlayerColor.BLUE, screen);
        opened.add(dialog);
        return dialog;
    }

    private static Question question(String text, String... options) {
        return new Question(900, "בדיקה", text, List.of(options), QuestionLevel.HARD);
    }

    private static String repeat(String text, int times) {
        return (text + " ").repeat(times).strip();
    }

    @Test
    void everyBankQuestionFitsALaptopScreenWithoutScrolling() throws Exception {
        List<Question> bank = QuestionRepository.fromResources().findAll();
        assertFalse(bank.isEmpty());
        SwingUtilities.invokeAndWait(() -> {
            for (Question question : bank) {
                QuestionDialog dialog = dialog(question, LAPTOP);
                assertFalse(dialog.isScrolling(), "question " + question.id() + " should not scroll");
                assertTrue(dialog.getHeight() <= LAPTOP.height, "question " + question.id() + " is too tall");
                dialog.dispose();
            }
        });
    }

    @Test
    void shortQuestionUsesTheLargestFont() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(question("מהי בדיקת יחידה?", "א", "ב", "ג", "ד"), LAPTOP);
            assertEquals(QuestionDialog.MAX_FONT, dialog.questionFont());
            assertFalse(dialog.isScrolling());
        });
    }

    @Test
    void veryLongQuestionScrollsAndKeepsTheConfirmButtonOnScreen() throws Exception {
        String sentence = "זוהי שאלה ארוכה מאוד שנכתבה באשף השאלות כדי לבדוק מה קורה כשהטקסט חורג מהמסגרת.";
        String answer = repeat("תשובה ארוכה שממשיכה על פני כמה שורות בכרטיס התשובה.", 6);
        Question huge = question(repeat(sentence, 60), answer, answer, "קצר", answer);
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(huge, SMALL);

            assertTrue(dialog.isScrolling());
            assertEquals(QuestionDialog.MIN_FONT, dialog.questionFont(), "text is never smaller than the minimum");
            assertTrue(dialog.getHeight() <= SMALL.height, "window height " + dialog.getHeight());
            assertNotNull(find(dialog, Component.class, c -> QuestionDialog.BODY_SCROLL_NAME.equals(c.getName())));
            dialog.validate();
            JButton confirm = dialog.confirmButton();
            Rectangle inWindow = SwingUtilities.convertRectangle(confirm.getParent(), confirm.getBounds(),
                    dialog.getContentPane());
            assertTrue(inWindow.y >= 0 && inWindow.y + inWindow.height <= dialog.getContentPane().getHeight(),
                    "confirm button is inside the window, not below it");
        });
    }

    @Test
    void confirmIsEnabledOnlyAfterAnAnswerIsChosen() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(question("מהי בדיקת יחידה?", "א", "ב", "ג", "ד"), LAPTOP);
            assertFalse(dialog.confirmButton().isEnabled());
            assertEquals(-1, dialog.selectedIndex());

            dialog.choose(2);

            assertTrue(dialog.confirmButton().isEnabled());
            assertEquals(2, dialog.selectedIndex());
            assertEquals(QuestionDialog.CONFIRM_NAME, dialog.confirmButton().getName());
        });
    }

    @Test
    void codeIsShownLeftToRightWithItsIndentation() throws Exception {
        Question withCode = question("נתונה הפונקציה הבאה:\nint score(boolean first) {\n    int result = 0;\n"
                + "    return result;\n}\nמה יוחזר?", "0", "1", "2", "3");
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(withCode, LAPTOP);
            JTextArea code = find(dialog, JTextArea.class, c -> QuestionDialog.CODE_NAME.equals(c.getName()));

            assertNotNull(code, "the code has its own box");
            assertEquals(ComponentOrientation.LEFT_TO_RIGHT, code.getComponentOrientation());
            assertTrue(code.getText().contains("\n    int result = 0;\n"));
            assertFalse(code.getText().contains("נתונה"), "the Hebrew prose is not in the code box");
        });
    }

    @Test
    void titleNamesThePlayerWhoAnswers() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(question("מהי בדיקת יחידה?", "א", "ב", "ג", "ד"), LAPTOP);
            JLabel title = find(dialog, JLabel.class, c -> "question-title".equals(c.getName()));

            assertNotNull(title);
            assertEquals("שאלת ידע עבור Gal", title.getText());
        });
    }

    @Test
    void oneStepIsWrittenInWords() {
        assertEquals("צעד אחד", QuestionDialog.stepsText(1));
        assertEquals("3 צעדים", QuestionDialog.stepsText(3));
    }

    /** First component of the given type inside the container that matches the test. */
    private static <T extends Component> T find(Container root, Class<T> type, Predicate<Component> test) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && test.test(child)) return type.cast(child);
            if (child instanceof Container container) {
                T found = find(container, type, test);
                if (found != null) return found;
            }
        }
        return null;
    }
}
