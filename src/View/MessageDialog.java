package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;

/** Themed message dialog for errors, warnings and information. */
public final class MessageDialog extends JDialog {
    private static final long serialVersionUID = 1L;
    private static final int MESSAGE_WIDTH = 320;

    public enum Type {
        ERROR, WARNING, INFO
    }

    private MessageDialog(Window owner,String title,String message,Type type) {
        super(owner,title,ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setContentPane(buildContent(title,message,type));
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /** Show a modal message using the Koala visual style. */
    public static void show(Component parent,String title,String message,Type type) {
        Window owner = parent instanceof Window window ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        MessageDialog dialog = new MessageDialog(owner,title,message,type);
        dialog.setVisible(true);
    }

    /** Build the dialog with a gradient background and themed components. */
    private JPanel buildContent(String title,String message,Type type) {
        JPanel root = new JPanel(new BorderLayout(0,14)) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(Theme.koalaBackgroundGradient(getWidth(),getHeight()));
                g2.fillRect(0,0,getWidth(),getHeight());
                g2.dispose();
            }
        };

        root.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(43,52,48),2),new EmptyBorder(16,20,18,20)));
        root.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        root.add(buildHeader(title,type),BorderLayout.NORTH);
        root.add(buildMessage(message),BorderLayout.CENTER);
        root.add(buildButtons(),BorderLayout.SOUTH);
        return root;
    }

    /** Centered title, message-type icon and close button. */
    private JPanel buildHeader(String title,Type type) {
        JPanel header = new JPanel(new BorderLayout(12,0));
        header.setOpaque(false);
        header.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JLabel heading = new JLabel(title,SwingConstants.CENTER);
        heading.setFont(Theme.font(20,true));
        heading.setForeground(Theme.KOALA_PRIMARY_DARK);

        JComponent symbol = createMessageIcon(type);

        JButton close = new JButton("\u00D7");
        close.setFont(Theme.font(25,false));
        close.setForeground(Theme.KOALA_MUTED);
        close.setFocusPainted(false);
        close.setContentAreaFilled(false);
        close.setBorderPainted(false);
        close.setPreferredSize(new Dimension(40,40));
        close.setToolTipText("סגירה");
        close.addActionListener(e -> dispose());
        close.setBorder(new EmptyBorder(0,0,0,0));
        close.setMargin(new Insets(0,0,0,0));
        close.setHorizontalAlignment(SwingConstants.CENTER);
        close.setVerticalAlignment(SwingConstants.CENTER);
        close.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        header.add(symbol,BorderLayout.LINE_START);
        header.add(heading,BorderLayout.CENTER);
        header.add(close,BorderLayout.LINE_END);
        return header;
    }

    /** Rounded message card with centered RTL text. */
    private JPanel buildMessage(String message) {
        JLabel text = new JLabel("<html><div dir='rtl' style='text-align:center;width:" + MESSAGE_WIDTH + "px'>" + Dialogs.escape(message).replace("\n","<br>") + "</div></html>",SwingConstants.CENTER);
        text.setFont(Theme.font(15,false));
        text.setForeground(Theme.KOALA_TEXT);
        text.setVerticalAlignment(SwingConstants.CENTER);
        text.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        JPanel card = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Color.WHITE);
                g2.fillRoundRect(0,0,getWidth() - 1,getHeight() - 1,16,16);
                g2.setColor(Theme.KOALA_BORDER);
                g2.drawRoundRect(0,0,getWidth() - 1,getHeight() - 1,16,16);
                g2.dispose();
            }
        };

        card.setOpaque(false);
        card.setBorder(new EmptyBorder(24,18,24,18));
        card.add(text,BorderLayout.CENTER);
        return card;
    }

    /** Themed acknowledgement button and keyboard actions. */
    private JPanel buildButtons() {
        JButton ok = new JButton("אישור") {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isPressed() ? Theme.KOALA_PRIMARY_DARK
                        : getModel().isRollover() ? new Color(47,130,99) : Theme.KOALA_PRIMARY);
                g2.fillRoundRect(0,0,getWidth(),getHeight(),14,14);
                g2.dispose();
                super.paintComponent(g);
            }
        };

        ok.setName("message-ok");
        ok.setFont(Theme.font(15,true));
        ok.setForeground(Color.WHITE);
        ok.setContentAreaFilled(false);
        ok.setBorderPainted(false);
        ok.setOpaque(false);
        ok.setPreferredSize(new Dimension(160,42));
        ok.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        ok.addActionListener(e -> dispose());

        getRootPane().setDefaultButton(ok);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"),"closeMessage");
        getRootPane().getActionMap().put("closeMessage",new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));
        buttons.setOpaque(false);
        buttons.add(ok);
        return buttons;
    }
    
    /** Draw a themed icon for each message type. */
    private JComponent createMessageIcon(Type type) {
        JComponent icon = new JComponent() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);

                g2.translate((getWidth() - 40) / 2.0,(getHeight() - 40) / 2.0);

                g2.setColor(softColor(type));
                g2.fillRoundRect(1,1,38,38,12,12);

                g2.setColor(accentColor(type));
                g2.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));

                switch (type) {
                    case ERROR -> {
                        g2.drawOval(10,10,20,20);
                        g2.drawLine(16,16,24,24);
                        g2.drawLine(24,16,16,24);
                    }

                    case WARNING -> {
                        Polygon triangle = new Polygon(new int[]{20,9,31}, new int[]{9,29,29},3);

                        g2.drawPolygon(triangle);
                        g2.drawLine(20,16,20,22);
                        g2.fillOval(19,25,2,2);
                    }

                    case INFO -> {
                        g2.drawOval(10,10,20,20);
                        g2.fillOval(19,14,3,3);
                        g2.drawLine(20,20,20,26);
                    }
                }

                g2.dispose();
            }
        };

        icon.setPreferredSize(new Dimension(40,40));
        icon.setOpaque(false);
        return icon;
    }

    /** Return the accent color associated with the message type. */
    private static Color accentColor(Type type) {
        return switch (type) {
            case ERROR -> Theme.KOALA_ERROR;
            case WARNING -> new Color(173,124,33);
            case INFO -> Theme.KOALA_PRIMARY;
        };
    }

    /** Return the soft background color associated with the message type. */
    private static Color softColor(Type type) {
        return switch (type) {
            case ERROR -> new Color(251,229,229);
            case WARNING -> new Color(255,240,207);
            case INFO -> new Color(220,236,225);
        };
    }
}