package View;

import javax.swing.*;
import java.awt.*;

/**
 * Displays a short introduction before each Extreme game.
 * The dialog explains the additional mechanics without changing game state.
 */
public final class ExtremeWelcomeDialog {

    private static final Color GOLD = new Color(232, 189, 85);
    private static final Color GOLD_DARK = new Color(89, 67, 19);
    private static final Color BACKGROUND = new Color(232, 244, 236);

    private ExtremeWelcomeDialog() { }

    /** Show the modal introduction before the game clock starts. */
    public static void show(Window owner) {
        JDialog dialog = new JDialog(owner, "ברוכים הבאים לרמת אקסטרים",
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(BACKGROUND);
        content.setBorder(BorderFactory.createEmptyBorder(22, 24, 22, 24));

        JLabel title = Theme.label("ברוכים הבאים לרמת אקסטרים", 25, true);
        title.setForeground(Theme.KOALA_PRIMARY_DARK);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(6));

        JLabel subtitle = Theme.label(
                "רמה חדשה. יותר אפשרויות. יותר אסטרטגיה.", 15, false);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(subtitle);
        content.add(Box.createVerticalStrut(20));

        content.add(createInfoCard(
                "100 מטבעות",
                "כל שחקן מתחיל עם 100 מטבעות ויכול לצבור מטבעות במהלך המשחק."));
        content.add(Box.createVerticalStrut(10));

        content.add(createInfoCard(
                "חנות הקלפים",
                "ניתן לרכוש קלף אחד בכל תור מלא. לכל קלף תנאי רכישה ותוקף משלו."));
        content.add(Box.createVerticalStrut(10));

        content.add(createInfoCard(
                "נחשים וסולמות",
                "נחיתה על נחש או סולם עשויה להחזיר אתכם לאחור או לקדם אתכם במסלול."));
        content.add(Box.createVerticalStrut(16));

        JLabel reminder = Theme.label(
                "אל תשכחו לבקר בחנות הקלפים בסרגל העליון!", 15, true);
        reminder.setOpaque(true);
        reminder.setBackground(GOLD);
        reminder.setForeground(GOLD_DARK);
        reminder.setHorizontalAlignment(SwingConstants.CENTER);
        reminder.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 10));
        reminder.setAlignmentX(Component.CENTER_ALIGNMENT);
        reminder.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        content.add(reminder);
        content.add(Box.createVerticalStrut(16));

        JButton start = new JButton("בואו נשחק!") {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isPressed()
                        ? Theme.KOALA_PRIMARY_DARK
                        : getModel().isRollover()
                        ? new Color(47, 130, 99)
                        : Theme.KOALA_PRIMARY);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                if (isFocusOwner()) {
                    g2.setColor(Color.WHITE);
                    g2.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 10, 10);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };

        start.setFont(Theme.font(17, true));
        start.setForeground(Color.WHITE);
        start.setContentAreaFilled(false);
        start.setBorderPainted(false);
        start.setFocusPainted(false);
        start.setOpaque(false);
        start.setRolloverEnabled(true);
        start.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        start.setAlignmentX(Component.CENTER_ALIGNMENT);
        start.setPreferredSize(new Dimension(220, 44));
        start.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        start.addActionListener(e -> dialog.dispose());
        content.add(start);

        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(start);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    /** Create a compact information card using the shared Koala palette. */
    private static JPanel createInfoCard(String title, String description) {
        JPanel card = new JPanel(new BorderLayout(0, 6)) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.setColor(Theme.KOALA_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.dispose();
                super.paintComponent(g);
            }
        };

        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel heading = Theme.label(title, 17, true);
        heading.setForeground(Theme.KOALA_PRIMARY_DARK);
        heading.setHorizontalAlignment(SwingConstants.RIGHT);

        JTextArea body = new JTextArea(description);
        body.setFont(Theme.font(14, false));
        body.setForeground(Theme.KOALA_TEXT);
        body.setEditable(false);
        body.setFocusable(false);
        body.setOpaque(false);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        body.setBorder(BorderFactory.createEmptyBorder());
        body.setColumns(36);
        body.setRows(2);

        card.add(heading, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE,
                card.getPreferredSize().height));

        return card;
    }
}