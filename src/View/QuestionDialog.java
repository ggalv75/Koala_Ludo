package View;

import Model.PlayerColor;
import Model.Question;
import Model.QuestionLevel;
import Model.QuestionService;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;
import java.text.Bidi;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.table.DefaultTableModel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;


/**
 * The Hebrew question window shown when a piece lands on a question square, and the short
 * answer feedback after it (FR-35 to FR-39). It uses the Koala look of the other windows.
 *
 * <p>Size rules: the window always fits the screen. Short and medium questions are shown in full
 * with large text. Longer ones get smaller text (never below a readable minimum). Only when a
 * question is still too long, for example a very long question written in the question wizard,
 * the question and answers scroll inside the window, while the title and the confirm button stay
 * visible. Code inside a question is shown left-to-right in a monospaced box.
 */
public final class QuestionDialog extends JDialog {
    private static final long serialVersionUID = 1L;
    private static final Color GREEN = new Color(22, 154, 99);
    private static final Color RED = new Color(210, 68, 86);
    private static final Color ACCENT = Theme.KOALA_PRIMARY;
    private static final Color ACCENT_DARK = Theme.KOALA_PRIMARY_DARK;
    private static final Color ACCENT_HOVER = new Color(47, 130, 99);
    private static final Color INK = Theme.KOALA_TEXT;
    private static final Color MUTED = Theme.KOALA_MUTED;
    private static final Color BACKGROUND = new Color(244, 249, 246);
    private static final Color CARD_LINE = new Color(214, 230, 221);
    private static final Color SOFT_ACCENT = new Color(225, 243, 232);
    private static final Color CODE_BACKGROUND = new Color(240, 245, 242);
    private static final char[] LETTERS = {'א', 'ב', 'ג', 'ד'};

    /** Largest and smallest question font; answers are two points smaller. */
    static final int MAX_FONT = 19;
    static final int MIN_FONT = 13;
    /** Space kept free above and below the window on the screen. */
    private static final int SCREEN_MARGIN = 40;

    /** Component names, so tests can find the parts of the window. */
    static final String CONFIRM_NAME = "question-confirm";
    static final String CODE_NAME = "question-code";
    static final String BODY_SCROLL_NAME = "question-scroll";

    private final AnswerCard[] answers = new AnswerCard[4];
    private final JButton submit = new ConfirmButton("אישור תשובה  ←");
    private int selectedIndex = -1;
    private int questionFont;
    private boolean scrolling;

    /** Build a question window that fits the given screen area. */
    QuestionDialog(Window owner, Question question, String playerName, PlayerColor playerColor, Rectangle screen) {
        super(owner, "שאלת ידע · Ludo Koala", Dialog.ModalityType.APPLICATION_MODAL);
        Objects.requireNonNull(question, "question");
        Objects.requireNonNull(screen, "screen");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        submit.setName(CONFIRM_NAME);
        int width = Math.min(900, Math.max(480, screen.width - 48));
        int maxHeight = Math.max(360, screen.height - SCREEN_MARGIN);

        // Prefer comfortable text, and make it smaller only as much as the question needs.
        for (int font = MAX_FONT; font >= MIN_FONT; font--) {
            questionFont = font;
            setContentPane(buildContent(question, playerName, playerColor, width, font, -1));
            pack();
            if (getHeight() <= maxHeight) break;
        }
        // Still too tall at the smallest font: the question and answers scroll, the rest stays.
        if (getHeight() > maxHeight) {
            int chrome = getHeight() - getContentPane().getHeight();
            scrolling = true;
            setContentPane(buildContent(question, playerName, playerColor, width, MIN_FONT,
                    maxHeight - chrome));
            pack();
        }
        setResizable(false);
        setLocationRelativeTo(owner);
        Point location = getLocation();
        setLocation(location.x, Math.max(screen.y, Math.min(location.y, screen.y + screen.height - getHeight())));
        getRootPane().setDefaultButton(submit);
    }

    /** Display a modal question on the Swing event thread and return the selected index. */
    public static int showQuestion(Component parent, Question question) {
        return showQuestion(parent, question, null);
    }

    /** Display the question for the owner of the piece that landed on it. */
    public static int showQuestion(Component parent, Question question, String playerName) {
        return showQuestion(parent, question, playerName, null);
    }

    /**
     * Display the question for the owner of the piece, with a koala in the player's color.
     *
     * @param playerColor color of the player who answers, or null for the neutral koala
     * @return index of the chosen answer (0-3)
     */
    public static int showQuestion(Component parent, Question question, String playerName, PlayerColor playerColor) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Question dialog must be shown on the Swing EDT");
        }
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        QuestionDialog dialog = new QuestionDialog(owner, question, playerName, playerColor, usableScreen(owner));
        dialog.setVisible(true);
        return dialog.selectedIndex;
    }

    /** The part of the screen that windows may use (without the task bar). */
    private static Rectangle usableScreen(Window owner) {
        GraphicsConfiguration config = owner != null ? owner.getGraphicsConfiguration() : null;
        if (config == null) return GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Rectangle bounds = config.getBounds();
        Insets taskbar = Toolkit.getDefaultToolkit().getScreenInsets(config);
        return new Rectangle(bounds.x + taskbar.left, bounds.y + taskbar.top,
                bounds.width - taskbar.left - taskbar.right, bounds.height - taskbar.top - taskbar.bottom);
    }

    /** Index of the selected answer, or -1 (for tests). */
    int selectedIndex() { return selectedIndex; }

    /** Font size the question was laid out with (for tests). */
    int questionFont() { return questionFont; }

    /** True when the question and answers scroll because they do not fit (for tests). */
    boolean isScrolling() { return scrolling; }

    /** The confirm button (for tests). */
    JButton confirmButton() { return submit; }

    /** Choose an answer, as a click on its card does (for tests). */
    void choose(int index) { select(index); }

    /**
     * Header, question, answers and footer, top to bottom and right to left.
     *
     * @param scrollHeight height of the whole window content when the body must scroll, or -1
     */
    private JPanel buildContent(Question question, String playerName, PlayerColor playerColor,
                                int width, int questionFont, int scrollHeight) {
        int answerFont = Math.max(13, questionFont - 2);
        boolean compact = questionFont <= 16;
        int sidePad = 28;
        // The real width of the scroll bar, so the body never gets wider than the visible area.
        int scrollBar = scrollHeight > 0 ? scrollBarWidth() + 4 : 0;
        int innerWidth = width - 2 * sidePad - scrollBar;
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);

        JPanel header = buildHeader(question, playerName, playerColor, width, compact);
        root.add(header, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setBackground(BACKGROUND);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(new EmptyBorder(compact ? 10 : 16, sidePad, compact ? 10 : 14, sidePad));

        if (!compact) {
            body.add(rightAligned(textLabel("השאלה", 13, Font.BOLD, ACCENT)));
            body.add(Box.createVerticalStrut(6));
        }
        body.add(rightAligned(buildQuestionCard(question.text(), innerWidth, questionFont, compact)));
        body.add(Box.createVerticalStrut(compact ? 10 : 14));
        if (!compact) {
            body.add(rightAligned(textLabel("בחרו תשובה אחת", 13, Font.BOLD, MUTED)));
            body.add(Box.createVerticalStrut(7));
        }
        for (int i = 0; i < 4; i++) {
            final int index = i;
            AnswerCard card = new AnswerCard(LETTERS[i], question.options().get(i),
                    innerWidth, answerFont, compact, () -> select(index));
            answers[i] = card;
            body.add(rightAligned(card));
            if (i != 3) body.add(Box.createVerticalStrut(compact ? 6 : 8));
        }

        JPanel footer = new JPanel(new BorderLayout(14, 0));
        footer.setBackground(Color.WHITE);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, CARD_LINE),
                new EmptyBorder(compact ? 8 : 11, sidePad, compact ? 8 : 11, sidePad)));
        JLabel hint = textLabel("בחרו תשובה ולחצו על אישור", 13, Font.PLAIN, MUTED);
        footer.add(hint, BorderLayout.EAST);
        submit.setPreferredSize(new Dimension(178, compact ? 38 : 44));
        submit.setEnabled(selectedIndex >= 0);
        for (var listener : submit.getActionListeners()) submit.removeActionListener(listener);
        submit.addActionListener(e -> { if (selectedIndex >= 0) dispose(); });
        footer.add(submit, BorderLayout.WEST);
        root.add(footer, BorderLayout.SOUTH);

        int headerHeight = header.getPreferredSize().height;
        int footerHeight = footer.getPreferredSize().height;
        if (scrollHeight > 0) {
            JScrollPane scroll = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS,
                    ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setName(BODY_SCROLL_NAME);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setBackground(BACKGROUND);
            scroll.getVerticalScrollBar().setUnitIncrement(18);
            scroll.getVerticalScrollBar().setUI(new KoalaScrollBarUI());
            scroll.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            // Always open at the start of the question.
            SwingUtilities.invokeLater(() -> scroll.getViewport().setViewPosition(new Point(0, 0)));
            int bodyHeight = Math.max(120, scrollHeight - headerHeight - footerHeight);
            scroll.setPreferredSize(new Dimension(width, bodyHeight));
            root.add(scroll, BorderLayout.CENTER);
            root.setPreferredSize(new Dimension(width, headerHeight + bodyHeight + footerHeight));
        } else {
            root.add(body, BorderLayout.CENTER);
            root.setPreferredSize(new Dimension(width,
                    headerHeight + body.getPreferredSize().height + footerHeight));
        }
        return root;
    }

    /** Width of the scroll bar used for very long questions. */
    private static int scrollBarWidth() {
        JScrollBar bar = new JScrollBar(JScrollBar.VERTICAL);
        bar.setUI(new KoalaScrollBarUI());
        return bar.getPreferredSize().width;
    }

    /** Green title strip: whose question it is, the topic, the level and the step rule. */
    private static JPanel buildHeader(Question question, String playerName, PlayerColor playerColor,
                                      int width, boolean compact) {
        GradientHeader header = new GradientHeader();
        header.setLayout(new BorderLayout(16, 0));
        header.setBorder(new EmptyBorder(compact ? 8 : 14, 28, compact ? 8 : 14, 28));

        Icon koala = playerColor == null ? new KoalaIcon(compact ? 48 : 60)
                : new HaloIcon(KoalaPiecePainter.icon(playerColor, compact ? 42 : 54), compact ? 48 : 60);
        header.add(new JLabel(koala), BorderLayout.WEST);

        JPanel headings = new JPanel();
        headings.setOpaque(false);
        headings.setLayout(new BoxLayout(headings, BoxLayout.Y_AXIS));
        JLabel title = textLabel(playerName == null || playerName.isBlank() ? "שאלת ידע"
                : "שאלת ידע עבור " + playerName, compact ? 21 : 24, Font.BOLD, Color.WHITE);
        title.setName("question-title");
        JLabel topic = textLabel("נושא: " + QuestionText.directional(shorten(question.topic(), 60)),
                compact ? 12 : 13, Font.BOLD, new Color(222, 242, 231));

        JPanel chips = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        chips.setOpaque(false);
        chips.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        int steps = steps(question.level());
        chips.add(new Chip("רמה " + levelName(question.level()), levelColor(question.level()), INK));
        chips.add(new Chip("נכון: " + stepsText(steps) + " קדימה", new Color(255, 255, 255, 235), GREEN));
        chips.add(new Chip("שגוי: " + stepsText(steps) + " אחורה", new Color(255, 255, 255, 235), RED));

        for (JComponent part : new JComponent[] {title, topic, chips}) part.setAlignmentX(Component.RIGHT_ALIGNMENT);
        headings.add(title);
        if (!compact) {
            // Long questions need the room; the topic is shown only when there is space for it.
            headings.add(Box.createVerticalStrut(4));
            headings.add(topic);
        }
        headings.add(Box.createVerticalStrut(compact ? 5 : 9));
        headings.add(chips);
        header.add(headings, BorderLayout.EAST);
        header.setPreferredSize(new Dimension(width, header.getPreferredSize().height));
        return header;
    }

    /** White card with the question: prose right-to-left, code left-to-right in a grey box. */
    private static JPanel buildQuestionCard(String text, int width, int font, boolean compact) {
        int pad = compact ? 10 : 14;
        int textWidth = width - 2 * pad - 2;
        JPanel card = new RoundedSurface(Color.WHITE, CARD_LINE);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(pad, pad, pad, pad));
        int height = 2 * pad;
        List<QuestionText.Block> blocks = QuestionText.blocks(text);
        for (int i = 0; i < blocks.size(); i++) {
            QuestionText.Block block = blocks.get(i);
            JComponent part;
            if (block.kind() == QuestionText.Kind.CODE) {
                part = codeBox(block.text(), textWidth, Math.max(12, font - 3));
            } else {
                JTextArea prose = makeWrappedText(block.text(), font, Font.BOLD, INK);
                prose.setPreferredSize(new Dimension(textWidth, measureText(prose, textWidth)));
                part = prose;
            }
            part.setAlignmentX(Component.RIGHT_ALIGNMENT);
            part.setMaximumSize(part.getPreferredSize());
            if (i > 0) {
                int gap = compact ? 6 : 9;
                card.add(Box.createVerticalStrut(gap));
                height += gap;
            }
            card.add(part);
            height += part.getPreferredSize().height;
        }
        card.setPreferredSize(new Dimension(width, height));
        card.setMaximumSize(card.getPreferredSize());
        return card;
    }

    /** Monospaced, left-to-right code with its indentation, wrapped if a line is too long. */
    private static JComponent codeBox(String code, int width, int font) {
        int pad = 10;
        JTextArea area = new JTextArea(code);
        area.setName(CODE_NAME);
        area.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, font));
        area.setForeground(INK);
        area.setTabSize(4);
        area.setMargin(new Insets(0, 0, 0, 0));
        keepCaretStill(area);
        int areaWidth = width - 2 * pad - 4;
        area.setPreferredSize(new Dimension(areaWidth, measureText(area, areaWidth)));

        JPanel box = new RoundedSurface(CODE_BACKGROUND, CARD_LINE);
        box.setLayout(new BorderLayout());
        box.setBorder(new EmptyBorder(pad - 2, pad + 2, pad - 2, pad + 2));
        box.add(area, BorderLayout.CENTER);
        box.setPreferredSize(new Dimension(width, area.getPreferredSize().height + 2 * (pad - 2)));
        return box;
    }

    /** Keep an explicit RTL text component so Hebrew and English words wrap naturally. */
    private static JTextArea makeWrappedText(String raw, int size, int style, Color color) {
        JTextArea field = new JTextArea(raw);
        field.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        field.setLineWrap(true);
        field.setWrapStyleWord(true);
        field.setEditable(false);
        field.setFocusable(false);
        field.setOpaque(false);
        field.setFont(new Font("Dialog", style, size));
        field.setForeground(color);
        field.setMargin(new Insets(0, 0, 0, 0));
        keepCaretStill(field);
        return field;
    }

    /** Read-only text: the caret never moves the scroll position. */
    private static void keepCaretStill(JTextArea area) {
        if (area.getCaret() instanceof javax.swing.text.DefaultCaret caret) {
            caret.setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        }
        area.setCaretPosition(0);
    }

    /** Measure the actual wrapped text height before laying out the window. */
    private static int measureText(JTextArea text, int width) {
        text.setSize(new Dimension(width, 10_000));
        return Math.max(text.getFontMetrics(text.getFont()).getHeight(), text.getPreferredSize().height);
    }

    /** Create a correctly aligned Hebrew label with a predictable font. */
    private static JLabel textLabel(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text, SwingConstants.RIGHT);
        label.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        label.setFont(new Font("Dialog", style, size));
        label.setForeground(color);
        return label;
    }

    /** Right-align a component inside the vertical body. */
    private static JComponent rightAligned(JComponent component) {
        component.setAlignmentX(Component.RIGHT_ALIGNMENT);
        return component;
    }

    /** The first characters of a long text, with an ellipsis. */
    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1).strip() + "…";
    }

    /** Mark exactly one choice and enable confirmation. */
    private void select(int index) {
        selectedIndex = index;
        for (int i = 0; i < answers.length; i++) answers[i].setSelectedCard(i == index);
        submit.setEnabled(true);
    }

    /** Show a compact, non-blocking green or red result toast after Model validation. */
    public static void showAnswerFeedback(Component parent, QuestionService.AnswerResult result) {
        showAnswerFeedback(parent, result, steps(result.level()));
    }

    /** Show the actual question movement, including blocked or shortened moves. */
    public static void showAnswerFeedback(Component parent, QuestionService.AnswerResult result, int movedSteps) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> showAnswerFeedback(parent, result, movedSteps));
            return;
        }
        Objects.requireNonNull(result, "result");
        Window owner = parent instanceof Window window ? window
                : SwingUtilities.getWindowAncestor(parent);
        JWindow toast = owner == null ? new JWindow() : new JWindow(owner);
        FeedbackPanel panel = new FeedbackPanel(result.correct(), movedSteps);
        toast.setBackground(new Color(0, 0, 0, 0));
        toast.setContentPane(panel);
        toast.setSize(430, 132);
        toast.setLocationRelativeTo(owner);
        toast.setVisible(true);
        final int[] tick = {0};
        Timer timer = new Timer(40, null);
        timer.addActionListener(e -> {
            panel.setTick(++tick[0]);
            if (tick[0] >= 28) {
                timer.stop();
                toast.dispose();
            }
        });
        timer.start();
    }

    /** Return the movement size for each question difficulty. */
    private static int steps(QuestionLevel level) {
        return level.wrongAnswerPenalty();
    }

    /** "צעד אחד" or "N צעדים". */
    static String stepsText(int steps) {
        return steps == 1 ? "צעד אחד" : steps + " צעדים";
    }

    /** Localize each question difficulty. */
    private static String levelName(QuestionLevel level) {
        return switch (level) {
            case EASY -> "קלה";
            case MEDIUM -> "בינונית";
            case HARD -> "קשה";
        };
    }

    /** The color of the question square of this level on the board. */
    private static Color levelColor(QuestionLevel level) {
        return switch (level) {
            case EASY -> new Color(210, 245, 210);
            case MEDIUM -> new Color(255, 245, 180);
            case HARD -> new Color(255, 210, 210);
        };
    }

    /** Thin green scroll bar without arrow buttons, used only for very long questions. */
    private static final class KoalaScrollBarUI extends javax.swing.plaf.basic.BasicScrollBarUI {
        @Override protected void configureScrollBarColors() {
            thumbColor = new Color(160, 199, 177);
            trackColor = BACKGROUND;
        }

        @Override protected JButton createDecreaseButton(int orientation) { return emptyButton(); }

        @Override protected JButton createIncreaseButton(int orientation) { return emptyButton(); }

        private static JButton emptyButton() {
            JButton button = new JButton();
            button.setPreferredSize(new Dimension(0, 0));
            button.setMinimumSize(new Dimension(0, 0));
            button.setMaximumSize(new Dimension(0, 0));
            return button;
        }

        @Override protected void paintThumb(Graphics graphics, JComponent c, Rectangle bounds) {
            if (bounds.isEmpty()) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(isDragging ? ACCENT : thumbColor);
            g.fillRoundRect(bounds.x + 3, bounds.y + 2, bounds.width - 6, bounds.height - 4, 10, 10);
            g.dispose();
        }

        @Override protected void paintTrack(Graphics graphics, JComponent c, Rectangle bounds) {
            graphics.setColor(trackColor);
            graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        }
    }

    /** Small rounded label in the header. */
    private static final class Chip extends JLabel {
        private static final long serialVersionUID = 1L;
        private final Color fill;

        private Chip(String text, Color fill, Color ink) {
            super(text, SwingConstants.CENTER);
            this.fill = fill;
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            setFont(new Font("Dialog", Font.BOLD, 12));
            setForeground(ink);
            setBorder(new EmptyBorder(4, 11, 4, 11));
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** Paint the rounded background of the question. */
    private static class RoundedSurface extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Color fill;
        private final Color line;
        private RoundedSurface(Color fill, Color line) {
            this.fill = fill;
            this.line = line;
            setOpaque(false);
        }
        /** Draw the surface border without modifying text layout. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(fill);
            g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 18, 18);
            g.setColor(line);
            g.setStroke(new BasicStroke(1.2f));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 18, 18);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** A selectable answer card: Hebrew letter on the right, wrapped answer text centered vertically. */
    private static final class AnswerCard extends RoundedSurface {
        private static final long serialVersionUID = 1L;
        private boolean selectedCard;
        private boolean hover;
        private final JLabel badge;

        /** Create one wide, word-wrapped answer with its Hebrew letter on the right. */
        private AnswerCard(char letter, String answer, int width, int font, boolean compact, Runnable action) {
            super(Color.WHITE, CARD_LINE);
            int inset = compact ? 8 : 11;
            int badgeSize = compact ? 30 : 34;
            int gap = compact ? 10 : 13;
            setLayout(new BorderLayout(gap, 0));
            setBorder(new EmptyBorder(inset, 16, inset, 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFocusable(true);
            badge = new JLabel(String.valueOf(letter), SwingConstants.CENTER) {
                private static final long serialVersionUID = 1L;
                /** Round badge that follows the selection color. */
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(getBackground());
                    g.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
                    g.dispose();
                    super.paintComponent(graphics);
                }
            };
            badge.setOpaque(false);
            badge.setBackground(SOFT_ACCENT);
            badge.setForeground(ACCENT_DARK);
            badge.setFont(new Font("Dialog", Font.BOLD, 16));
            badge.setPreferredSize(new Dimension(badgeSize, badgeSize));
            JPanel badgeHolder = new JPanel(new GridBagLayout());
            badgeHolder.setOpaque(false);
            badgeHolder.add(badge);
            add(badgeHolder, BorderLayout.EAST);

            JTextArea answerText = makeWrappedText(QuestionText.directionalLines(answer), font, Font.PLAIN, INK);
            // Exactly the width the text gets in the card: measuring at another width can wrap the
            // lines differently and cut the last line.
            int wrapWidth = width - 16 - 16 - badgeSize - gap;
            int textHeight = measureText(answerText, wrapWidth);
            answerText.setPreferredSize(new Dimension(wrapWidth, textHeight));
            JPanel textHolder = new JPanel(new GridBagLayout());
            textHolder.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints();
            c.weightx = 1;
            c.fill = GridBagConstraints.NONE;
            c.anchor = GridBagConstraints.EAST;
            textHolder.add(answerText, c);
            add(textHolder, BorderLayout.CENTER);
            int height = Math.max(compact ? 46 : 56, Math.max(textHeight, badgeSize) + inset * 2);
            setPreferredSize(new Dimension(width, height));
            setMaximumSize(getPreferredSize());

            MouseAdapter mouse = new MouseAdapter() {
                /** Select a choice when clicking the card, answer text or its letter. */
                @Override public void mouseClicked(MouseEvent e) { action.run(); requestFocusInWindow(); }
                /** Highlight the card without changing the selected answer. */
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                /** Clear hover color. */
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            };
            addMouseListener(mouse);
            answerText.addMouseListener(mouse);
            badge.addMouseListener(mouse);
            textHolder.addMouseListener(mouse);
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "choose");
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "choose");
            getActionMap().put("choose", new AbstractAction() {
                private static final long serialVersionUID = 1L;
                /** Activate this answer from the keyboard. */
                @Override public void actionPerformed(java.awt.event.ActionEvent e) { action.run(); }
            });
        }

        /** Show which answer is selected. */
        private void setSelectedCard(boolean selected) {
            selectedCard = selected;
            badge.setBackground(selected ? ACCENT : SOFT_ACCENT);
            badge.setForeground(selected ? Color.WHITE : ACCENT_DARK);
            repaint();
        }

        /** Green selected and hover states, painted without HTML labels. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(selectedCard ? SOFT_ACCENT : hover ? new Color(246, 251, 248) : Color.WHITE);
            g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 18, 18);
            g.setColor(selectedCard ? ACCENT : hover ? new Color(150, 196, 170) : CARD_LINE);
            g.setStroke(new BasicStroke(selectedCard ? 2.3f : 1.2f));
            g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 18, 18);
            g.dispose();
        }
    }

    /** The green confirmation button of the Koala windows. */
    private static final class ConfirmButton extends JButton {
        private static final long serialVersionUID = 1L;
        private boolean hovered;
        /** Initialize a Hebrew confirmation button. */
        private ConfirmButton(String text) {
            super(text);
            setFont(new Font("Dialog", Font.BOLD, 15));
            setForeground(Color.WHITE);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }
        /** Paint an accessible disabled state and a solid selection color. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(!isEnabled() ? new Color(186, 209, 196)
                    : getModel().isPressed() ? ACCENT_DARK : hovered ? ACCENT_HOVER : ACCENT);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** Paint the green title strip with a soft decoration. */
    private static final class GradientHeader extends JPanel {
        private static final long serialVersionUID = 1L;
        /** Fill the Koala green gradient, keeping high-contrast text. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(58, 140, 107), getWidth(), getHeight(), ACCENT_DARK));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setColor(new Color(255, 255, 255, 22));
            g.fillOval(getWidth() - 110, -80, 170, 170);
            g.fillOval(-60, getHeight() - 40, 140, 140);
            g.dispose();
        }
    }

    /** A player-colored koala on a light circle, so it stands out on the green header. */
    private static final class HaloIcon implements Icon {
        private final Icon inner;
        private final int size;
        private HaloIcon(Icon inner, int size) { this.inner = inner; this.size = size; }
        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }
        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(255, 255, 255, 235));
            g.fillOval(x, y, size, size);
            g.dispose();
            inner.paintIcon(c, graphics, x + (size - inner.getIconWidth()) / 2, y + (size - inner.getIconHeight()) / 2);
        }
    }

    /** Draw the grey koala of the main menu directly in Java, with no image files. */
    private static final class KoalaIcon implements Icon {
        private final int size;
        private KoalaIcon(int size) { this.size = size; }
        /** Return the icon width. */
        @Override public int getIconWidth() { return size; }
        /** Return the icon height. */
        @Override public int getIconHeight() { return size; }
        /** Paint koala ears, face, eyes and nose. */
        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            double scale = size / 80.0;
            g.translate(x, y);
            g.scale(scale, scale);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(255, 255, 255, 235));
            g.fillOval(0, 0, 80, 80);
            g.setColor(new Color(151, 168, 177));
            g.fillOval(7, 14, 28, 28);
            g.fillOval(45, 14, 28, 28);
            g.setColor(new Color(235, 182, 193));
            g.fillOval(13, 20, 16, 16);
            g.fillOval(51, 20, 16, 16);
            g.setColor(new Color(179, 193, 201));
            g.fillOval(17, 16, 46, 50);
            g.setColor(new Color(58, 78, 88));
            g.fillOval(29, 37, 5, 7);
            g.fillOval(46, 37, 5, 7);
            g.setColor(new Color(50, 67, 75));
            g.fillOval(34, 42, 12, 19);
            g.dispose();
        }
    }

    /** Display a green or red feedback card with a brief pulsing outline. */
    private static final class FeedbackPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final boolean correct;
        private int tick;
        /** Create the answer-feedback panel. */
        private FeedbackPanel(boolean correct, int steps) {
            this.correct = correct;
            setOpaque(false);
            setLayout(new BorderLayout(16, 0));
            setBorder(new EmptyBorder(26, 32, 26, 32));
            JLabel symbol = new JLabel(correct ? "✓" : "✕", SwingConstants.CENTER);
            symbol.setFont(new Font("Dialog", Font.BOLD, 32));
            symbol.setForeground(Color.WHITE);
            symbol.setOpaque(true);
            symbol.setBackground(correct ? GREEN : RED);
            symbol.setPreferredSize(new Dimension(62, 62));
            add(symbol, BorderLayout.WEST);
            JPanel words = new JPanel();
            words.setOpaque(false);
            words.setLayout(new BoxLayout(words, BoxLayout.Y_AXIS));
            JLabel title = textLabel(correct ? "תשובה נכונה!" : "תשובה שגויה", 24, Font.BOLD, INK);
            String movement = steps == 0 ? "הכלי לא זז" : (correct ? "מתקדמים " : "חוזרים ")
                    + stepsText(steps);
            JLabel explanation = textLabel(movement, 17, Font.BOLD, correct ? GREEN : RED);
            title.setAlignmentX(Component.RIGHT_ALIGNMENT);
            explanation.setAlignmentX(Component.RIGHT_ALIGNMENT);
            words.add(Box.createVerticalStrut(5));
            words.add(title);
            words.add(Box.createVerticalStrut(6));
            words.add(explanation);
            add(words, BorderLayout.EAST);
        }
        /** Advance the outline animation. */
        private void setTick(int value) { tick = value; repaint(); }
        /** Paint a short green/red pulse behind the feedback labels. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(30, 72, 58, 45));
            g.fillRoundRect(7, 10, getWidth() - 12, getHeight() - 16, 28, 28);
            g.setColor(Color.WHITE);
            g.fillRoundRect(4, 4, getWidth() - 12, getHeight() - 16, 25, 25);
            Color accent = correct ? GREEN : RED;
            float pulse = (float) (0.5 + 0.5 * Math.sin(tick * 0.55));
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(),
                    155 + Math.round(90 * pulse)));
            g.setStroke(new BasicStroke(2.5f + pulse * 1.5f));
            g.drawRoundRect(6, 6, getWidth() - 16, getHeight() - 20, 25, 25);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    // Iteration 3: admin-only UI. Existing player dialog logic is unchanged.
    /**
     * Administrator question-management UI (FR-55–FR-59).
     * The caller must authenticate the administrator before constructing this view.
     * The injected gateway is responsible for authorization, business validation and
     * persistence on every operation. No gameplay repository or database is modified here.
     */
    public static final class QuestionManagementView extends JPanel {
        /** Form data exchanged with the admin-only service; correctIndex is zero-based. */
        public record QuestionDraft(String topic, String text, List<String> options,
                                    QuestionLevel level, int correctIndex) {
            public QuestionDraft {
                options = List.copyOf(options);
            }
        }

        /** Administrative projection: never use this type in the player-facing question UI. */
        public record AdminQuestion(int id, QuestionDraft draft) { }

        /** Proposed integration contract. An adapter can delegate to the team's admin service. */
        public interface Gateway {
            List<AdminQuestion> getAllQuestions() throws Exception;
            void addQuestion(QuestionDraft draft) throws Exception;
            void updateQuestion(int id, QuestionDraft draft) throws Exception;
            void deleteQuestion(int id) throws Exception;
        }

        private enum Mode { VIEW, ADD, EDIT }
        private final Gateway gateway;
        private final BooleanSupplier confirmDelete;
        private final List<AdminQuestion> rows = new ArrayList<>();
        private final DefaultTableModel model = new DefaultTableModel(
                new String[]{"מזהה", "נושא", "שאלה", "רמת קושי", "תשובה נכונה"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return column == 0 ? Integer.class : String.class;
            }
        };
        private final JTable table = new JTable(model) {
            @Override public JToolTip createToolTip() {
                return managementTooltip(this);
            }
        };
        private final JTextField topic = detailField();
        private final JTextArea question = new JTextArea(5, 24);
        private final JTextField[] options = {
            detailField(), detailField(), detailField(), detailField()
        };
        private final JComboBox<QuestionLevel> level = new JComboBox<>(QuestionLevel.values());
        private final JComboBox<String> correct = new JComboBox<>(
                new String[]{"תשובה 1", "תשובה 2", "תשובה 3", "תשובה 4"});
        private final JLabel status = new JLabel(" ");
        private final JLabel editorTitle = new JLabel("פרטי השאלה");
        private final JButton add = button("הוספה", true);
        private final JButton edit = button("עריכה", false);
        private final JButton delete = button("מחיקה", false);
        private final JButton refresh = button("רענון", false);
        private final JButton save = button("שמירה", true);
        private final JButton cancel = button("ביטול", false);
        private final JButton back = button("חזרה", false);
        private Mode mode = Mode.VIEW;
        private Integer editingId;
        private boolean reloading;

        /** Construct on the Swing event-dispatch thread, after successful administrator login. */
        public QuestionManagementView(Gateway gateway, Runnable onBack) {
            this(gateway, onBack, null);
        }

        /** Test seam for confirmation without displaying a modal dialog. */
        QuestionManagementView(Gateway gateway, Runnable onBack, BooleanSupplier confirmation) {
            this.gateway = Objects.requireNonNull(gateway);
            Objects.requireNonNull(onBack);
            this.confirmDelete = confirmation != null ? confirmation :
                    () -> Dialogs.confirm(this, "מחיקת שאלה", "האם למחוק את השאלה שנבחרה?");
            setLayout(new BorderLayout(14, 14));
            setBorder(new EmptyBorder(24, 30, 20, 30));
            setOpaque(false);
            JLabel title = new JLabel("ניהול מאגר שאלות");
            title.setFont(Theme.font(28, true));
            title.setForeground(Theme.KOALA_PRIMARY_DARK);
            JPanel header = transparent(new BorderLayout(14, 10));
            header.add(title, BorderLayout.LINE_START);
            JPanel toolbar = transparent(new FlowLayout(FlowLayout.LEADING, 9, 0));
            for (JButton b : new JButton[]{add, edit, delete, refresh, back}) toolbar.add(b);
            header.add(toolbar, BorderLayout.LINE_END);
            add(header, BorderLayout.NORTH);

            table.setName("questionsTable");
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            styleTable();
            JScrollPane listPane = new JScrollPane(table);
            listPane.setColumnHeaderView(table.getTableHeader());
            listPane.setBorder(BorderFactory.createEmptyBorder());
            listPane.getViewport().setBackground(Color.WHITE);
            styleScrollPane(listPane, 34);
            JPanel listCard = new ManagementCard(new BorderLayout());
            listCard.add(listPane, BorderLayout.CENTER);
            listCard.setPreferredSize(new Dimension(700, 240));
            listCard.setMinimumSize(new Dimension(0, 105));

            JPanel editor = buildEditor();
            editor.setPreferredSize(new Dimension(700, 500));
            editor.setMinimumSize(new Dimension(0, 155));
            JSplitPane content = new JSplitPane(JSplitPane.VERTICAL_SPLIT, listCard, editor);
            content.setBorder(null);
            content.setOpaque(false);
            content.setBackground(Theme.KOALA_BORDER);
            content.setUI(new BasicSplitPaneUI() {
                @Override public BasicSplitPaneDivider createDefaultDivider() {
                    return new BasicSplitPaneDivider(this) {
                        @Override public void paint(Graphics g) {
                            g.setColor(Theme.KOALA_BACKGROUND);
                            g.fillRect(0, 0, getWidth(), getHeight());
                            g.setColor(Theme.KOALA_BORDER);
                            int x = Math.max(0, (getWidth() - 44) / 2);
                            g.fillRoundRect(x, Math.max(0, (getHeight() - 3) / 2),
                                    Math.min(44, getWidth()), 3, 3, 3);
                        }
                    };
                }
            });
            content.setBorder(null);
            content.setDividerSize(10);
            content.setContinuousLayout(true);
            content.setResizeWeight(0.32);
            add(content, BorderLayout.CENTER);
            status.setFont(Theme.font(14, true));
            status.setBorder(new EmptyBorder(1, 4, 1, 4));
            add(status, BorderLayout.SOUTH);
            applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            table.getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && !reloading && mode == Mode.VIEW) showSelection();
            });
            add.addActionListener(e -> startAdd());
            edit.addActionListener(e -> startEdit());
            delete.addActionListener(e -> removeSelected());
            refresh.addActionListener(e -> reload(selectedId()));
            save.addActionListener(e -> saveForm());
            cancel.addActionListener(e -> { setMode(Mode.VIEW); showSelection(); message("העריכה בוטלה.", false); });
            back.addActionListener(e -> onBack.run());
            reload(null);
        }

        /** Only the administrator view paints this background; the shared theme is unchanged. */
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setPaint(Theme.koalaBackgroundGradient(getWidth(), getHeight()));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
        }

        private void styleTable() {
            table.setFont(Theme.font(14, false));
            table.setRowHeight(34);
            table.setFillsViewportHeight(true);
            table.setBackground(Color.WHITE);
            table.setForeground(Theme.KOALA_TEXT);
            table.setSelectionBackground(Theme.KOALA_PRIMARY);
            table.setSelectionForeground(Color.WHITE);
            table.setGridColor(Theme.KOALA_BORDER);
            table.setShowVerticalLines(false);
            table.setShowHorizontalLines(true);
            table.setIntercellSpacing(new Dimension(0, 1));
            table.getTableHeader().setReorderingAllowed(false);
            table.getTableHeader().setPreferredSize(new Dimension(0, 39));

            javax.swing.table.DefaultTableCellRenderer header =
                    new javax.swing.table.DefaultTableCellRenderer() {
                        @Override public Component getTableCellRendererComponent(JTable t,
                                Object value, boolean selected, boolean focus, int row, int col) {
                            super.getTableCellRendererComponent(t, value, false, false, row, col);
                            setFont(Theme.font(14, true));
                            setForeground(Color.WHITE);
                            setBackground(Theme.KOALA_PRIMARY_DARK);
                            return this;
                        }
                    };
            header.setHorizontalAlignment(SwingConstants.CENTER);
            header.setFont(Theme.font(14, true));
            header.setForeground(Color.WHITE);
            header.setBackground(Theme.KOALA_PRIMARY_DARK);
            header.setOpaque(true);
            header.setBorder(new EmptyBorder(5, 9, 5, 9));
            table.getTableHeader().setDefaultRenderer(header);

            int[] widths = {65, 205, 440, 100, 290};
            for (int i = 0; i < widths.length; i++) {
                table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
                if (i == 0) table.getColumnModel().getColumn(i).setMaxWidth(85);
                if (i == 3) table.getColumnModel().getColumn(i).setMaxWidth(125);
                table.getColumnModel().getColumn(i).setCellRenderer(
                        new javax.swing.table.DefaultTableCellRenderer() {
                    @Override public Component getTableCellRendererComponent(JTable t,
                            Object value, boolean selected, boolean focus, int row, int col) {
                        super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                        setComponentOrientation(textOrientation(value == null ? "" : value.toString()));
                        setHorizontalAlignment(col == 0 || col == 3
                                ? SwingConstants.CENTER : SwingConstants.RIGHT);
                        setBorder(new EmptyBorder(0, 10, 0, 10));
                        setFont(Theme.font(14, col == 3));
                        setForeground(selected ? Color.WHITE : Theme.KOALA_TEXT);
                        setBackground(selected ? Theme.KOALA_PRIMARY
                                : row % 2 == 0 ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND);
                        if (!selected && col == 3) {
                            setForeground(switch (String.valueOf(value)) {
                                case "קלה" -> Theme.KOALA_PRIMARY_DARK;
                                case "בינונית" -> new Color(143, 91, 15);
                                case "קשה" -> Theme.KOALA_ERROR;
                                default -> Theme.KOALA_TEXT;
                            });
                        }
                        setToolTipText(tooltipText(value == null ? "" : value.toString()));
                        return this;
                    }
                });
            }
        }

        private JPanel buildEditor() {
            JPanel panel = new ManagementCard(new BorderLayout(8, 9));
            panel.setBorder(new EmptyBorder(14, 18, 12, 18));
            editorTitle.setFont(Theme.font(19, true));
            editorTitle.setForeground(Theme.KOALA_PRIMARY_DARK);
            panel.add(editorTitle, BorderLayout.NORTH);
            JPanel fields = new EditorFields();
            question.setLineWrap(true);
            question.setWrapStyleWord(true);
            topic.setName("topic");
            question.setName("question");
            level.setName("level");
            correct.setName("correct");

            styleTextField(topic);
            styleTextComponent(question);
            question.setRows(5);
            trackTextDirection(question);
            question.setMargin(new Insets(5, 9, 5, 9));
            JScrollPane questionPane = new JScrollPane(question);
            questionPane.setBorder(BorderFactory.createLineBorder(Theme.KOALA_BORDER));
            questionPane.getViewport().setBackground(Color.WHITE);
            questionPane.setPreferredSize(new Dimension(300, 130));
            questionPane.setMinimumSize(new Dimension(0, 130));
            questionPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            styleScrollPane(questionPane, 18);
            formRow(fields, 0, "נושא", topic);
            formRow(fields, 1, "נוסח השאלה", questionPane);
            for (int i = 0; i < options.length; i++) {
                options[i].setName("option" + i);
                styleTextField(options[i]);
                formRow(fields, i + 2, "תשובה " + (i + 1), options[i]);
            }

            styleCombo(level);
            styleCombo(correct);
            formRow(fields, 6, "רמת קושי", level);
            formRow(fields, 7, "תשובה נכונה", correct);
            // Extra space goes below the controls, not between them.
            GridBagConstraints filler = new GridBagConstraints();
            filler.gridy = 8;
            filler.weighty = 1;
            filler.gridwidth = 2;
            filler.fill = GridBagConstraints.VERTICAL;
            fields.add(Box.createVerticalGlue(), filler);

            JScrollPane editorPane = new JScrollPane(fields,
                    ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                    ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            editorPane.setBorder(null);
            editorPane.getViewport().setBackground(Color.WHITE);
            styleScrollPane(editorPane, 18);
            panel.add(editorPane, BorderLayout.CENTER);
            JPanel actions = transparent(new FlowLayout(FlowLayout.LEADING, 9, 0));
            actions.add(save);
            actions.add(cancel);
            panel.add(actions, BorderLayout.SOUTH);
            return panel;
        }

        private static void formRow(JPanel panel, int row, String label, JComponent field) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = row;
            c.gridx = 0;
            c.insets = new Insets(2, 5, 2, 10);
            c.anchor = GridBagConstraints.LINE_START;
            JLabel caption = new JLabel(label);
            caption.setFont(Theme.font(14, true));
            caption.setForeground(Theme.KOALA_TEXT);
            caption.setLabelFor(field instanceof JScrollPane pane
                    ? pane.getViewport().getView() : field);
            panel.add(caption, c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            panel.add(field, c);
        }

        private static void styleTextComponent(javax.swing.text.JTextComponent field) {
            field.setFont(Theme.font(14, false));
            field.setForeground(Theme.KOALA_TEXT);
            field.setCaretColor(Theme.KOALA_PRIMARY_DARK);
            field.setSelectionColor(Theme.KOALA_PRIMARY);
            field.setSelectedTextColor(Color.WHITE);
            field.setBackground(field.isEditable() ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND);
            field.addPropertyChangeListener("editable", e -> field.setBackground(
                    field.isEditable() ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND));
        }

        private static void styleTextField(JTextField field) {
            styleTextComponent(field);
            field.setColumns(24);
            field.setHorizontalAlignment(SwingConstants.RIGHT);
            trackTextDirection(field);
            field.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(Theme.KOALA_BORDER),
                    new EmptyBorder(4, 9, 4, 9)));
        }

        private static JTextField detailField() {
            JTextField field = new JTextField() {
                @Override public String getToolTipText(MouseEvent event) {
                    return tooltipText(getText());
                }
                @Override public JToolTip createToolTip() {
                    return managementTooltip(this);
                }
            };
            ToolTipManager.sharedInstance().registerComponent(field);
            return field;
        }

        /** Choose the base direction from the first strong character, without altering saved text. */
        private static ComponentOrientation textOrientation(String text) {
            return new Bidi(text == null ? "" : text, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT)
                    .baseIsLeftToRight() ? ComponentOrientation.LEFT_TO_RIGHT
                    : ComponentOrientation.RIGHT_TO_LEFT;
        }

        private static void refreshTextDirection(javax.swing.text.JTextComponent field) {
            ComponentOrientation direction = textOrientation(field.getText());
            if (field.getComponentOrientation().isLeftToRight() != direction.isLeftToRight()) {
                field.setComponentOrientation(direction);
            }
        }

        private static void trackTextDirection(javax.swing.text.JTextComponent field) {
            field.getDocument().addDocumentListener(new DocumentListener() {
                private void changed() {
                    // Recalculate after the document edit finishes; do not modify the data.
                    SwingUtilities.invokeLater(() -> refreshTextDirection(field));
                }
                @Override public void insertUpdate(DocumentEvent e) { changed(); }
                @Override public void removeUpdate(DocumentEvent e) { changed(); }
                @Override public void changedUpdate(DocumentEvent e) { changed(); }
            });
        }

        private static String tooltipText(String text) {
            return text == null || text.isBlank() ? null : text;
        }

        private static JToolTip managementTooltip(JComponent owner) {
            JToolTip tip = new ManagementTooltip();
            tip.setComponent(owner);
            return tip;
        }

        /** A local, wrapped tooltip with the same palette as the management screen. */
        private static final class ManagementTooltip extends JToolTip {
            private static final int WIDTH = 420;
            private static final int PAD = 10;

            private JTextArea content() {
                String text = getTipText() == null ? "" : getTipText();
                JTextArea area = new JTextArea(text);
                area.setFont(Theme.font(14, false));
                area.setForeground(Theme.KOALA_TEXT);
                area.setComponentOrientation(textOrientation(text));
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                area.setEditable(false);
                area.setOpaque(false);
                area.setBorder(null);
                area.setMargin(new Insets(0, 0, 0, 0));
                area.setSize(WIDTH - PAD * 2, 10000);
                return area;
            }

            @Override public Dimension getPreferredSize() {
                return new Dimension(WIDTH, content().getPreferredSize().height + PAD * 2);
            }

            @Override protected void paintBorder(Graphics g) { }

            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setColor(Theme.KOALA_ROW_BACKGROUND);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Theme.KOALA_BORDER);
                g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                JTextArea area = content();
                area.setSize(Math.max(1, getWidth() - PAD * 2), Math.max(1, getHeight() - PAD * 2));
                g.translate(PAD, PAD);
                area.paint(g);
                g.dispose();
            }
        }

        /** Style only the three scroll panes owned by this screen, not the shared Swing theme. */
        private static void styleScrollPane(JScrollPane pane, int unitIncrement) {
            JScrollBar bar = pane.getVerticalScrollBar();
            bar.setUI(new ManagementScrollBarUI());
            bar.setPreferredSize(new Dimension(13, 0));
            bar.setUnitIncrement(unitIncrement);
            pane.setWheelScrollingEnabled(true);
        }

        private static final class ManagementScrollBarUI extends BasicScrollBarUI {
            private JButton hiddenArrow() {
                JButton button = new JButton();
                Dimension zero = new Dimension(0, 0);
                button.setPreferredSize(zero);
                button.setMinimumSize(zero);
                button.setMaximumSize(zero);
                button.setFocusable(false);
                return button;
            }

            @Override protected JButton createDecreaseButton(int orientation) { return hiddenArrow(); }
            @Override protected JButton createIncreaseButton(int orientation) { return hiddenArrow(); }

            @Override protected Dimension getMinimumThumbSize() { return new Dimension(9, 28); }

            @Override protected void paintTrack(Graphics g, JComponent component, Rectangle bounds) {
                g.setColor(Theme.KOALA_ROW_BACKGROUND);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
                if (bounds.isEmpty() || !component.isEnabled()) return;
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(isThumbRollover() || isDragging ? Theme.KOALA_PRIMARY_DARK
                        : Theme.KOALA_PRIMARY);
                g.fillRoundRect(bounds.x + 3, bounds.y + 2, Math.max(1, bounds.width - 6),
                        Math.max(1, bounds.height - 4), 8, 8);
                g.dispose();
            }
        }

        private static void styleCombo(JComboBox<?> combo) {
            // Use theme colors even when the read-only combo is disabled by setMode().
            combo.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
                @Override public void paintCurrentValue(Graphics g, Rectangle bounds, boolean focus) {
                    @SuppressWarnings("unchecked")
                    ListCellRenderer<Object> renderer = (ListCellRenderer<Object>) comboBox.getRenderer();
                    Component value = renderer.getListCellRendererComponent(listBox,
                            comboBox.getSelectedItem(), -1, false, false);
                    value.setFont(comboBox.getFont());
                    value.setForeground(Theme.KOALA_TEXT);
                    value.setBackground(comboBox.isEnabled() ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND);
                    value.setEnabled(true);
                    currentValuePane.paintComponent(g, value, comboBox, bounds.x, bounds.y,
                            bounds.width, bounds.height, true);
                }
                @Override public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean focus) {
                    g.setColor(comboBox.isEnabled() ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND);
                    g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
                }
                @Override protected JButton createArrowButton() {
                    JButton arrow = new javax.swing.plaf.basic.BasicArrowButton(SwingConstants.SOUTH,
                            Theme.KOALA_ROW_BACKGROUND, Theme.KOALA_BORDER,
                            Theme.KOALA_PRIMARY_DARK, Theme.KOALA_BORDER);
                    arrow.setBorder(new EmptyBorder(0, 0, 0, 0));
                    return arrow;
                }
            });
            combo.setFont(Theme.font(14, false));
            combo.setForeground(Theme.KOALA_TEXT);
            combo.setBackground(Color.WHITE);
            combo.setBorder(BorderFactory.createLineBorder(Theme.KOALA_BORDER));
            combo.setRenderer(new DefaultListCellRenderer() {
                @Override public Component getListCellRendererComponent(JList<?> list, Object value,
                        int index, boolean selected, boolean focus) {
                    super.getListCellRendererComponent(list,
                            value instanceof QuestionLevel q ? levelLabel(q) : value,
                            index, selected, focus);
                    setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
                    setHorizontalAlignment(SwingConstants.RIGHT);
                    setBorder(new EmptyBorder(3, 8, 3, 8));
                    setForeground(selected && index >= 0 ? Color.WHITE : Theme.KOALA_TEXT);
                    setBackground(selected && index >= 0 ? Theme.KOALA_PRIMARY
                            : combo.isEnabled() ? Color.WHITE : Theme.KOALA_ROW_BACKGROUND);
                    setEnabled(true);
                    return this;
                }
            });
        }

        private static JPanel transparent(LayoutManager layout) {
            JPanel panel = new JPanel(layout);
            panel.setOpaque(false);
            return panel;
        }

        private static JButton button(String text, boolean primary) {
            return new ManagementButton(text, primary);
        }

        private static final class ManagementCard extends JPanel {
            ManagementCard(LayoutManager layout) {
                super(layout);
                setOpaque(false);
                setBorder(new EmptyBorder(10, 10, 10, 10));
            }

            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Color.WHITE);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g.setColor(Theme.KOALA_BORDER);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g.dispose();
            }
        }

        private static final class EditorFields extends JPanel implements Scrollable {
            EditorFields() {
                super(new GridBagLayout());
                setOpaque(false);
            }
            @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
                return 18;
            }
            @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
                return Math.max(18, visible.height - 18);
            }
            @Override public boolean getScrollableTracksViewportWidth() { return true; }
            @Override public boolean getScrollableTracksViewportHeight() { return false; }
        }

        private static final class ManagementButton extends JButton {
            private final boolean primary;

            ManagementButton(String text, boolean primary) {
                super(text);
                this.primary = primary;
                setFont(Theme.font(14, true));
                setForeground(primary ? Color.WHITE : "מחיקה".equals(text)
                        ? Theme.KOALA_ERROR : Theme.KOALA_PRIMARY_DARK);
                setContentAreaFilled(false);
                setOpaque(false);
                setBorderPainted(false);
                setFocusPainted(false);
                setBorder(new EmptyBorder(10, 17, 10, 17));
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setRolloverEnabled(true);
            }

            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = !isEnabled() ? Theme.KOALA_ROW_BACKGROUND
                        : primary ? (getModel().isPressed() || getModel().isRollover()
                                    ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_PRIMARY)
                        : getModel().isPressed() || getModel().isRollover()
                                    ? Theme.KOALA_BACKGROUND : Color.WHITE;
                g.setColor(fill);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g.setColor(primary && isEnabled() ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_BORDER);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                if (isFocusOwner() && isEnabled()) {
                    g.setColor(primary ? Color.WHITE : Theme.KOALA_PRIMARY);
                    g.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 10, 10);
                }
                g.dispose();
                super.paintComponent(graphics);
            }
        }

        private static String levelLabel(QuestionLevel value) {
            return switch (value) { case EASY -> "קלה"; case MEDIUM -> "בינונית"; case HARD -> "קשה"; };
        }

        private Integer selectedId() {
            int index = table.getSelectedRow();
            return index < 0 ? null : rows.get(table.convertRowIndexToModel(index)).id();
        }

        private AdminQuestion selectedQuestion() {
            int index = table.getSelectedRow();
            return index < 0 ? null : rows.get(table.convertRowIndexToModel(index));
        }

        private boolean reload(Integer selectedId) {
            try {
                List<AdminQuestion> latest = List.copyOf(gateway.getAllQuestions());
                reloading = true;
                table.clearSelection();
                model.setRowCount(0);
                rows.clear();
                rows.addAll(latest);
                for (AdminQuestion q : rows) {
                    QuestionDraft d = q.draft();
                    model.addRow(new Object[]{q.id(), d.topic(), d.text(), levelLabel(d.level()),
                            d.options().get(d.correctIndex())});
                }
                if (!rows.isEmpty()) {
                    int index = 0;
                    for (int i = 0; i < rows.size(); i++)
                        if (Objects.equals(rows.get(i).id(), selectedId)) index = i;
                    int visible = table.convertRowIndexToView(index);
                    table.setRowSelectionInterval(visible, visible);
                }
                message("נטענו " + rows.size() + " שאלות.", false);
                // Successful loading is already evident from the table.
                status.setVisible(false);
                return true;
            } catch (Exception ex) {
                // Clear administrative data on a failed refresh (including access denial).
                reloading = true;
                table.clearSelection();
                model.setRowCount(0);
                rows.clear();
                message("לא ניתן לטעון את השאלות. יש לבדוק הרשאה או לנסות שוב.", true);
                return false;
            } finally {
                reloading = false;
                setMode(Mode.VIEW);
                showSelection();
            }
        }

        private void setMode(Mode next) {
            mode = next;
            boolean editing = mode != Mode.VIEW;
            if (!editing) editingId = null;
            editorTitle.setText(switch (mode) {
                case VIEW -> "פרטי השאלה";
                case ADD -> "הוספת שאלה";
                case EDIT -> "עריכת שאלה";
            });
            topic.setEditable(editing);
            question.setEditable(editing);
            for (JTextField field : options) field.setEditable(editing);
            level.setEnabled(editing);
            correct.setEnabled(editing);
            save.setEnabled(editing);
            cancel.setEnabled(editing);
            table.setEnabled(!editing);
            add.setEnabled(!editing);
            refresh.setEnabled(!editing);
            back.setEnabled(!editing);
            edit.setEnabled(!editing && selectedId() != null);
            delete.setEnabled(!editing && selectedId() != null);
        }

        private void showSelection() {
            AdminQuestion selected = selectedQuestion();
            if (selected == null) clearForm();
            else fillForm(selected.draft());
            setMode(Mode.VIEW);
        }

        private void clearForm() {
            topic.setText("");
            question.setText("");
            for (JTextField field : options) field.setText("");
            level.setSelectedIndex(-1);
            correct.setSelectedIndex(-1);
        }

        private void fillForm(QuestionDraft d) {
            topic.setText(d.topic());
            question.setText(d.text());
            refreshTextDirection(topic);
            refreshTextDirection(question);
            topic.setCaretPosition(0);
            question.setCaretPosition(0);
            for (int i = 0; i < options.length; i++) {
                options[i].setText(d.options().get(i));
                refreshTextDirection(options[i]);
                options[i].setCaretPosition(0);
            }
            level.setSelectedItem(d.level());
            correct.setSelectedIndex(d.correctIndex());
        }

        private void startAdd() {
            clearForm();
            editingId = null;
            setMode(Mode.ADD);
            message("יש למלא את פרטי השאלה החדשה.", false);
        }

        private void startEdit() {
            AdminQuestion selected = selectedQuestion();
            if (selected == null) return;
            editingId = selected.id();
            fillForm(selected.draft());
            setMode(Mode.EDIT);
            message("ניתן לערוך את פרטי השאלה.", false);
        }

        private void saveForm() {
            if (mode == Mode.VIEW) return;
            List<String> answers = new ArrayList<>();
            for (JTextField field : options) answers.add(field.getText().strip());
            String t = topic.getText().strip();
            String q = question.getText().strip();
            QuestionLevel difficulty = (QuestionLevel) level.getSelectedItem();
            int index = correct.getSelectedIndex();
            String error = QuestionManagementValidator.validate(t, q, answers, difficulty, index);
            if (!error.isEmpty()) { message(error, true); return; }
            QuestionDraft draft = new QuestionDraft(t, q, answers, difficulty, index);
            try {
                Integer id = editingId;
                if (mode == Mode.ADD) gateway.addQuestion(draft);
                else gateway.updateQuestion(id, draft);
                if (reload(id)) message("השאלה נשמרה בהצלחה.", false);
                else message("השאלה נשמרה, אך רשימת השאלות לא נטענה.", true);
            } catch (Exception ex) {
                // Do not expose database details or credentials through the UI.
                message("לא ניתן לשמור את השאלה. יש לבדוק הרשאה או נתונים.", true);
            }
        }

        private void removeSelected() {
            Integer id = selectedId();
            if (id == null || !confirmDelete.getAsBoolean()) return;
            try {
                gateway.deleteQuestion(id);
                if (reload(null)) message("השאלה נמחקה בהצלחה.", false);
                else message("השאלה נמחקה, אך רשימת השאלות לא נטענה.", true);
            } catch (Exception ex) {
                message("לא ניתן למחוק את השאלה. יש לבדוק הרשאה או לנסות שוב.", true);
            }
        }

        private void message(String text, boolean error) {
            status.setForeground(error ? Theme.KOALA_ERROR : Theme.KOALA_PRIMARY_DARK);
            status.setText(text);
            status.setVisible(true);
        }
    }

    /** Client-side validation for the question management form (FR-59). */
    public static final class QuestionManagementValidator {
        private QuestionManagementValidator() { }

        /** Returns an error message for invalid input, or an empty string for valid input. */
        public static String validate(String topic, String text, List<String> options,
                                      QuestionLevel level, int correctIndex) {
            if (topic == null || topic.isBlank()) return "יש להזין נושא.";
            if (text == null || text.isBlank()) return "יש להזין נוסח שאלה.";
            if (options == null || options.size() != 4) return "נדרשות ארבע תשובות.";
            for (String option : options) {
                if (option == null || option.isBlank()) return "יש למלא את כל ארבע התשובות.";
            }
            if (level == null) return "יש לבחור רמת קושי.";
            if (correctIndex < 0 || correctIndex >= 4) return "יש לבחור תשובה נכונה אחת.";
            return "";
        }
    }
}
