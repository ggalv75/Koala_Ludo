package View;

import static org.junit.jupiter.api.Assertions.*;
import Model.ExtremeCard;
import Model.ExtremeEconomy;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** Headless checks of the actual cards displayed by the rules dialog. */
class RulesDialogContentTest {
    /** Build the production card list on the Swing event-dispatch thread. */
    private static JPanel cards() throws Exception {
        AtomicReference<JPanel> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> result.set(RulesDialog.createRulesCards()));
        return result.get();
    }

    /** Read the real displayed explanations, rather than a separate test copy. */
    private static String text(JPanel cards) {
        return String.join("\n", components(cards, JTextPane.class).stream().map(JTextPane::getText).toList());
    }

    /** Verify all four levels are visible and that the original 28 rules were retained. */
    @Test
    void allLevelsHaveSectionsAndAllRules() throws Exception {
        JPanel cards = cards();
        List<String> labels = components(cards, JLabel.class).stream().map(JLabel::getText).toList();
        assertTrue(labels.contains("חוקי הבסיס – כל הרמות"));
        assertTrue(labels.contains("רמה קלה"));
        assertTrue(labels.contains("תוספות – רמה בינונית"));
        assertTrue(labels.contains("תוספות – רמה קשה"));
        assertTrue(labels.contains("תוספות – רמת Extreme"));
        assertTrue(labels.contains("חנות הקלפים – שמונת הקלפים"));
        assertEquals(28 + 8 + ExtremeCard.values().length, components(cards, JTextPane.class).size());
        int originalCount = 0;
        for (Component child : cards.getComponents()) {
            if ("rules-extreme-heading".equals(child.getName())) break;
            if (child instanceof Container c) originalCount += components(c, JTextPane.class).size();
        }
        assertEquals(28, originalCount);
        String displayed = text(cards);
        assertTrue(displayed.contains("4 משבצות הגנה ובבינונית 8"));
        assertTrue(displayed.contains("4 עם Boost 3 נותן 8 צעדים"));
        assertTrue(displayed.contains("משבצת שאלה"));
        assertTrue(displayed.contains("UltraBoost"));
        assertTrue(displayed.contains("התור הבא שלו מתקיים כרגיל"));
    }

    @Test
    void easyBoardRulesAreDisplayed() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("15×15"));
        assertTrue(displayed.contains("52 משבצות במסלול המשותף"));
        assertTrue(displayed.contains("אין משבצות שאלה או הפתעה"));
    }

    @Test
    void mediumBoardRulesAreDisplayed() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("17×17"));
        assertTrue(displayed.contains("116 משבצות במסלולים המשותפים"));
        assertTrue(displayed.contains("6 שאלות ו־2 הפתעות"));
    }

    @Test
    void hardBoardTrackSizesAreDisplayed() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("19×19"));
        assertTrue(displayed.contains("חיצוני (72 משבצות), אמצעי (64) ופנימי (52)"));
        assertTrue(displayed.contains("188 משבצות במסלולים המשותפים"));
    }

    @Test
    void hardSpecialSquaresAreDisplayed() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("12 חצים, 12 משבצות הגנה, 9 משבצות שאלה (3 מכל רמה) ו־3 משבצות הפתעה"));
        assertTrue(displayed.contains("ללא חפיפה"));
    }

    @Test
    void hardRegularUltraBoostFormulaIsDisplayed() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("בכל הטלה רגילה ברמה הקשה"));
        assertTrue(displayed.contains("1 עד 6 בהסתברות שווה"));
        assertTrue(displayed.contains("בתוצאת UltraBoost פחות 1"));
        assertTrue(displayed.contains("מספר הצעדים הוא 20"));
    }

    @Test
    void zeroMultiplierDoesNotCancelSixPrivilege() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("אם UltraBoost מראה 1, המכפלה היא 0"));
        assertTrue(displayed.contains("הטלת 6 מעניקה הטלה נוספת"));
    }

    @Test
    void homePathUsesOnlyRegularDie() throws Exception {
        assertTrue(text(cards()).contains("כלי במסלול הבית נע לפי קוביית הצעדים בלבד"));
    }

    @Test
    void doubleBlockPartialMovementChoiceIsPreserved() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("אם יש תנועה מלאה על הלוח, אין לבחור תנועה חלקית"));
        assertTrue(displayed.contains("בהטלת 6 אפשר גם לבחור להוציא כלי מהטירה"));
    }

    @Test
    void lostTurnClarificationIsPreserved() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("רק ההטלה הנוספת מתבטלת והתור הבא שלו מתקיים כרגיל"));
        assertTrue(displayed.contains("אחרת הוא מפסיד את תורו הבא"));
    }

    @Test
    void specialRollDoesNotChangeSixStreak() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("ההטלה אינה נספרת ברצף השישיות ואינה מאפסת אותו"));
        assertTrue(displayed.contains("ההטלה השלישית מתבטלת"));
    }

    @Test
    void questionAndSurpriseRulesApplyToHard() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("כל חוקי השאלות וההפתעות של הרמה הבינונית חלים גם כאן"));
        assertTrue(displayed.contains("משבצת הפתעה מוגנת מאכילה"));
        assertTrue(displayed.contains("ההשפעה שייכת לבעל הכלי שנחת עליה"));
    }

    @Test
    void extremeBoardAndJumpsAreExplained() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("ארבעה נחשים וארבעה סולמות"));
        assertTrue(displayed.contains("שניים מכל סוג באורך 4 צעדים ושניים מכל סוג באורך 6 צעדים"));
        assertFalse(displayed.contains("בלוח שני נחשים ושני סולמות"));
        assertTrue(displayed.contains("מעבר מעל הכניסה אינו מפעיל קפיצה"));
        assertTrue(displayed.contains("אם חסימת יריב נמצאת בדרך או ביעד"));
        assertTrue(displayed.contains("אם הנחיתה ביעד מחייבת אכילת כלי יריב מוגן באפוד"));
        assertTrue(displayed.contains("הקפיצה מתבטלת והכלי נשאר בכניסה"));
    }

    @Test
    void extremeRulesTakePrecedenceWhenTheyConflictWithBaseRules() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("חוקי הבסיס וחוקי הרמה הקשה חלים גם כאן"));
        assertTrue(displayed.contains("במקרה של סתירה, החוקים הייחודיים לרמת Extreme גוברים"));
    }

    @Test
    void shieldExplainsForbiddenLandingsAndForcedBackwardMovement() throws Exception {
        JPanel panel = cards();
        String shieldHeading = ExtremeCard.SHIELD.displayName() + " · " + ExtremeCard.SHIELD.price() + " מטבעות";
        String shield = components(panel, JPanel.class).stream()
                .filter(card -> components(card, JLabel.class).stream()
                        .anyMatch(label -> shieldHeading.equals(label.getText())))
                .filter(card -> components(card, JTextPane.class).size() == 1)
                .findFirst()
                .map(card -> components(card, JTextPane.class).get(0).getText())
                .orElseThrow();
        assertTrue(shield.contains("נחיתה המחייבת אכילת כלי מוגן באפוד אסורה"));
        assertTrue(shield.contains("אפשר לעבור מעליו"));
        assertTrue(shield.contains("לנחות במשבצת מוגנת שבה לא מתבצעת אכילה"));
        assertTrue(shield.contains("בתנועה כפויה לאחור בעקבות שאלה או הפתעה"));
        assertTrue(shield.contains("התנועה מתקצרת למשבצת החוקית הרחוקה ביותר שניתן להגיע אליה בכיוון לאחור"));
        assertTrue(shield.contains("הכלי נשאר במקומו ללא אירוע נחיתה נוסף"));
        assertTrue(shield.contains("כל האירועים במשבצת הנחיתה בפועל מופעלים"));
        assertTrue(shield.contains("עד תחילת התור הבא שלכם, גם אם תדלגו עליו"));
    }

    @Test
    void extremeEconomyAndVictoryAreExplained() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains(ExtremeEconomy.STARTING_BALANCE + " מטבעות"));
        assertTrue(displayed.contains("20 מטבעות בשאלה קלה, 35 בבינונית ו־50 בקשה"));
        assertTrue(displayed.contains("30 מטבעות פעם אחת במהלך"));
        assertTrue(displayed.contains("50 מטבעות פעם אחת"));
        assertTrue(displayed.contains("אין חובות או יתרה שלילית"));
        assertTrue(displayed.contains("ללא קשר ליתרת המטבעות"));
    }

    @Test
    void extremeSurpriseProbabilitiesAreExplained() throws Exception {
        String displayed = text(cards());
        for (String outcome : List.of("50 מטבעות (25%)", "30 מטבעות (15%)",
                "קנס של עד 30 מטבעות (15%)", "שלושה צעדים לאחור (15%)",
                "הפסד תור לפי חוק ה־6 (10%)", "חזרה לטירה (10%)",
                "הטלת UltraBoost מיוחדת בכפוף לנעילה (10%)")) {
            assertTrue(displayed.contains(outcome), outcome);
        }
    }

    @Test
    void allEightCardNamesAndPricesComeFromModel() throws Exception {
        List<String> labels = components(cards(), JLabel.class).stream().map(JLabel::getText).toList();
        for (ExtremeCard card : ExtremeCard.values()) {
            assertTrue(labels.contains(card.displayName() + " · " + card.price() + " מטבעות"), card.name());
        }
        assertEquals(100, ExtremeCard.BASE_EXIT.price());
    }

    @Test
    void extremePurchaseLimitsAndCardDurationsAreExplained() throws Exception {
        String displayed = text(cards());
        for (String rule : List.of("קלף אחד בלבד בכל תור מלא", "אחרי הטלה ולפני בחירת כלי",
                "רכישה שנדחתה אינה מחייבת כסף", "עד תחילת התור הבא שלכם",
                "בתור הבא שבו הוא מטיל בפועל", "מספר הצעדים אינו מוכפל",
                "שאלה טבעית בשרשרת מספיקה", "ללא צורך ב־6", "התוצאה השנייה מחייבת",
                "האפקט פוקע בהעברת התור")) {
            assertTrue(displayed.contains(rule), rule);
        }
    }

    @Test
    void finalExactMoveAndMandatoryQuestionRulesMatchTheIntegratedCards() throws Exception {
        String displayed = text(cards());
        assertTrue(displayed.contains("ניתן לרכוש גם לאחר הטלה נוספת, אם עדיין לא נרכש קלף בתור"));
        assertTrue(displayed.contains("רק המהלך החדש של הכלי הנבחר זמין"));
        assertTrue(displayed.contains("תוצאת הקובייה המקורית נשמרת"));
        assertTrue(displayed.contains("שאלה טבעית בשרשרת מספיקה"));
        assertTrue(displayed.contains("35 מטבעות (70 אם כפל תגמול פעיל)"));
        assertTrue(displayed.contains("בכפוף לחוקי התנועה והחסימות"));
        assertTrue(displayed.contains("אם לא הייתה נחיתה מתאימה עד סוף התור"));
    }

    /** Collect descendants of a given Swing component type. */
    private static <T extends Component> List<T> components(Container root, Class<T> type) {
        List<T> result = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container container) result.addAll(components(container, type));
        }
        return result;
    }
}
