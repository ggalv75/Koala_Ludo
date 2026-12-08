package View;

import Model.GameHistoryEntry;
import Model.GameRules;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Game history screen (SRS FR-52, FR-53): every saved game with all the schema fields,
 * newest first, read only. Loading the file is the Controller's job; this screen only shows
 * the games and the message it is given.
 */
public final class HistoryView extends JPanel {
    private static final long serialVersionUID = 1L;

    /** Column titles, in the order of the CSV schema (FR-51). */
    static final String[] COLUMNS = {"מס' משחק", "רמת קושי", "תאריך ושעת סיום",
            "מקום 1", "מקום 2", "מקום 3", "מקום 4", "משך המשחק"};

    private final JTable table;
    private final JLabel message;

    /**
     * @param entries games to show, already newest first
     * @param notice  message under the title (no games, damaged rows, read error), or null for none
     * @param onBack  action of the "back to main menu" button
     */
    public HistoryView(List<GameHistoryEntry> entries, String notice, Runnable onBack) {
        setLayout(new BorderLayout());
        setBackground(Theme.KOALA_BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(24, 32, 24, 32));

        JPanel card = Theme.card(new BorderLayout(0, 14));
        JLabel title = Theme.label("היסטוריית משחקים", 28, true);
        title.setForeground(Theme.KOALA_TEXT);
        title.setHorizontalAlignment(SwingConstants.CENTER);

        message = Theme.label(notice == null ? "" : notice, 15, false);
        message.setName("history-message");
        message.setForeground(Theme.KOALA_MUTED);
        message.setHorizontalAlignment(SwingConstants.CENTER);
        message.setVisible(notice != null && !notice.isBlank());

        JPanel top = new JPanel(new GridLayout(0, 1, 0, 6));
        top.setOpaque(false);
        top.add(title);
        top.add(message);
        card.add(top, BorderLayout.NORTH);

        table = new JTable(buildModel(entries));
        table.setName("history-table");
        styleTable(table);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.KOALA_BORDER));
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.setVisible(!entries.isEmpty());
        card.add(scroll, BorderLayout.CENTER);

        JButton back = Theme.button("חזרה למסך הפתיחה", true);
        back.setName("history-back");
        back.setBackground(Theme.KOALA_PRIMARY);
        back.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.KOALA_PRIMARY_DARK),
                BorderFactory.createEmptyBorder(10, 20, 10, 20)));
        back.addActionListener(e -> onBack.run());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER));
        bottom.setOpaque(false);
        bottom.add(back);
        card.add(bottom, BorderLayout.SOUTH);

        add(card, BorderLayout.CENTER);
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

    /** Centered cells, larger rows and a Koala-green header. */
    private static void styleTable(JTable table) {
        table.setFont(Theme.font(14, false));
        table.setRowHeight(30);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(false);
        table.setRowSelectionAllowed(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setGridColor(Theme.KOALA_BORDER);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setFont(Theme.font(14, true));
        table.getTableHeader().setBackground(Theme.KOALA_PRIMARY);
        table.getTableHeader().setForeground(Color.WHITE);
        DefaultTableCellRenderer centered = new DefaultTableCellRenderer();
        centered.setHorizontalAlignment(SwingConstants.CENTER);
        table.setDefaultRenderer(Object.class, centered);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(centered);
        }
        table.getColumnModel().getColumn(0).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
    }
}
