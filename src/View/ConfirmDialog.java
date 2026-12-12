package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;

/**
 * Yes/No confirmation window in the Koala look (same gradient, frame and buttons as the rules
 * dialog), used instead of the default Swing {@link JOptionPane} for actions that lose data.
 *
 * <p>The safe answer ("no") is the default: Enter, Escape and closing the window all keep the
 * current state, so a destructive action only happens after an explicit click on "yes".
 */
public final class ConfirmDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    /** Component names, so tests can find the buttons. */
    public static final String YES_NAME = "confirm-yes";
    public static final String NO_NAME = "confirm-no";
    public static final String CLOSE_NAME = "confirm-close";

    private static final Color ACCENT = Theme.KOALA_PRIMARY;
    private static final Color ACCENT_HOVER = new Color(47, 130, 99);
    private static final Color SOFT_ACCENT = new Color(225, 243, 232);
    private static final Color TEXT = Theme.KOALA_PRIMARY_DARK;
    private static final Color MUTED = new Color(75, 98, 90);
    private static final Color BORDER = new Color(205, 225, 212);
    private static final Color CARD_SURFACE = new Color(251, 254, 252);
    private static final Color FRAME = new Color(43, 52, 48);
    private static final int WIDTH = 440;

    private boolean confirmed;

    /** Build the modal window over the given owner. */
    ConfirmDialog(Window owner, String title, String message, String yesText, String noText) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setContentPane(buildContent(title, message, yesText, noText));
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /** Show the window, wait for an answer and return true only if the user chose "yes". */
    public static boolean show(Component parent, String title, String message,
                               String yesText, String noText) {
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        ConfirmDialog dialog = new ConfirmDialog(owner, title, message, yesText, noText);
        dialog.setVisible(true);
        return dialog.isConfirmed();
    }

    /** True once the user pressed "yes". */
    public boolean isConfirmed() {
        return confirmed;
    }

    /** Record the answer and close the window. */
    private void answer(boolean yes) {
        confirmed = yes;
        dispose();
    }

    /** Gradient background with header, message card and buttons. */
    private JPanel buildContent(String title, String message, String yesText, String noText) {
        JPanel root = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(Theme.koalaBackgroundGradient(getWidth(), getHeight()));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        root.setBorder(BorderFactory.createLineBorder(FRAME, 2));
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        root.add(buildHeader(title), BorderLayout.NORTH);
        root.add(buildMessage(message), BorderLayout.CENTER);
        root.add(buildButtons(yesText, noText), BorderLayout.SOUTH);
        return root;
    }

    /** Icon, title and the small close button. */
    private JPanel buildHeader(String title) {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        header.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER), new EmptyBorder(16, 20, 16, 14)));

        JPanel titleRow = new JPanel(new BorderLayout(12, 0));
        titleRow.setOpaque(false);
        titleRow.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        titleRow.add(new QuestionMark(), BorderLayout.LINE_START);
        titleRow.add(rightLabel(title, 20, true, TEXT), BorderLayout.CENTER);
        header.add(titleRow, BorderLayout.CENTER);

        JButton close = new JButton("×");
        close.setName(CLOSE_NAME);
        close.setFont(Theme.font(25, false));
        close.setForeground(MUTED);
        close.setFocusPainted(false);
        close.setContentAreaFilled(false);
        close.setBorder(new EmptyBorder(0, 8, 0, 8));
        close.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        close.addActionListener(e -> answer(false));
        header.add(close, BorderLayout.LINE_END);
        return header;
    }

    /** The question inside a rounded white card. */
    private JPanel buildMessage(String message) {
        JLabel text = new JLabel("<html><div dir='rtl' style='text-align:right; width:"
                + (WIDTH - 110) + "px'>" + Dialogs.escape(message).replace("\n", "<br>")
                + "</div></html>");
        text.setName("confirm-message");
        text.setFont(Theme.font(15, false));
        text.setForeground(TEXT);
        text.setHorizontalAlignment(SwingConstants.RIGHT);
        text.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        RoundedCard card = new RoundedCard();
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(16, 18, 16, 18));
        card.add(text, BorderLayout.CENTER);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(18, 20, 6, 20));
        wrapper.add(card, BorderLayout.CENTER);
        return wrapper;
    }

    /** "Yes" as the filled green button, "no" as the outlined one; "no" is the default. */
    private JPanel buildButtons(String yesText, String noText) {
        KoalaButton yes = new KoalaButton(yesText, true);
        yes.setName(YES_NAME);
        yes.addActionListener(e -> answer(true));
        KoalaButton no = new KoalaButton(noText, false);
        no.setName(NO_NAME);
        no.addActionListener(e -> answer(false));

        getRootPane().setDefaultButton(no);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "cancelConfirm");
        getRootPane().getActionMap().put("cancelConfirm", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                answer(false);
            }
        });

        JPanel buttons = new JPanel(new GridLayout(1, 2, 12, 0));
        buttons.setOpaque(false);
        buttons.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        buttons.setBorder(new EmptyBorder(12, 20, 18, 20));
        buttons.add(yes);
        buttons.add(no);
        return buttons;
    }

    /** Create a right-aligned label. */
    private static JLabel rightLabel(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text, SwingConstants.RIGHT);
        label.setFont(Theme.font(size, bold));
        label.setForeground(color);
        label.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        return label;
    }

    /** Rounded "?" badge shown next to the title. */
    private static final class QuestionMark extends JComponent {
        private static final long serialVersionUID = 1L;

        QuestionMark() {
            setPreferredSize(new Dimension(42, 42));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(SOFT_ACCENT);
            g2.fillRoundRect(1, 1, 40, 40, 13, 13);
            g2.setColor(BORDER);
            g2.drawRoundRect(1, 1, 40, 40, 13, 13);
            g2.setColor(ACCENT);
            g2.setFont(Theme.font(22, true));
            FontMetrics metrics = g2.getFontMetrics();
            int x = (getWidth() - metrics.stringWidth("?")) / 2;
            int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            g2.drawString("?", x, y);
            g2.dispose();
        }
    }

    /** Rounded white card with a green side stripe, like the rule cards. */
    private static final class RoundedCard extends JPanel {
        private static final long serialVersionUID = 1L;

        RoundedCard() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(CARD_SURFACE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g2.setColor(BORDER);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g2.setColor(new Color(102, 170, 132));
            g2.fillRoundRect(getWidth() - 6, 12, 3, getHeight() - 24, 3, 3);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Rounded button: filled green for the main action, white with a green outline otherwise. */
    private static final class KoalaButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final boolean primary;

        KoalaButton(String caption, boolean primary) {
            super(caption);
            this.primary = primary;
            setFont(Theme.font(15, true));
            setForeground(primary ? Color.WHITE : TEXT);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(150, 42));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ButtonModel model = getModel();
            if (primary) {
                g2.setColor(model.isPressed() ? Theme.KOALA_PRIMARY_DARK
                        : model.isRollover() ? ACCENT_HOVER : ACCENT);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            } else {
                g2.setColor(model.isPressed() ? SOFT_ACCENT : model.isRollover() ? CARD_SURFACE : Color.WHITE);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.setColor(isFocusOwner() || model.isRollover() ? ACCENT : BORDER);
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 14, 14);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
