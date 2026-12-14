package View;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Prepares question and answer text for the right-to-left question window.
 *
 * <p>Hebrew questions often contain English terms and short Java snippets. In a right-to-left
 * paragraph the Unicode bidi rules move brackets, semicolons and periods to the wrong side of
 * a line that has no Hebrew letters (for example {@code int result = 0;} is shown as
 * {@code ;int result = 0}). This class therefore:
 * <ul>
 *   <li>splits the text into prose blocks and code blocks, so the dialog can show code
 *       left-to-right in a monospaced box with its indentation kept, and</li>
 *   <li>marks prose lines that have no Hebrew letters as left-to-right, so lines like
 *       {@code Class Diagram.} or {@code (1) Corrective} keep their punctuation in place.</li>
 * </ul>
 * It has no Swing dependency, so the rules are unit tested directly.
 */
final class QuestionText {
    /** Kind of a text block. */
    enum Kind { PROSE, CODE }

    /** One block of consecutive lines of the same kind. */
    record Block(Kind kind, String text) {
        Block {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(text, "text");
        }
    }

    /** Left-to-right embedding and pop directional formatting (Unicode bidi controls). */
    static final char LTR_START = '‪';
    static final char LTR_END = '‬';

    /** A Java statement or declaration that starts with a keyword or a type. */
    private static final Pattern CODE_START = Pattern.compile(
            "^(public|private|protected|static|final|class|interface|enum|void|int|long|double|float|char"
                    + "|boolean|String|var|if|else|for|while|do|switch|case|return|try|catch|finally|throw"
                    + "|new|import|package)\\b.*[(){};=].*");

    private QuestionText() { }

    /** Real line breaks for the {@code \n} sequences stored in the question bank; tabs become spaces. */
    static String normalizeBreaks(String raw) {
        return Objects.requireNonNull(raw, "raw").replace("\\r\\n", "\n").replace("\\n", "\n")
                .replace("\\t", "    ").replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
    }

    /** True when the text has at least one Hebrew letter. */
    static boolean hasHebrew(CharSequence text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'א' && c <= 'ת') return true;
        }
        return false;
    }

    /** True for a line of program code: a comment, a brace, or a Java statement without Hebrew. */
    static boolean isCodeLine(String line) {
        String t = line.strip();
        if (t.isEmpty()) return false;
        if (t.startsWith("//") || t.startsWith("/*") || t.startsWith("*/")) return true;
        if (hasHebrew(t)) return false;
        if (t.endsWith("{") || t.endsWith("}") || t.endsWith(";")) return true;
        return CODE_START.matcher(t).matches();
    }

    /** A short bracketed English group, such as {@code (true, false)}. */
    private static final Pattern SHORT_LATIN_GROUP = Pattern.compile("\\([^()\u05D0-\u05EA\n]{1,30}\\)");

    /** No-break space: word wrap never splits a line there. */
    static final char NO_BREAK_SPACE = '\u00A0';

    /**
     * A prose line without Hebrew letters is shown left-to-right; other lines keep their text.
     * Short English groups in brackets are kept on one line, because a group split by word wrap
     * is shown with its brackets on the wrong sides in a right-to-left paragraph.
     */
    static String directional(String line) {
        String kept = keepShortGroupsTogether(line);
        if (kept.isBlank() || hasHebrew(kept) || !hasLetterOrDigit(kept)) return kept;
        return LTR_START + kept + LTR_END;
    }

    /** Spaces inside short bracketed English groups become no-break spaces. */
    static String keepShortGroupsTogether(String line) {
        return SHORT_LATIN_GROUP.matcher(line).replaceAll(
                match -> java.util.regex.Matcher.quoteReplacement(match.group().replace(' ', NO_BREAK_SPACE)));
    }

    /** {@link #directional(String)} applied to every line of an answer or a prose block. */
    static String directionalLines(String text) {
        String[] lines = normalizeBreaks(text).split("\n", -1);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) result.append('\n');
            result.append(directional(lines[i]));
        }
        return result.toString();
    }

    /**
     * Split the text into prose and code blocks, in order. Blank lines between two code lines
     * stay in the code block; other blank lines at the edges of a block are dropped, because the
     * dialog puts its own space between blocks. Code keeps its indentation; prose lines are
     * passed through {@link #directional(String)}.
     */
    static List<Block> blocks(String raw) {
        String[] lines = normalizeBreaks(raw).split("\n", -1);
        List<Block> blocks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        Kind currentKind = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Kind kind;
            if (line.isBlank()) {
                boolean insideCode = currentKind == Kind.CODE && nextNonBlankIsCode(lines, i + 1);
                kind = insideCode ? Kind.CODE : Kind.PROSE;
            } else {
                kind = isCodeLine(line) ? Kind.CODE : Kind.PROSE;
            }
            if (currentKind != null && kind != currentKind) {
                addBlock(blocks, currentKind, current);
                current = new ArrayList<>();
            }
            currentKind = kind;
            current.add(kind == Kind.CODE ? stripTrailing(line) : directional(line.strip()));
        }
        if (currentKind != null) addBlock(blocks, currentKind, current);
        if (blocks.isEmpty()) blocks.add(new Block(Kind.PROSE, ""));
        return List.copyOf(blocks);
    }

    /** Add the lines as a block, without blank lines at its start and end; skip it when empty. */
    private static void addBlock(List<Block> blocks, Kind kind, List<String> lines) {
        int start = 0;
        int end = lines.size();
        while (start < end && lines.get(start).isBlank()) start++;
        while (end > start && lines.get(end - 1).isBlank()) end--;
        if (start == end) return;
        List<String> kept = lines.subList(start, end);
        if (kind == Kind.CODE) kept = removeCommonIndent(kept);
        blocks.add(new Block(kind, String.join("\n", kept)));
    }

    /** Remove the indentation that every code line shares, so the snippet starts at the left edge. */
    private static List<String> removeCommonIndent(List<String> lines) {
        int common = Integer.MAX_VALUE;
        for (String line : lines) {
            if (line.isBlank()) continue;
            int indent = 0;
            while (indent < line.length() && line.charAt(indent) == ' ') indent++;
            common = Math.min(common, indent);
        }
        if (common == 0 || common == Integer.MAX_VALUE) return lines;
        List<String> result = new ArrayList<>();
        for (String line : lines) result.add(line.isBlank() ? "" : line.substring(common));
        return result;
    }

    private static boolean nextNonBlankIsCode(String[] lines, int from) {
        for (int i = from; i < lines.length; i++) {
            if (!lines[i].isBlank()) return isCodeLine(lines[i]);
        }
        return false;
    }

    private static boolean hasLetterOrDigit(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetterOrDigit(text.charAt(i))) return true;
        }
        return false;
    }

    private static String stripTrailing(String line) {
        return line.stripTrailing();
    }
}
