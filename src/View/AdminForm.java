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
        add(fields, BorderLayout.CENTER);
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
        line(input, 10);
    }

    void setupHint(String location) {
        line(Theme.label("העתיקו את הקוד מהשורה השנייה בקובץ הבא", 13, false), 3);
        JTextField path = new JTextField(location, 26);
        path.setEditable(false);
        path.setBackground(Theme.KOALA_ROW_BACKGROUND);
        path.setFont(Theme.font(13, false));
        path.setHorizontalAlignment(SwingConstants.LEFT);
        path.setToolTipText(location);
        path.setCaretPosition(0);
        path.getAccessibleContext().setAccessibleName("מיקום קובץ ההגדרה");
        line(path, 8);
    }

    void actions(JLabel error, JButton primary, JButton cancel) {
        error.setForeground(Theme.KOALA_ERROR);
        line(error, 4);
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
        add(buttons, BorderLayout.SOUTH);
    }
}
