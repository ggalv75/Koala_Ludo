package View;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** Headless check of the actual cards used by the rules dialog. */
class RulesDialogContentTest {
    @Test
    void bothLevelsHaveSectionsAndAllRules() throws Exception {
        Field commonField = RulesDialog.class.getDeclaredField("RULES");
        Field mediumField = RulesDialog.class.getDeclaredField("MEDIUM_RULES");
        commonField.setAccessible(true);
        mediumField.setAccessible(true);
        String[][] common = (String[][]) commonField.get(null);
        String[][] medium = (String[][]) mediumField.get(null);
        Method section = RulesDialog.class.getDeclaredMethod("addRuleSection", JPanel.class,
                String.class, String[][].class, int.class);
        section.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            JPanel cards = new JPanel();
            try {
                section.invoke(null, cards, "חוקי הבסיס – רמה קלה ובינונית", common, 1);
                section.invoke(null, cards, "תוספות – רמה בינונית", medium, common.length + 1);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            assertEquals(12, common.length);
            assertEquals(10, medium.length);
            List<JTextPane> panes = components(cards, JTextPane.class);
            assertEquals(22, panes.size());
            String text = String.join("\n", panes.stream().map(JTextPane::getText).toList());
            assertTrue(text.contains("4 משבצות הגנה ובבינונית 8"));
            assertTrue(text.contains("4 עם Boost 3 נותן 8 צעדים"));
            assertTrue(text.contains("משבצת שאלה"));
            assertTrue(text.contains("UltraBoost"));
            assertTrue(text.contains("התור הבא שלו מתקיים כרגיל"));
            assertTrue(components(cards, JLabel.class).stream()
                    .anyMatch(label -> label.getText().equals("תוספות – רמה בינונית")));
        });
    }

    private static <T extends Component> List<T> components(Container root, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container container) result.addAll(components(container, type));
        }
        return result;
    }
}
