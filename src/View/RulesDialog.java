
package View;
import Model.ExtremeCard;
import Model.ExtremeEconomy;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public final class RulesDialog {
	private static final Color ACCENT = Theme.KOALA_PRIMARY;
	private static final Color ACCENT_HOVER = new Color(47, 130, 99);
	private static final Color TEXT = Theme.KOALA_PRIMARY_DARK;
	private static final Color MUTED = new Color(75, 98, 90);
	private static final Color BORDER = new Color(205, 225, 212);
	private static final Color PALE = Theme.KOALA_BACKGROUND;
	private static final Color CARD_SURFACE = new Color(251, 254, 252);
	private static final Color FRAME = new Color(85, 137, 116);
    private static final Color HEADER_END = new Color(40, 115, 93);
    private static final Color HEADER_SUBTITLE = new Color(216, 239, 228);

    /** Muted section colors echo the difficulty and card-shop palettes. */
    private enum SectionStyle {
        COMMON(new Color(41, 111, 87), new Color(221, 238, 230)),
        EASY(new Color(58, 119, 78), new Color(226, 241, 226)),
        MEDIUM(new Color(42, 102, 120), new Color(221, 237, 240)),
        HARD(new Color(86, 82, 131), new Color(234, 232, 244)),
        EXTREME(new Color(123, 86, 24), new Color(250, 237, 203)),
        SHOP(new Color(138, 93, 37), new Color(248, 237, 214));

        private final Color accent;
        private final Color soft;

        SectionStyle(Color accent, Color soft) {
            this.accent = accent;
            this.soft = soft;
        }
    }

    // Common rules for all three difficulties.
    private static final String[][] RULES = {
        {"מטרת המשחק", "המשחק מיועד עבור 2-4 שחקנים. לכל שחקן ארבעה כלים בצבע ייחודי. המטרה היא להכניס את כל הכלים לבית הסיום."},
        {"מהלך התור", "בכל תור מטילים קוביית צעדים (1–6) ומזיזים כלי חוקי אחד. ברמה הבינונית והקשה מטילים גם קוביית מכפיל. לא ניתן לוותר על מהלך חוקי."},
        {"יציאה מהטירה", "רק 6 בקוביית הצעדים מאפשר להוציא כלי מהטירה למשבצת ההתחלה. בהטלת 6 אפשר במקום זאת להזיז כלי על הלוח, ומקבלים הטלה נוספת ללא תלות במכפיל."},
        {"שלוש שישיות ברצף", "אם מתקבל 6 בקוביית הצעדים בשלוש הטלות רגילות רצופות, ההטלה השלישית מתבטלת והתור עובר לשחקן הבא."},
        {"אין מהלך חוקי", "אם אין מהלך חוקי, התור עובר לשחקן הבא. גם כשאין מהלך חוקי או כשהמכפלה היא 0, הטלת 6 מעניקה הטלה נוספת, עד למגבלת שלוש שישיות."},
        {"אכילת כלי יריב", "נחיתה על כלי יריב יחיד במשבצת לא מוגנת מחזירה אותו לטירה."},
        {"משבצות מוגנות", "משבצות ההתחלה (#), ההגנה (★), ההפתעה ומסלול הבית מוגנות מאכילה. ברמה הקלה מוגרלות 4 משבצות הגנה ובבינונית 8, ובקשה 12."},
        {"החץ ומסלול הבית", "חץ בצבע הכלי מסמן מעבר למסלול הפנימי הבא או למסלול הבית. חץ בצבע אחר נחשב למשבצת רגילה. אם נותרו צעדים, ממשיכים לנוע במסלול המתאים."},
        {"חסימת Double Block", "שני כלים או יותר של אותו שחקן במשבצת יוצרים חסימה. יריב אינו יכול לנחות עליה או לעבור דרכה, קדימה או אחורה."},
        {"עצירה לפני חסימה", "אם יש תנועה מלאה על הלוח, אין לבחור תנועה חלקית. אחרת ניתן לעצור לפני החסימה. בהטלת 6 אפשר גם לבחור להוציא כלי מהטירה, אם היציאה חוקית."},
        {"כניסה לבית הסיום", "כדי להכניס כלי לבית הסיום נדרש מספר צעדים מדויק. אם הוא גדול מהמרחק שנותר, יש לבחור מהלך חוקי אחר. הפתעת מעבר ישיר לסיום היא חריג."},
        {"ניצחון וסיום המשחק", "הראשון שמכניס את ארבעת הכלים לסיום מנצח. המשחק נגמר כשנותר שחקן אחד שלא סיים, ומוצג דירוג השחקנים."}
    };

    // Easy-specific setup.
    private static final String[][] EASY_RULES = {
        {"הלוח הקל", "לוח בגודל 15×15, עם 52 משבצות במסלול המשותף, 4 משבצות התחלה, 4 חצים ו־4 משבצות הגנה. ברמה זו מטילים רק קוביית צעדים ואין משבצות שאלה או הפתעה."}
    };

    // Additional mechanics introduced at Medium; question and surprise rules also apply to Hard.
    private static final String[][] MEDIUM_RULES = {
        {"הלוח הבינוני", "לוח בגודל 17×17, עם 116 משבצות במסלולים המשותפים (52+64), כולל 4 משבצות התחלה, 8 חצים, 8 הגנות, 6 שאלות ו־2 הפתעות. המיקום האקראי ללא חפיפה."},
        {"קוביית Boost", "בנוסף לקוביית הצעדים מטילים קוביית Boost שתוצאותיה 1 עד 3. במסלולים המשותפים מכפילים את תוצאת הצעדים בתוצאת המכפיל פחות 1. לדוגמה: 4 עם Boost 3 נותן 8 צעדים."},
        {"המכפיל ומסלול הבית", "כלי שכבר נמצא במסלול הבית נע לפי קוביית הצעדים בלבד. בקוביות Boost ו־UltraBoost תוצאה של 1 נותנת מכפלה 0 במסלול המשותף; חוק ה־6 נשאר בתוקף."},
        {"משבצות שאלה", "ירוק מציין שאלה קלה, צהוב שאלה בינונית ואדום שאלה קשה. בנחיתה על משבצת שאלה מוצגת שאלה אקראית מתאימה עם ארבע אפשרויות תשובה."},
        {"השפעת התשובה", "תשובה נכונה מקדמת ותשובה שגויה מחזירה לאחור: צעד אחד בשאלה קלה, שניים בבינונית ושלושה בקשה. התנועה כפופה לחוקי המסלול והחסימות."},
        {"משבצות הפתעה", "משבצת הפתעה מוגנת מאכילה. בנחיתה נבחרת אחת משש הפתעות: הגעה לסיום (10%), הזזת יריב (10%), חזרה לטירה (10%), שלושה צעדים לאחור (30%), הפסד תור (30%) או UltraBoost מיוחד (10%)."},
        {"הזזת כלי יריב", "בוחרים כלי יריב חוקי. הכלי נע לאחור במחצית תוצאת קוביית הצעדים, בעיגול כלפי מעלה. אם אין כלי יריב שניתן להזיז, ההפתעה מתבטלת."},
        {"הפסד תור", "אם לשחקן מגיעה הטלה נוספת בעקבות 6, רק ההטלה הנוספת מתבטלת והתור הבא שלו מתקיים כרגיל. אחרת הוא מפסיד את תורו הבא."},
        {"הטלת UltraBoost מיוחדת", "ההפתעה מעניקה הטלה מיידית עם קוביית צעדים ו־UltraBoost (1 עד 6). ההטלה אינה נספרת ברצף השישיות ואינה מאפסת אותו. קבלת 6 מזכה בהטלה נוספת בכפוף לחוק ה־6."},
        {"שרשרת שאלות והפתעות", "אם תנועת כלי בעקבות שאלה או הפתעה מסתיימת במשבצת מיוחדת, מופעלת גם השאלה או ההפתעה החדשה. ההשפעה שייכת לבעל הכלי שנחת עליה."}
    };

    // Hard board setup and its regular UltraBoost die (FR-07–FR-17).
    private static final String[][] HARD_RULES = {
        {"הלוח הקשה", "לוח בגודל 19×19, עם שלושה מסלולים משותפים: חיצוני (72 משבצות), אמצעי (64) ופנימי (52). בסך הכול 188 משבצות במסלולים המשותפים, כולל המשבצות המיוחדות."},
        {"משבצות מיוחדות ברמה הקשה", "בלוח 4 משבצות התחלה, 12 חצים, 12 משבצות הגנה, 9 משבצות שאלה (3 מכל רמה) ו־3 משבצות הפתעה. ההגנות, השאלות וההפתעות מוגרלות במסלולים המשותפים ללא חפיפה."},
        {"קוביית UltraBoost", "בכל הטלה רגילה ברמה הקשה מטילים קוביית צעדים וקוביית UltraBoost, שתוצאותיה 1 עד 6 בהסתברות שווה. במסלול המשותף מכפילים את הצעדים בתוצאת UltraBoost פחות 1."},
        {"דוגמה לחישוב צעדים ברמה הקשה", "אם קוביית הצעדים מראה 4 ו־UltraBoost מראה 6, מספר הצעדים הוא 20. אם UltraBoost מראה 1, המכפלה היא 0. כלי במסלול הבית נע לפי קוביית הצעדים בלבד."},
        {"השאלות, ההפתעות והתורות ברמה הקשה", "כל חוקי השאלות וההפתעות של הרמה הבינונית חלים גם כאן, כולל הטלת UltraBoost מיוחדת, שלוש שישיות ברצף וביטול ההטלה הנוספת בלבד אם הפסד תור התקבל בעקבות 6."}
    };

    // Extreme extends Hard. These exceptions apply only to the fourth difficulty.
    private static final String EXTREME_HEADING = "תוספות – רמת Extreme";
    private static final String[][] EXTREME_RULES = {
        {"הלוח ברמת Extreme", "הרמה הרביעית מבוססת על לוח הרמה הקשה בגודל 19×19. חוקי הבסיס וחוקי הרמה הקשה חלים גם כאן, אך במקרה של סתירה, החוקים הייחודיים לרמת Extreme גוברים. בלוח ארבעה נחשים וארבעה סולמות: שניים מכל סוג באורך 4 צעדים ושניים מכל סוג באורך 6 צעדים, בנוסף למשבצות המיוחדות הרגילות."},
        {"נחשים וסולמות", "נחיתה על תחילת סולם מקדמת את הכלי אל קצה הסולם; נחיתה על ראש נחש מחזירה אותו אל זנב הנחש. מעבר מעל הכניסה אינו מפעיל קפיצה. אכילה חוקית מתבצעת בכניסה וביעד."},
        {"מתי קפיצה אינה מתבצעת", "אם חסימת יריב נמצאת בדרך או ביעד, אם הנחיתה ביעד מחייבת אכילת כלי יריב מוגן באפוד, או אם היעד אינו נגיש במסלול הכלי – הקפיצה מתבטלת והכלי נשאר בכניסה. רק נחיתה חדשה יכולה להפעיל את הקפיצה שוב."},
        {"מטבעות ויתרה", "כל שחקן מתחיל עם " + ExtremeEconomy.STARTING_BALANCE + " מטבעות. רכישה דורשת יתרה מספקת; קנס מפחית לכל היותר את מה שיש. אין חובות או יתרה שלילית. במשחק חדש היתרה מתאפסת ליתרת הפתיחה."},
        {"איך מרוויחים מטבעות?", "תשובה נכונה: 20 מטבעות בשאלה קלה, 35 בבינונית ו־50 בקשה. תשובה שגויה אינה מזכה במטבעות. אכילה: 30 מטבעות פעם אחת במהלך, גם אם נאכלו מספר כלים בשרשרת. הגעה של כלי למשבצת הסיום: 50 מטבעות פעם אחת."},
        {"הפתעות ברמת Extreme", "במקום הגרלת ההפתעות של הרמות הקודמות: 50 מטבעות (25%), 30 מטבעות (15%), קנס של עד 30 מטבעות (15%), שלושה צעדים לאחור (15%), הפסד תור לפי חוק ה־6 (10%), חזרה לטירה (10%) או הטלת UltraBoost מיוחדת בכפוף לנעילה (10%)."},
        {"רכישה בחנות", "ניתן לרכוש קלף אחד בלבד בכל תור מלא, כולל כל ההטלות הנוספות. לפני ההטלה הראשונה ניתן לרכוש את כל הקלפים מלבד תנועה מדויקת, שאותה רוכשים אחרי הטלה ולפני בחירת כלי. הקלף מופעל מיד, בהתאם לתנאיו. בזמן פתרון אירוע אין רכישה. אין כפל אפקט זהה על אותה מטרה או בחירת יריב שסיים. רכישה שנדחתה אינה מחייבת כסף ואינה מנצלת את מכסת הרכישה."},
        {"סיום ותוצאה", "מטרת המשחק נשארת להכניס את ארבעת הכלים לסיום. הדירוג נקבע לפי סדר הסיום, ללא קשר ליתרת המטבעות. גם שחקן שנותר עם אפס מטבעות יכול להמשיך לשחק ולנצח."}
    };

    /** Use the shop's enum for both names and prices, avoiding a second price list. */
    private static String[][] extremeCardRules() {
        return java.util.Arrays.stream(ExtremeCard.values())
                .map(card -> new String[] {
                    card.displayName() + " · " + card.price() + " מטבעות",
                    extremeCardExplanation(card)
                }).toArray(String[][]::new);
    }

    /** Each card's timing, target and expiry follow the agreed Extreme rules. */
    private static String extremeCardExplanation(ExtremeCard card) {
        return switch (card) {
            case EXACT_MOVE -> "אחרי הטלה ולפני בחירת כלי, בוחרים כלי שלכם שיש לו מהלך חוקי במרחק חיובי ומוסיפים צעד אחד או שניים. ניתן לרכוש גם לאחר הטלה נוספת, אם עדיין לא נרכש קלף בתור. לאחר הרכישה רק המהלך החדש של הכלי הנבחר זמין. לא ניתן לעקוף חסימה, לחרוג מהסיום או לצאת מהטירה באמצעות הקלף. תוצאת הקובייה המקורית נשמרת.";
            case SHIELD -> "בוחרים כלי שלכם במסלול המשותף. נחיתה המחייבת אכילת כלי מוגן באפוד אסורה, אך אפשר לעבור מעליו או לנחות במשבצת מוגנת שבה לא מתבצעת אכילה. בתנועה כפויה לאחור בעקבות שאלה או הפתעה, אם הנחיתה ביעד אסורה בגלל האפוד, התנועה מתקצרת למשבצת החוקית הרחוקה ביותר שניתן להגיע אליה בכיוון לאחור. אם לא ניתן לזוז, הכלי נשאר במקומו ללא אירוע נחיתה נוסף. אם הכלי זז, כל האירועים במשבצת הנחיתה בפועל מופעלים לפי חוקי המשחק. האפוד אינו מונע מהכלי המוגן להפעיל נחש, שאלה או הפתעה. תוקף: עד תחילת התור הבא שלכם, גם אם תדלגו עליו.";
            case DICE_LOCK -> "בוחרים יריב פעיל. בתור הבא שבו הוא מטיל בפועל, הוא מטיל רק את קוביית הצעדים ללא מכפיל, גם בהטלות נוספות ובהטלה מיוחדת. הזכאות ליציאה בשישייה ולהטלה נוספת נשמרת.";
            case DOUBLE_REWARD -> "תשובה נכונה לשאלה הראשונה בתור שלכם מעניקה 40, 70 או 100 מטבעות לפי הקושי. מספר הצעדים אינו מוכפל, ואין כפל לתגמולים אחרים. תשובה שגויה או סיום התור ללא שאלה מבטלים את האפקט ללא החזר.";
            case MANDATORY_QUESTION -> "בוחרים יריב פעיל. בנחיתה הראשונה שלו במסלול המשותף בתורו הבא, הוא חייב לענות על שאלה. שאלה טבעית בשרשרת מספיקה; אחרת מוצגת שאלה בינונית בסוף השרשרת: תשובה נכונה מזכה ב־35 מטבעות (70 אם כפל תגמול פעיל) ושני צעדים קדימה; טעות מחזירה שני צעדים, בכפוף לחוקי התנועה והחסימות. אם הכלי חזר לטירה או סיים, או אם לא הייתה נחיתה מתאימה עד סוף התור, החובה מתבטלת.";
            case BASE_EXIT -> "לפני ההטלה הראשונה בוחרים כלי בטירה ומוציאים אותו למשבצת ההתחלה ללא צורך ב־6, ללא אכילה וללא אירוע נחיתה. היציאה אפשרית רק אם אין חסימת יריב בהתחלה. לאחר מכן מטילים כרגיל, ואפשר להזיז גם את הכלי שיצא. חסימה של הכלים שלכם אינה מונעת רכישה.";
            case CONDITIONAL_REROLL -> "בהטלה הראשונה בלבד, אם בקוביית הצעדים התקבל 1 או 2, מטילים אותה שוב פעם אחת. התוצאה השנייה מחייבת, גם אם היא נמוכה יותר; המכפיל נשאר ללא שינוי. אם התקבל מספר אחר בהטלה הראשונה, הקלף פוקע ללא החזר.";
            case SNAKE_IMMUNITY -> "במשך התור המלא הנוכחי, כולל הטלות נוספות, הכלים שלכם אינם יורדים בנחש לאחר נחיתה על ראשו. אכילה חוקית בכניסה עדיין מתבצעת והסולמות פועלים כרגיל. האפקט פוקע בהעברת התור.";
        };
    }

    private RulesDialog() {}

    /** Open the custom rules dialog. */
    public static void show(Component parent) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, "חוקי המשחק", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setUndecorated(true);
        RulesContent content = createRulesContent(dialog::dispose);
        dialog.setContentPane(content.root());

        // Keyboard shortcut and the original close behavior.
        dialog.getRootPane().setDefaultButton(content.done());
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "closeRules");
        dialog.getRootPane().getActionMap().put("closeRules", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose();
            }
        });

        dialog.setSize(690, 665);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                content.scroll().getViewport().setViewPosition(new Point(0, 0));
            }
        });
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    /** The same production content is also suitable for off-screen visual checks. */
    record RulesContent(JPanel root, JScrollPane scroll, JButton done) {}

    static RulesContent createRulesContent(Runnable onClose) {
        JPanel root = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(Theme.koalaBackgroundGradient(getWidth(), getHeight()));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        root.setBorder(BorderFactory.createLineBorder(FRAME, 1));

        // A compact forest-green header, shared with the card-shop visual language.
        JPanel header = new JPanel(new BorderLayout(12, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, TEXT, getWidth(), getHeight(), HEADER_END));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
                super.paintComponent(g);
            }
        };
        header.setOpaque(false);
        header.setBorder(new EmptyBorder(17, 22, 17, 22));
        header.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JPanel headerText = new JPanel();
        headerText.setOpaque(false);
        headerText.setLayout(new BoxLayout(headerText, BoxLayout.Y_AXIS));
        JLabel title = rightLabel("חוקי המשחק", 24, true, Color.WHITE);
        JLabel subtitle = rightLabel("רמה קלה, בינונית, קשה ו־Extreme · חוקי בסיס ותוספות", 13, false, HEADER_SUBTITLE);
        title.setAlignmentX(Component.RIGHT_ALIGNMENT);
        subtitle.setAlignmentX(Component.RIGHT_ALIGNMENT);
        headerText.add(title);
        headerText.add(Box.createVerticalStrut(3));
        headerText.add(subtitle);
        JPanel headerRight = new JPanel(new BorderLayout(12, 0));
        headerRight.setOpaque(false);
        headerRight.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        headerRight.add(new BookMark(), BorderLayout.LINE_START);
        headerRight.add(headerText, BorderLayout.CENTER);
        header.add(headerRight, BorderLayout.LINE_START);

        root.add(header, BorderLayout.NORTH);

        // Rule cards
        JPanel cards = createRulesCards();

        // Scrollable content
        JScrollPane scroll = createRulesScrollPane(cards);
        root.add(scroll, BorderLayout.CENTER);

        // Footer
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER), new EmptyBorder(12, 20, 12, 20)));
        JButton done = new FilledButton("הבנתי, בואו נשחק");
        done.setName("rules-done");
        done.addActionListener(e -> onClose.run());
        footer.add(done, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);
        return new RulesContent(root, scroll, done);
    }

    /** Same slim, rounded scroll bar as the question window, scoped to the rules dialog. */
    static JScrollPane createRulesScrollPane(JPanel cards) {
        JScrollPane scroll = new JScrollPane(cards,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setWheelScrollingEnabled(true);

        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setUI(new RulesScrollBarUI());
        bar.setUnitIncrement(18);
        bar.setPreferredSize(new Dimension(12, 0));
        return scroll;
    }

    private static final class RulesScrollBarUI extends BasicScrollBarUI {
        @Override protected void configureScrollBarColors() {
            thumbColor = new Color(125, 177, 151);
            trackColor = PALE;
        }

        @Override protected JButton createDecreaseButton(int orientation) { return emptyButton(); }
        @Override protected JButton createIncreaseButton(int orientation) { return emptyButton(); }

        private static JButton emptyButton() {
            JButton button = new JButton();
            Dimension zero = new Dimension(0, 0);
            button.setPreferredSize(zero);
            button.setMinimumSize(zero);
            button.setMaximumSize(zero);
            button.setFocusable(false);
            return button;
        }

        @Override protected Dimension getMinimumThumbSize() { return new Dimension(9, 28); }

        @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
            if (bounds.isEmpty() || !component.isEnabled()) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(isDragging ? ACCENT : thumbColor);
            g.fillRoundRect(bounds.x + 3, bounds.y + 2, Math.max(1, bounds.width - 6),
                    Math.max(1, bounds.height - 4), 10, 10);
            g.dispose();
        }

        @Override protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
            graphics.setColor(trackColor);
            graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        }
    }

    /** Build every visible rules section in display order. Also usable by headless tests. */
    static JPanel createRulesCards() {
        JPanel cards = new RulesList();
        cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
        cards.setOpaque(false);
        cards.setBorder(new EmptyBorder(14, 18, 16, 18));
        cards.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        addRuleSection(cards, "חוקי הבסיס – כל הרמות", RULES, 1, SectionStyle.COMMON);
        cards.add(Box.createVerticalStrut(18));
        addRuleSection(cards, "רמה קלה", EASY_RULES, RULES.length + 1, SectionStyle.EASY);
        cards.add(Box.createVerticalStrut(18));
        addRuleSection(cards, "תוספות – רמה בינונית", MEDIUM_RULES, RULES.length + EASY_RULES.length + 1, SectionStyle.MEDIUM);
        cards.add(Box.createVerticalStrut(18));
        addRuleSection(cards, "תוספות – רמה קשה", HARD_RULES,
                RULES.length + EASY_RULES.length + MEDIUM_RULES.length + 1, SectionStyle.HARD);
        int next = RULES.length + EASY_RULES.length + MEDIUM_RULES.length + HARD_RULES.length + 1;
        cards.add(Box.createVerticalStrut(18));
        addRuleSection(cards, EXTREME_HEADING, EXTREME_RULES, next, SectionStyle.EXTREME);
        cards.add(Box.createVerticalStrut(18));
        addRuleSection(cards, "חנות הקלפים – שמונת הקלפים", extremeCardRules(), next + EXTREME_RULES.length, SectionStyle.SHOP);
        return cards;
    }

    /** Track the viewport width so the rule cards use the full available horizontal space. */
    private static final class RulesList extends JPanel implements Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 18; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(18, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 24);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** Add a visually distinct section without changing the rule order or labels. */
    private static void addRuleSection(JPanel cards, String heading, String[][] rules, int firstNumber,
                                       SectionStyle style) {
        JLabel section = new SectionHeading(heading, style);
        if (EXTREME_HEADING.equals(heading)) section.setName("rules-extreme-heading");
        section.setAlignmentX(Component.CENTER_ALIGNMENT);
        section.setMinimumSize(new Dimension(0, 40));
        section.setPreferredSize(new Dimension(590, 40));
        section.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        cards.add(section);
        cards.add(Box.createVerticalStrut(8));
        for (int i = 0; i < rules.length; i++) {
            JPanel card = ruleCard(firstNumber + i, rules[i][0], rules[i][1], style);
            card.setAlignmentX(Component.CENTER_ALIGNMENT);
            cards.add(card);
            if (i < rules.length - 1) cards.add(Box.createVerticalStrut(8));
        }
    }

    /** Create a numbered rule card. */
    private static JPanel ruleCard(int number, String heading, String description, SectionStyle style) {
        RoundedCard card = new RoundedCard();
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(new EmptyBorder(13, 15, 13, 15));
        card.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        // Number badge
        JPanel badge = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(style.soft);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 11, 11);
                g2.dispose();
            }
        };
        badge.setOpaque(false);
        badge.setPreferredSize(new Dimension(34, 34));
        JLabel count = new JLabel(String.valueOf(number));
        count.setForeground(style.accent);
        count.setFont(new Font(Font.DIALOG, Font.BOLD, 13));
        badge.add(count);
        JPanel badgeWrapper = new JPanel(new BorderLayout());
        badgeWrapper.setOpaque(false);
        badgeWrapper.add(badge, BorderLayout.NORTH);
        card.add(badgeWrapper, BorderLayout.LINE_START);

        // Rule text
        JPanel text = new JPanel(new BorderLayout(0, 5));
        text.setOpaque(false);
        JLabel title = rightLabel(heading, 16, true, TEXT);
        text.add(title, BorderLayout.NORTH);
        JTextPane explanation = new JTextPane();
        explanation.setText(description);
        explanation.setEditable(false);
        explanation.setFocusable(false);
        explanation.setOpaque(false);
        explanation.setBorder(null);
        explanation.setFont(new Font(Font.DIALOG, Font.PLAIN, 14));
        explanation.setForeground(Theme.KOALA_TEXT);
        explanation.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        StyledDocument doc = explanation.getStyledDocument();
        SimpleAttributeSet paragraph = new SimpleAttributeSet();
        StyleConstants.setAlignment(paragraph, StyleConstants.ALIGN_RIGHT);
        StyleConstants.setLineSpacing(paragraph, 0.16f);
        doc.setParagraphAttributes(0, doc.getLength(), paragraph, false);
        text.add(explanation, BorderLayout.CENTER);
        card.add(text, BorderLayout.CENTER);

        // Measure wrapped Hebrew text at a conservative width instead of guessing from length.
        // The dialog scrolls vertically, so long explanations never need to be truncated.
        explanation.setSize(new Dimension(500, Short.MAX_VALUE));
        int height = Math.max(91, explanation.getPreferredSize().height
                + title.getPreferredSize().height + 5 + 26 + 7);
        card.setMinimumSize(new Dimension(0, height));
        card.setPreferredSize(new Dimension(590, height));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return card;
    }

    /** Create a right-aligned label. */
    private static JLabel rightLabel(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text, SwingConstants.RIGHT);
        label.setFont(new Font(Font.DIALOG, bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        label.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return label;
    }

    /** Rounded section header; its label remains a direct child for existing tests. */
    private static final class SectionHeading extends JLabel {
        private final SectionStyle style;

        SectionHeading(String title, SectionStyle style) {
            super(title, SwingConstants.RIGHT);
            this.style = style;
            setFont(Theme.font(16, true));
            setForeground(style.accent);
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            setBorder(new EmptyBorder(0, 15, 0, 19));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(style.soft);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 13, 13);
            g2.setColor(style.accent);
            g2.fillRoundRect(getWidth() - 8, 8, 4, getHeight() - 16, 4, 4);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Draw the book icon. */
    private static final class BookMark extends JComponent {
        BookMark() {
            setPreferredSize(new Dimension(45, 45));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(255, 255, 255, 34));
            g2.fillRoundRect(1, 1, 43, 43, 13, 13);
            g2.setColor(new Color(255, 255, 255, 70));
            g2.drawRoundRect(1, 1, 43, 43, 13, 13);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawRoundRect(12, 12, 21, 22, 3, 3);
            g2.drawLine(17, 18, 28, 18);
            g2.drawLine(17, 23, 28, 23);
            g2.drawLine(17, 28, 25, 28);
            g2.dispose();
        }
    }

    /** Draw a rounded white card. */
    private static final class RoundedCard extends JPanel {
        RoundedCard() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(28, 95, 73, 13));
            g2.fillRoundRect(1, 3, getWidth() - 2, getHeight() - 3, 17, 17);
            g2.setColor(CARD_SURFACE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 3, 17, 17);
            g2.setColor(BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 3, 17, 17);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Styled primary button. */
    private static final class FilledButton extends JButton {
        FilledButton(String caption) {
            super(caption);
            setFont(new Font(Font.DIALOG, Font.BOLD, 15));
            setForeground(Color.WHITE);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(580, 45));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = getModel().isPressed() ? Theme.KOALA_PRIMARY_DARK : getModel().isRollover() ? ACCENT_HOVER : ACCENT;
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 13, 13);
            if (isFocusOwner()) {
                g2.setColor(new Color(233, 248, 240));
                g2.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 10, 10);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
