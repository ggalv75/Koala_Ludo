package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Display rules of question text in the right-to-left question window: code is split into its
 * own left-to-right block, English-only lines keep their punctuation in place, and line breaks
 * from the question bank are real line breaks.
 */
class QuestionTextTest {

    private static final String LTR = String.valueOf(QuestionText.LTR_START);
    private static final String END = String.valueOf(QuestionText.LTR_END);

    @Test
    void storedLineBreaksAndTabsAreConverted() {
        assertEquals("שורה\nשנייה", QuestionText.normalizeBreaks("שורה\\nשנייה"));
        assertEquals("a\nb\nc", QuestionText.normalizeBreaks("a\r\nb\rc"));
        assertEquals("    x", QuestionText.normalizeBreaks("\\tx"));
    }

    @Test
    void englishOnlyLineIsMarkedLeftToRight() {
        assertEquals(LTR + "Class Diagram." + END, QuestionText.directional("Class Diagram."));
        assertEquals(LTR + "(1) Corrective" + END, QuestionText.directional("(1) Corrective"));
    }

    @Test
    void hebrewLineAndPunctuationOnlyLineAreNotChanged() {
        assertEquals("מהו ההבדל בין Computer Science לבין Software Engineering?",
                QuestionText.directional("מהו ההבדל בין Computer Science לבין Software Engineering?"));
        assertEquals("...", QuestionText.directional("..."));
        assertEquals("", QuestionText.directional(""));
    }

    @Test
    void shortBracketedGroupIsNeverSplitByWordWrap() {
        String nbsp = String.valueOf(QuestionText.NO_BREAK_SPACE);
        assertEquals("אבל (false," + nbsp + "false) עדיין לא נבדק",
                QuestionText.directional("אבל (false, false) עדיין לא נבדק"));
        assertEquals("(בסוגריים בעברית)", QuestionText.directional("(בסוגריים בעברית)"),
                "Hebrew groups wrap normally");
    }

    @Test
    void javaStatementsAndCommentsAreCode() {
        assertTrue(QuestionText.isCodeLine("int score(boolean first, boolean second) {"));
        assertTrue(QuestionText.isCodeLine("    int result = 0;"));
        assertTrue(QuestionText.isCodeLine("}"));
        assertTrue(QuestionText.isCodeLine("return result;"));
        assertTrue(QuestionText.isCodeLine("// בדיקות נוספות לרווחים ולספרות"));
        assertTrue(QuestionText.isCodeLine("for (int i = 0; i < n; i++) {"));
    }

    @Test
    void proseAndEnglishTermsAreNotCode() {
        assertFalse(QuestionText.isCodeLine("נתונה הפונקציה הבאה:"));
        assertFalse(QuestionText.isCodeLine("initialize() → startPlay() → endPlay()"));
        assertFalse(QuestionText.isCodeLine("TC1: abcdef12 — Accepted"));
        assertFalse(QuestionText.isCodeLine("Class Diagram."));
        assertFalse(QuestionText.isCodeLine("   "));
    }

    @Test
    void questionWithCodeIsSplitIntoProseCodeProse() {
        String text = "נתונה הפונקציה הבאה:\\nint score(boolean first) {\\n    int result = 0;\\n\\n"
                + "    return result;\\n}\\n\\nמה יוחזר?";

        List<QuestionText.Block> blocks = QuestionText.blocks(text);

        assertEquals(3, blocks.size());
        assertEquals(QuestionText.Kind.PROSE, blocks.get(0).kind());
        assertEquals("נתונה הפונקציה הבאה:", blocks.get(0).text());
        assertEquals(QuestionText.Kind.CODE, blocks.get(1).kind());
        assertEquals("int score(boolean first) {\n    int result = 0;\n\n    return result;\n}",
                blocks.get(1).text(), "indentation and the blank line inside the code are kept");
        assertEquals(QuestionText.Kind.PROSE, blocks.get(2).kind());
        assertEquals("מה יוחזר?", blocks.get(2).text());
    }

    @Test
    void indentationSharedByAllCodeLinesIsRemoved() {
        List<QuestionText.Block> blocks = QuestionText.blocks("    if (x) {\n        y();\n    }");

        assertEquals(1, blocks.size());
        assertEquals("if (x) {\n    y();\n}", blocks.get(0).text());
    }

    @Test
    void questionWithoutCodeIsOneProseBlock() {
        List<QuestionText.Block> blocks = QuestionText.blocks("מהי בדיקת יחידה?");

        assertEquals(List.of(new QuestionText.Block(QuestionText.Kind.PROSE, "מהי בדיקת יחידה?")), blocks);
    }

    @Test
    void hebrewLetterDetection() {
        assertTrue(QuestionText.hasHebrew("Use Case ו־Class"));
        assertFalse(QuestionText.hasHebrew("Use Case Diagram"));
    }
}
