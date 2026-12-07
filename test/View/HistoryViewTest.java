package View;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.GameHistoryEntry;

/** History screen (FR-52): all schema fields, newest first, read only, message when empty. */
class HistoryViewTest {

    private static GameHistoryEntry entry(int id, String... names) {
        return new GameHistoryEntry(id, Difficulty.MEDIUM, LocalDateTime.of(2026, 12, 7, 21, 5, 9), List.of(names), 754);
    }

    @Test
    void showsEveryFieldOfEachGameInGivenOrder() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HistoryView view = new HistoryView(List.of(entry(2, "Gal", "Dor"), entry(1, "A", "B", "C", "D")), null, () -> { });

            assertEquals(2, view.rowCount());
            assertEquals(2, view.valueAt(0, 0));
            assertEquals("בינוני", view.valueAt(0, 1));
            assertEquals("07/12/2026 21:05:09", view.valueAt(0, 2));
            assertEquals("Gal", view.valueAt(0, 3));
            assertEquals("Dor", view.valueAt(0, 4));
            assertEquals("-", view.valueAt(0, 5), "unused place is shown as a dash");
            assertEquals("00:12:34", view.valueAt(0, 7));
            assertEquals("D", view.valueAt(1, 6));
            assertEquals("", view.messageText());
        });
    }

    @Test
    void cellsAreReadOnly() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HistoryView view = new HistoryView(List.of(entry(1, "Gal", "Dor")), null, () -> { });
            for (int column = 0; column < HistoryView.COLUMNS.length; column++) {
                assertFalse(view.isCellEditable(0, column));
            }
        });
    }

    @Test
    void emptyHistoryShowsMessage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            HistoryView view = new HistoryView(List.of(), "אין עדיין משחקים להצגה.", () -> { });
            assertEquals(0, view.rowCount());
            assertEquals("אין עדיין משחקים להצגה.", view.messageText());
        });
    }

    @Test
    void backButtonRunsBackAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger calls = new AtomicInteger();
            HistoryView view = new HistoryView(List.of(), null, calls::incrementAndGet);
            TestComponents.button(view, "history-back").doClick(0);
            assertEquals(1, calls.get());
        });
    }
}
