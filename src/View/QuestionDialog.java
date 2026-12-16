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

    /**
     * Compatibility entry point for the existing Controller and gateway.
     * The actual administrator screen is implemented in View.QuestionManagementView.
     */
    public static final class QuestionManagementView extends View.QuestionManagementView {
        private static final long serialVersionUID = 1L;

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

        public QuestionManagementView(Gateway gateway, Runnable onBack) {
            this(gateway, onBack, null);
        }

        QuestionManagementView(Gateway gateway, Runnable onBack, BooleanSupplier confirmation) {
            super(adapt(gateway), onBack, confirmation);
        }

        private static View.QuestionManagementView.Gateway adapt(Gateway gateway) {
            Objects.requireNonNull(gateway);
            return new View.QuestionManagementView.Gateway() {
                @Override
                public List<View.QuestionManagementView.AdminQuestion> getAllQuestions() throws Exception {
                    return gateway.getAllQuestions().stream()
                            .map(row -> new View.QuestionManagementView.AdminQuestion(
                                    row.id(), toCurrent(row.draft())))
                            .toList();
                }

                @Override
                public void addQuestion(View.QuestionManagementView.QuestionDraft draft) throws Exception {
                    gateway.addQuestion(toLegacy(draft));
                }

                @Override
                public void updateQuestion(int id, View.QuestionManagementView.QuestionDraft draft)
                        throws Exception {
                    gateway.updateQuestion(id, toLegacy(draft));
                }

                @Override
                public void deleteQuestion(int id) throws Exception {
                    gateway.deleteQuestion(id);
                }
            };
        }

        private static View.QuestionManagementView.QuestionDraft toCurrent(QuestionDraft draft) {
            return new View.QuestionManagementView.QuestionDraft(draft.topic(), draft.text(),
                    draft.options(), draft.level(), draft.correctIndex());
        }

        private static QuestionDraft toLegacy(View.QuestionManagementView.QuestionDraft draft) {
            return new QuestionDraft(draft.topic(), draft.text(), draft.options(),
                    draft.level(), draft.correctIndex());
        }
    }

    /** Preserve the existing validation entry point for callers of the original class. */
    public static final class QuestionManagementValidator {
        private QuestionManagementValidator() { }

        public static String validate(String topic, String text, List<String> options,
                                      QuestionLevel level, int correctIndex) {
            return View.QuestionManagementView.QuestionManagementValidator.validate(
                    topic, text, options, level, correctIndex);
        }
    }
}
