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
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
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
    /** A very small screen (the case in the review of PR #40). */
    private static final Rectangle TINY = new Rectangle(0, 0, 800, 560);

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

    @Test
    void longAnswersOnATinyScreenAreShownInFullAndTheLastOneCanBeConfirmed() throws Exception {
        String sentence = "זוהי שאלה ארוכה מאוד שנכתבה באשף השאלות כדי לבדוק מה קורה כשהטקסט חורג מהמסגרת.";
        String answer = repeat("תשובה ארוכה במיוחד שממשיכה על פני כמה שורות, כולל English words ו־(true, false).", 8);
        Question wizardQuestion = question(repeat(sentence, 25), answer, answer, "קצר", answer + " סוף התשובה האחרונה");
        SwingUtilities.invokeAndWait(() -> {
            QuestionDialog dialog = dialog(wizardQuestion, TINY);
            dialog.validate();
            assertTrue(dialog.isScrolling());
            assertTrue(dialog.getHeight() <= TINY.height);

            assertEveryTextIsShownInFull(dialog);
            JScrollPane scroll = find(dialog, JScrollPane.class, c -> QuestionDialog.BODY_SCROLL_NAME.equals(c.getName()));
            assertTrue(scroll.getViewport().getView().getWidth() <= scroll.getViewport().getWidth(),
                    "nothing is hidden at the sides");

            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
            JTextArea last = lastText(dialog);
            assertTrue(last.getText().endsWith("סוף התשובה האחרונה"));
            Rectangle lastInView = SwingUtilities.convertRectangle(last.getParent(), last.getBounds(),
                    scroll.getViewport().getView());
            assertTrue(scroll.getViewport().getViewRect().contains(lastInView),
                    "after scrolling down the whole last answer is visible");

            dialog.choose(3);
            dialog.confirmButton().doClick(0);
            assertEquals(3, dialog.selectedIndex());
            assertFalse(dialog.isDisplayable(), "confirming closes the window");
        });
    }

    @Test
    void everyBankQuestionIsShownInFullOnATinyScreen() throws Exception {
        List<Question> bank = QuestionRepository.fromResources().findAll();
        SwingUtilities.invokeAndWait(() -> {
            for (Question question : bank) {
                QuestionDialog dialog = dialog(question, TINY);
                dialog.validate();
                assertTrue(dialog.getHeight() <= TINY.height, "question " + question.id() + " is too tall");
                assertEveryTextIsShownInFull(dialog);
                dialog.dispose();
            }
        });
    }

    /** Every text area is at least as tall as its wrapped text needs at its real width. */
    private static void assertEveryTextIsShownInFull(Container root) {
        for (Component child : root.getComponents()) {
            if (child instanceof JTextArea area) {
                JTextArea copy = new JTextArea(area.getText());
                copy.setFont(area.getFont());
                copy.setLineWrap(true);
                copy.setWrapStyleWord(area.getWrapStyleWord());
                copy.setComponentOrientation(area.getComponentOrientation());
                copy.setMargin(area.getMargin());
                copy.setSize(area.getWidth(), 10_000);
                int needed = copy.getPreferredSize().height;
                assertTrue(area.getHeight() >= needed, "text is cut: needs " + needed + " but has "
                        + area.getHeight() + ": " + area.getText().substring(0, Math.min(30, area.getText().length())));
            } else if (child instanceof Container container) {
                assertEveryTextIsShownInFull(container);
            }
        }
    }

    /** The last text area of the window, which is the text of the fourth answer. */
    private static JTextArea lastText(Container root) {
        JTextArea last = null;
        for (Component child : root.getComponents()) {
            if (child instanceof JTextArea area) last = area;
            else if (child instanceof Container container) {
                JTextArea inner = lastText(container);
                if (inner != null) last = inner;
            }
        }
        return last;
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
