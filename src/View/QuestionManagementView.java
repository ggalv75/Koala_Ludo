package View;

import Model.QuestionLevel;
import Model.QuestionManagementService.RuleViolation;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.text.Bidi;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Administrator question-management UI (FR-55–FR-59).
 * The caller must authenticate the administrator before constructing this view.
 * The injected gateway is responsible for authorization, business validation and
 * persistence on every operation. No gameplay repository or database is modified here.
 */
public class QuestionManagementView extends JPanel {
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
        } catch (RuleViolation violation) {
            // Only explicitly recognized business-rule messages are safe to display.
            message(switch (violation.reason()) {
                case DUPLICATE_ANSWERS -> "כל ארבע התשובות חייבות להיות שונות זו מזו.";
                case LAST_QUESTION_AT_LEVEL -> "לא ניתן לשנות את רמת הקושי של השאלה האחרונה ברמה. יש להשאיר לפחות שאלה אחת בכל רמת קושי.";
            }, true);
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
        } catch (RuleViolation violation) {
            if (violation.reason() == RuleViolation.Reason.LAST_QUESTION_AT_LEVEL) {
                message("לא ניתן למחוק את השאלה האחרונה ברמת קושי זו. יש להשאיר לפחות שאלה אחת בכל רמת קושי.", true);
            } else {
                message("לא ניתן למחוק את השאלה. יש לבדוק הרשאה או לנסות שוב.", true);
            }
        } catch (Exception ex) {
            message("לא ניתן למחוק את השאלה. יש לבדוק הרשאה או לנסות שוב.", true);
        }
    }

    private void message(String text, boolean error) {
        status.setForeground(error ? Theme.KOALA_ERROR : Theme.KOALA_PRIMARY_DARK);
        status.setText(text);
        status.setVisible(true);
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
            Set<String> unique = new HashSet<>();
            for (String option : options) {
                if (!unique.add(option.strip())) return "כל ארבע התשובות חייבות להיות שונות זו מזו.";
            }
            if (level == null) return "יש לבחור רמת קושי.";
            if (correctIndex < 0 || correctIndex >= 4) return "יש לבחור תשובה נכונה אחת.";
            return "";
        }
    }
}
