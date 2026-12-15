package View;

import javax.swing.*;
import java.awt.*;

/** Shared layout for first-time setup and subsequent sign-ins. */
final class AdminForm extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JPanel fields = new JPanel(new GridBagLayout());
    private int row;

    AdminForm(String title, String subtitle) {
        super(new BorderLayout(0, 14));
        setBackground(Theme.KOALA_BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 18, 24));
        JPanel header = new JPanel(new GridLayout(2, 1, 0, 3));
        header.setOpaque(false);
        JLabel heading = Theme.label(title, 23, true);
        heading.setForeground(Theme.KOALA_PRIMARY_DARK);
        header.add(heading);
        JLabel detail = Theme.label(subtitle, 14, false);
        detail.setForeground(Theme.KOALA_TEXT);
        header.add(detail);
        add(header, BorderLayout.NORTH);
        fields.setBackground(Color.WHITE);
        fields.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.KOALA_BORDER),
                BorderFactory.createEmptyBorder(10, 18, 6, 18)));
        JScrollPane scroll = new JScrollPane(fields);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);
    }

    /** Leave room for the window frame and the taskbar on small or scaled screens. */
    @Override public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        GraphicsConfiguration screen = getGraphicsConfiguration();
        if (screen == null) return size;
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        Rectangle bounds = screen.getBounds();
        return fit(size, bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom);
    }

    static Dimension fit(Dimension size, int width, int height) {
        int extra = size.height > height - 64 ? 24 : 0;
        return new Dimension(Math.min(size.width + extra, Math.max(1, width - 32)),
                Math.min(size.height, Math.max(1, height - 64)));
    }

    private void line(JComponent item, int bottom) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = row++;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(0, 0, bottom, 0);
        fields.add(item, g);
    }

    void field(String label, JTextField input) {
        JLabel caption = Theme.label(label, 14, true);
        caption.setForeground(Theme.KOALA_TEXT);
        caption.setLabelFor(input);
        line(caption, 3);
        input.setColumns(27);
        input.setFont(Theme.font(15, false));
        input.setHorizontalAlignment(SwingConstants.RIGHT);
        input.setSelectionColor(Theme.KOALA_PRIMARY);
        input.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.KOALA_BORDER),
                BorderFactory.createEmptyBorder(6, 9, 6, 9)));
        input.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent event) {
                fields.scrollRectToVisible(input.getBounds());
            }
        });
        line(input, 10);
    }

    void setupHint(String location) {
        line(Theme.label("העתיקו את הקוד מהשורה השנייה בקובץ הבא", 13, false), 3);
        JTextArea path = new JTextArea(location, 2, 26);
        path.setLineWrap(true);
        path.setWrapStyleWord(false);
        path.setMargin(new Insets(3, 5, 3, 5));
        // Keep file paths left-to-right when the parent applies Hebrew orientation.
        path.setEditable(false);
        path.setBackground(Theme.KOALA_ROW_BACKGROUND);
        path.setFont(Theme.font(13, false));
        path.addPropertyChangeListener("componentOrientation", e -> {
            if (!path.getComponentOrientation().isLeftToRight())
                path.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        });
        path.setToolTipText(location);
        path.setCaretPosition(0);
        path.getAccessibleContext().setAccessibleName("מיקום קובץ ההגדרה");
        line(path, 8);
    }

    void actions(JLabel error, JButton primary, JButton cancel) {
        error.setForeground(Theme.KOALA_ERROR);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(error, BorderLayout.NORTH);
        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        buttons.setOpaque(false);
        primary.setBackground(Theme.KOALA_PRIMARY);
        cancel.setForeground(Theme.KOALA_PRIMARY_DARK);
        for (JButton b : new JButton[]{primary, cancel}) {
            b.setFocusPainted(true);
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(b == primary ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_BORDER),
                    BorderFactory.createEmptyBorder(10, 18, 10, 18)));
            buttons.add(b);
        }
        footer.add(buttons, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
    }
}
