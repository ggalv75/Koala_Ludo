package View;

import Model.Difficulty;
import Model.GameHistoryEntry;
import Model.GameRules;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * Game history screen (SRS FR-52, FR-53): every saved game with all the schema fields,
 * newest first, read only. Loading the file is the Controller's job; this screen only shows
 * the games and the message it is given.
 *
 * <p>The screen uses the main menu's look (Koala gradient, rounded white card, rounded green
 * button), so moving between the menu and the history feels like one application.
 */
public final class HistoryView extends JPanel {
    private static final long serialVersionUID = 1L;

    /** Column titles, in the order of the CSV schema (FR-51). */
    static final String[] COLUMNS = {"מס' משחק", "רמת קושי", "תאריך ושעת סיום",
            "מקום 1", "מקום 2", "מקום 3", "מקום 4", "משך המשחק"};

    /** Subtitle that tells the player whose games these are (the history is kept per computer). */
    static final String SUBTITLE = "המשחקים שהסתיימו במחשב הזה, מהחדש לישן";

    private static final Color ROW_ALTERNATE = Theme.KOALA_ROW_BACKGROUND;
    private static final Color ROW_SELECTED = new Color(220, 239, 228);

    private final JTable table;
    private final JLabel message;

    /**
     * @param entries games to show, already newest first
     * @param notice  message under the title (no games, damaged rows, read error), or null for none
     * @param onBack  action of the "back to main menu" button
     */
    public HistoryView(List<GameHistoryEntry> entries, String notice, Runnable onBack) {
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Theme.KOALA_BACKGROUND);
        setBorder(new EmptyBorder(26, 44, 22, 44));

        RoundedCard card = new RoundedCard(new BorderLayout(0, 16));
        card.setBorder(new EmptyBorder(24, 30, 26, 30));

        message = Theme.label(notice == null ? "" : notice, 15, false);
        message.setName("history-message");
        message.setForeground(Theme.KOALA_MUTED);
        message.setHorizontalAlignment(SwingConstants.CENTER);
        message.setVisible(notice != null && !notice.isBlank());

        card.add(buildHeader(entries.size(), entries.isEmpty() ? null : message), BorderLayout.NORTH);

        table = new JTable(buildModel(entries));
        table.setName("history-table");
        styleTable(table);
        if (entries.isEmpty()) {
            card.add(buildEmptyState(message), BorderLayout.CENTER);
        } else {
            JScrollPane scroll = new JScrollPane(table);
            scroll.setBorder(BorderFactory.createLineBorder(Theme.KOALA_BORDER));
            scroll.getViewport().setBackground(Color.WHITE);
            card.add(scroll, BorderLayout.CENTER);
        }

        RoundButton back = new RoundButton("חזרה למסך הפתיחה");
        back.setName("history-back");
        back.addActionListener(e -> onBack.run());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        bottom.setOpaque(false);
        bottom.add(back);
        card.add(bottom, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
    }

    /** Title, subtitle with the number of games, and the notice when there are games to show. */
    private static JPanel buildHeader(int games, JLabel notice) {
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));

        JLabel title = Theme.label("היסטוריית משחקים", 30, true);
        title.setForeground(Theme.KOALA_TEXT);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        String count = games == 0 ? "" : "   •   " + (games == 1 ? "משחק אחד" : games + " משחקים");
        JLabel subtitle = Theme.label(SUBTITLE + count, 14, true);
        subtitle.setName("history-subtitle");
        subtitle.setForeground(Theme.KOALA_MUTED);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        header.add(title);
        header.add(Box.createVerticalStrut(6));
        header.add(subtitle);
        if (notice != null) {
            notice.setAlignmentX(Component.CENTER_ALIGNMENT);
            header.add(Box.createVerticalStrut(8));
            header.add(notice);
        }
        return header;
    }

    /** Centered koala, the notice and a hint, shown instead of an empty table. */
    private static JPanel buildEmptyState(JLabel notice) {
        JPanel empty = new JPanel(new GridBagLayout());
        empty.setOpaque(false);
        JPanel column = new JPanel();
        column.setOpaque(false);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));

        JLabel koala = new JLabel(KoalaPiecePainter.icon(Model.PlayerColor.GREEN, 76));
        koala.setAlignmentX(Component.CENTER_ALIGNMENT);
        notice.setFont(Theme.font(19, true));
        notice.setForeground(Theme.KOALA_TEXT);
        notice.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = Theme.label("כל משחק שמסתיים נשמר כאן אוטומטית.", 15, false);
        hint.setForeground(Theme.KOALA_MUTED);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);

        column.add(koala);
        column.add(Box.createVerticalStrut(14));
        column.add(notice);
        column.add(Box.createVerticalStrut(6));
        column.add(hint);
        empty.add(column);
        return empty;
    }

    /** The message shown above the table (for tests). */
    String messageText() { return message.isVisible() ? message.getText() : ""; }

    /** Number of games in the table (for tests). */
    int rowCount() { return table.getRowCount(); }

    /** The text in the given cell (for tests). */
    Object valueAt(int row, int column) { return table.getValueAt(row, column); }

    /** True when the user can change a cell; always false, the history is read only (FR-52). */
    boolean isCellEditable(int row, int column) { return table.isCellEditable(row, column); }

    /** One table row per saved game, all cells read only. */
    private static DefaultTableModel buildModel(List<GameHistoryEntry> entries) {
        DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
            private static final long serialVersionUID = 1L;

            /** The history is shown for viewing only. */
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        for (GameHistoryEntry entry : entries) {
            Object[] row = new Object[COLUMNS.length];
            row[0] = entry.gameId();
            row[1] = entry.difficulty().displayName();
            row[2] = entry.formattedTimestamp().replace(';', ' ');
            for (int place = 1; place <= GameRules.MAX_PLAYERS; place++) {
                String name = entry.nameAt(place);
                row[2 + place] = name.isEmpty() ? "-" : name;
            }
            row[7] = entry.formattedDuration();
            model.addRow(row);
        }
        return model;
    }

    /** Centered cells, roomy striped rows and a Koala-green header. */
    private static void styleTable(JTable table) {
        table.setFont(Theme.font(14, false));
        table.setForeground(Theme.KOALA_TEXT);
        table.setRowHeight(34);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(false);
        table.setRowSelectionAllowed(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setShowVerticalLines(false);
        table.setGridColor(Theme.KOALA_BORDER);
        table.setIntercellSpacing(new Dimension(0, 1));

        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setResizingAllowed(false);
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 38));
        DefaultTableCellRenderer headerRenderer = new DefaultTableCellRenderer();
        headerRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        headerRenderer.setBackground(Theme.KOALA_PRIMARY);
        headerRenderer.setForeground(Color.WHITE);
        headerRenderer.setFont(Theme.font(14, true));
        headerRenderer.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.KOALA_PRIMARY_DARK));
        header.setDefaultRenderer((t, value, selected, focus, row, column) -> {
            JLabel label = (JLabel) headerRenderer.getTableCellRendererComponent(t, value, false, false, row, column);
            label.setFont(Theme.font(14, true));
            label.setBackground(Theme.KOALA_PRIMARY);
            label.setForeground(Color.WHITE);
            return label;
        });

        HistoryCellRenderer cells = new HistoryCellRenderer();
        table.setDefaultRenderer(Object.class, cells);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(cells);
        }
        table.getColumnModel().getColumn(0).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
    }

    /** Striped rows, a bold winner column and a colored difficulty, like the question squares. */
    private static final class HistoryCellRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;

        HistoryCellRenderer() {
            setHorizontalAlignment(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            setBorder(new EmptyBorder(0, 6, 0, 6));
            setBackground(selected ? ROW_SELECTED : row % 2 == 1 ? ROW_ALTERNATE : Color.WHITE);
            setFont(Theme.font(14, column == 3));
            setForeground(column == 1 ? difficultyColor(String.valueOf(value)) : Theme.KOALA_TEXT);
            return this;
        }

        /** Darker shades of the board colors of the levels, and purple for Extreme. */
        private static Color difficultyColor(String displayName) {
            if (displayName.equals(Difficulty.EASY.displayName())) return new Color(36, 128, 72);
            if (displayName.equals(Difficulty.MEDIUM.displayName())) return new Color(176, 120, 0);
            if (displayName.equals(Difficulty.HARD.displayName())) return new Color(190, 48, 48);
            if (displayName.equals(Difficulty.EXTREME.displayName())) return new Color(112, 52, 168);
            return Theme.KOALA_TEXT;
        }
    }

    /** Same background as the main menu: gradient with soft decorative circles. */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        g2.setPaint(Theme.koalaBackgroundGradient(w, h));
        g2.fillRect(0, 0, w, h);
        g2.setColor(new Color(107, 170, 130, 28));
        g2.fillOval(-140, -130, 430, 430);
        g2.fillOval(w - 290, h - 290, 430, 430);
        g2.setColor(new Color(255, 255, 255, 75));
        g2.fillOval(w - 240, -100, 310, 310);
        g2.dispose();
    }

    /** White rounded card with a soft shadow, as on the main menu. */
    private static final class RoundedCard extends JPanel {
        private static final long serialVersionUID = 1L;

        RoundedCard(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(new Color(30, 72, 58, 18));
            g2.fillRoundRect(6, 9, w - 12, h - 10, 34, 34);
            g2.setColor(Color.WHITE);
            g2.fillRoundRect(2, 2, w - 6, h - 10, 34, 34);
            g2.setColor(new Color(223, 235, 227));
            g2.drawRoundRect(2, 2, w - 7, h - 11, 34, 34);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Rounded green button with hover and pressed states, like "new game" on the main menu. */
    private static final class RoundButton extends JButton {
        private static final long serialVersionUID = 1L;
        private boolean hovered;

        RoundButton(String text) {
            super(text);
            setFont(Theme.font(16, true));
            setForeground(Color.WHITE);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setBorder(new EmptyBorder(12, 36, 12, 36));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }

                @Override
                public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isPressed() ? Theme.KOALA_PRIMARY_DARK
                    : hovered ? new Color(47, 130, 99) : Theme.KOALA_PRIMARY);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
