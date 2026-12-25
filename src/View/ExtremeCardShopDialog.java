package View;

import Model.ExtremeCard;
import Model.ExtremeCardShop;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/** Koala-themed Extreme shop dialog; all purchases and balance changes are delegated to the Model. */
public final class ExtremeCardShopDialog {

    private ExtremeCardShopDialog() { }

    /** Open the modal shop on the EDT, using fresh snapshots and a controller-owned purchase callback. */
    public static void showDialog(Window owner, Supplier<ExtremeCardShop.Snapshot> load,
                                  Function<ExtremeCardShop.PurchaseRequest, ExtremeCardShop.PurchaseResult> purchase) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> showDialog(owner, load, purchase));
            return;
        }
        JDialog dialog = new JDialog(owner, "חנות הקלפים", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(createContent(load, purchase, dialog::dispose));
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        dialog.setSize(Math.min(960, screen.width - 30), Math.min(850, screen.height - 40));
        dialog.setMinimumSize(new Dimension(Math.min(590, dialog.getWidth()), Math.min(520, dialog.getHeight())));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    /** Create the same interactive content without a native window, for tests and embedding. */
    public static JPanel createContent(Supplier<ExtremeCardShop.Snapshot> load,
                                       Function<ExtremeCardShop.PurchaseRequest, ExtremeCardShop.PurchaseResult> purchase,
                                       Runnable close) {
        return new ShopPanel(load, purchase, close);
    }

    /** A description and duration presented consistently for each of the eight cards. */
    private record CardCopy(String description, String duration) { }

    private static CardCopy copy(ExtremeCard card) {
        return switch (card) {
            case EXACT_MOVE -> new CardCopy("הוספת צעד אחד או שניים למהלך חוקי של כלי נבחר.",
                    "מיידי · אחרי ההטלה, לפני בחירת כלי");
            case SHIELD -> new CardCopy("מגן על כלי אחד מאכילה בלבד. יריבים יכולים לעבור מעליו.",
                    "עד תחילת התור הבא שלך, גם אם ידולג");
            case DICE_LOCK -> new CardCopy("יריב נבחר מטיל קוביית צעדים בלבד בתורו הבא שבו הוא מטיל.",
                    "כל ההטלות בתור היעד");
            case DOUBLE_REWARD -> new CardCopy("בשאלה הראשונה תשובה נכונה מזכה בכפל מטבעות. טעות מסיימת את האפקט.",
                    "עד השאלה הראשונה או סוף התור");
            case MANDATORY_QUESTION -> new CardCopy("יריב נבחר חייב לענות על שאלה בנחיתה מתאימה.",
                    "עד סוף התור הבא של היריב");
            case BASE_EXIT -> new CardCopy("הוצאת כלי מהטירה להתחלה ללא שישייה, ללא אכילה או אירוע נחיתה.",
                    "מיידי · לפני ההטלה");
            case CONDITIONAL_REROLL -> new CardCopy("אם בהטלה הראשונה התקבל 1 או 2, מטילים שוב פעם אחת.",
                    "ההטלה הראשונה בלבד");
            case SNAKE_IMMUNITY -> new CardCopy("נחיתה על נחש אינה גורמת לירידה; אכילה חוקית עדיין מתבצעת.",
                    "עד סוף התור המלא");
        };
    }

    /** Contains the live shop, refreshes availability after a purchase and blocks repeated input. */
    private static final class ShopPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Supplier<ExtremeCardShop.Snapshot> load;
        private final Function<ExtremeCardShop.PurchaseRequest, ExtremeCardShop.PurchaseResult> purchase;
        private final Runnable close;
        private final JLabel player = label("", 14, false, Theme.KOALA_MUTED);
        private final JLabel wallet = label("", 25, true, Theme.KOALA_PRIMARY_DARK);
        private final JLabel timing = label("", 13, true, Theme.KOALA_TEXT);
        private final JLabel feedback = label("בחרו קלף ובדקו את התנאים לפני הרכישה.", 13, false, Theme.KOALA_MUTED);
        private final CardGrid grid = new CardGrid();
        private boolean busy;
        private ExtremeCardShop.Snapshot snapshot;

        ShopPanel(Supplier<ExtremeCardShop.Snapshot> load,
                  Function<ExtremeCardShop.PurchaseRequest, ExtremeCardShop.PurchaseResult> purchase,
                  Runnable close) {
            this.load = Objects.requireNonNull(load);
            this.purchase = Objects.requireNonNull(purchase);
            this.close = Objects.requireNonNull(close);
            setName("extreme-card-shop");
            setLayout(new BorderLayout(0, 12));
            setBorder(new EmptyBorder(17, 20, 14, 20));
            setOpaque(false);
            setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            add(header(), BorderLayout.NORTH);

            grid.setOpaque(false);
            grid.setBorder(new EmptyBorder(2, 2, 3, 3));
            grid.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JScrollPane scroll = new JScrollPane(grid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                    ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setName("shop-scroll");
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            scroll.getVerticalScrollBar().setUnitIncrement(20);
            add(scroll, BorderLayout.CENTER);

            JPanel footer = new JPanel(new BorderLayout(12, 0));
            footer.setOpaque(false);
            footer.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            feedback.setName("shop-feedback");
            footer.add(feedback, BorderLayout.CENTER);
            JButton closeButton = actionButton("סגירה", false);
            closeButton.setName("shop-close");
            closeButton.addActionListener(e -> { if (!busy) close.run(); });
            footer.add(closeButton, BorderLayout.LINE_END);
            add(footer, BorderLayout.SOUTH);
            refresh();
        }

        /** Draw the same soft forest palette used by the board and menus. */
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setPaint(Theme.koalaBackgroundGradient(getWidth(), getHeight()));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
        }

        /** Present the active player and balance in the persistent header. */
        private JPanel header() {
            RoundedPanel panel = new RoundedPanel(new BorderLayout(14, 9),
                    Theme.SURFACE, Theme.KOALA_BORDER, 20);
            panel.setBorder(new EmptyBorder(14, 17, 14, 17));
            panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            JPanel title = new JPanel();
            title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
            title.setOpaque(false);
            title.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JLabel heading = label("חנות הקלפים", 27, true, Theme.KOALA_PRIMARY_DARK);
            heading.setAlignmentX(Component.RIGHT_ALIGNMENT);
            player.setAlignmentX(Component.RIGHT_ALIGNMENT);
            title.add(heading);
            title.add(Box.createVerticalStrut(4));
            title.add(player);
            panel.add(title, BorderLayout.LINE_START);

            RoundedPanel balance = new RoundedPanel(new BorderLayout(8, 1),
                    new Color(255, 248, 224), new Color(235, 215, 155), 16);
            balance.setBorder(new EmptyBorder(7, 13, 7, 13));
            balance.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JLabel caption = label("יתרת מטבעות", 12, true, new Color(126, 92, 24));
            JPanel walletText = new JPanel(new GridLayout(2, 1, 0, 0));
            walletText.setOpaque(false);
            walletText.add(caption);
            wallet.setName("shop-balance");
            walletText.add(wallet);
            balance.add(walletText, BorderLayout.CENTER);
            JLabel coin = new JLabel(new CardIcon(null, 38));
            balance.add(coin, BorderLayout.LINE_START);
            panel.add(balance, BorderLayout.LINE_END);

            JLabel limit = label("רכישה אחת בתור מלא", 13, true, Theme.KOALA_PRIMARY);
            JPanel guidance = new JPanel(new BorderLayout(12, 0));
            guidance.setOpaque(false);
            guidance.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            guidance.add(timing, BorderLayout.LINE_START);
            guidance.add(limit, BorderLayout.LINE_END);
            panel.add(guidance, BorderLayout.SOUTH);
            return panel;
        }

        /** Rebuild only the cards from the current state; no balance is stored in the View. */
        private void refresh() {
            snapshot = Objects.requireNonNull(load.get(), "shop snapshot");
            player.setText("התור של " + snapshot.playerName());
            wallet.setText(Integer.toString(snapshot.balance()));
            timing.setText(switch (snapshot.window()) {
                case BEFORE_FIRST_THROW -> "לפני ההטלה הראשונה";
                case CHOOSING_PIECE -> "לאחר ההטלה · תנועה מדויקת בלבד";
                case CLOSED -> "רכישה אינה זמינה כרגע";
            });
            grid.removeAll();
            for (ExtremeCardShop.Offer offer : snapshot.offers()) {
                grid.add(card(offer));
            }
            revalidate();
            repaint();
        }

        /** Render a single card with its cost, expiry, target selection and purchase action. */
        private JPanel card(ExtremeCardShop.Offer offer) {
            ExtremeCard card = offer.card();
            CardCopy copy = copy(card);
            Color border = offer.available() ? new Color(173, 207, 185) : Theme.KOALA_BORDER;
            RoundedPanel panel = new RoundedPanel(new BorderLayout(0, 7),
                    offer.available() ? Theme.SURFACE : new Color(247, 250, 248), border, 18);
            panel.setName("card-" + card.name());
            panel.setBorder(new EmptyBorder(11, 13, 11, 13));
            panel.setPreferredSize(new Dimension(400, 230));
            panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            JPanel titleRow = new JPanel(new BorderLayout(8, 0));
            titleRow.setOpaque(false);
            titleRow.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JLabel title = label(card.displayName(), 17, true, Theme.KOALA_PRIMARY_DARK);
            title.setIcon(new CardIcon(card, 36));
            title.setIconTextGap(8);
            title.setHorizontalTextPosition(SwingConstants.TRAILING);
            titleRow.add(title, BorderLayout.CENTER);
            JLabel price = label(Integer.toString(card.price()), 18, true, new Color(126, 92, 24));
            price.setIcon(new CardIcon(null, 21));
            price.setIconTextGap(4);
            price.setBorder(new EmptyBorder(3, 5, 3, 5));
            titleRow.add(price, BorderLayout.LINE_END);
            panel.add(titleRow, BorderLayout.NORTH);

            JPanel details = new JPanel(new BorderLayout(0, 4));
            details.setOpaque(false);
            JTextArea description = textArea(copy.description(), 13, Theme.KOALA_TEXT, 2);
            details.add(description, BorderLayout.CENTER);
            JLabel duration = label(copy.duration(), 12, false, Theme.KOALA_MUTED);
            details.add(duration, BorderLayout.SOUTH);
            panel.add(details, BorderLayout.CENTER);

            JPanel actions = new JPanel();
            actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
            actions.setOpaque(false);
            actions.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JComboBox<ExtremeCardShop.Target> targets = new JComboBox<>(
                    offer.targets().toArray(ExtremeCardShop.Target[]::new));
            targets.setName("target-" + card.name());
            targets.setFont(Theme.font(13, false));
            targets.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            targets.setMaximumSize(new Dimension(Integer.MAX_VALUE, 31));
            targets.setBackground(Theme.SURFACE);
            targets.setForeground(Theme.KOALA_TEXT);
            targets.setToolTipText("בחרו מטרה חוקית");
            targets.setRenderer(new DefaultListCellRenderer() {
                private static final long serialVersionUID = 1L;
                @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                        boolean selected, boolean focus) {
                    JLabel row = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                    row.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
                    row.setHorizontalAlignment(SwingConstants.RIGHT);
                    row.setText(value == null ? "בחרו מטרה..." : value.toString());
                    row.setBorder(new EmptyBorder(3, 7, 3, 7));
                    return row;
                }
            });
            boolean requiresChoice = offer.available() && !offer.targets().equals(java.util.List.of(ExtremeCardShop.NO_TARGET));
            if (requiresChoice && offer.targets().size() > 1) targets.setSelectedIndex(-1);
            if (requiresChoice) actions.add(targets);

            JTextArea availability = textArea(offer.available()
                    ? (requiresChoice && offer.targets().size() > 1 ? "יש לבחור מטרה לפני הרכישה." : "זמין לרכישה")
                    : offer.reason(), 12, offer.available() ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_MUTED, offer.available() ? 1 : 2);
            availability.setName("status-" + card.name());
            actions.add(availability);
            actions.add(Box.createVerticalStrut(5));

            JButton buy = actionButton("רכישה", true);
            buy.setName("buy-" + card.name());
            buy.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
            buy.setAlignmentX(Component.CENTER_ALIGNMENT);
            buy.setEnabled(offer.available() && !busy && (!requiresChoice || targets.getSelectedItem() != null));
            targets.addActionListener(e -> {
                buy.setEnabled(offer.available() && !busy && targets.getSelectedItem() != null);
                availability.setText(targets.getSelectedItem() == null ? "יש לבחור מטרה לפני הרכישה." : "זמין לרכישה");
            });
            buy.addActionListener(e -> {
                ExtremeCardShop.Target selected = requiresChoice
                        ? (ExtremeCardShop.Target) targets.getSelectedItem() : ExtremeCardShop.NO_TARGET;
                if (selected != null) buy(offer, selected, buy);
            });
            actions.add(buy);
            panel.add(actions, BorderLayout.SOUTH);
            return panel;
        }

        /** Send one request through the Controller and show the returned result. */
        private void buy(ExtremeCardShop.Offer offer, ExtremeCardShop.Target target, JButton button) {
            if (busy || !offer.available()) return;
            busy = true;
            button.setEnabled(false);
            try {
                ExtremeCardShop.PurchaseRequest request = new ExtremeCardShop.PurchaseRequest(
                        snapshot.turnId(), snapshot.playerIndex(), offer.card(), target.id());
                ExtremeCardShop.PurchaseResult result = purchase.apply(request);
                feedback.setText(result.message());
                feedback.setForeground(result.successful() ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_ERROR);
            } catch (RuntimeException failure) {
                feedback.setText("לא ניתן לאשר את תוצאת הפעולה. בדקו את מצב המשחק.");
                feedback.setForeground(Theme.KOALA_ERROR);
            } finally {
                busy = false;
                refresh();
            }
        }
    }

    /** Grid that tracks viewport width on narrow screens rather than scrolling horizontally. */
    private static final class CardGrid extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;
        CardGrid() { super(new GridLayout(0, 2, 12, 12)); }
        /** On a narrow viewport, stack the cards instead of reducing their text width. */
        private int columns() {
            int width = getParent() instanceof JViewport viewport ? viewport.getExtentSize().width : getWidth();
            return width > 0 && width < 620 ? 1 : 2;
        }
        @Override public Dimension getPreferredSize() {
            ((GridLayout) getLayout()).setColumns(columns());
            return super.getPreferredSize();
        }
        @Override public void doLayout() {
            ((GridLayout) getLayout()).setColumns(columns());
            super.doLayout();
        }
        public Dimension getPreferredScrollableViewportSize() { return new Dimension(860, 560); }
        public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 20; }
        public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) { return 180; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** Rounded surface with the thin border used throughout the Koala interface. */
    private static final class RoundedPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Color fill;
        private final Color outline;
        private final int radius;
        RoundedPanel(LayoutManager layout, Color fill, Color outline, int radius) {
            super(layout);
            this.fill = fill;
            this.outline = outline;
            this.radius = radius;
            setOpaque(false);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Double(1, 1, getWidth() - 3, getHeight() - 3, radius, radius);
            g.setColor(fill);
            g.fill(shape);
            g.setColor(outline);
            g.draw(shape);
            g.dispose();
        }
    }

    /** Create a readable right-to-left label without interpreting names as HTML. */
    private static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(Theme.font(size, bold));
        label.setForeground(color);
        label.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        label.setHorizontalAlignment(SwingConstants.RIGHT);
        return label;
    }

    /** Wrap Hebrew descriptions and availability reasons at the actual card width. */
    private static JTextArea textArea(String text, int size, Color color, int rows) {
        JTextArea area = new JTextArea(text, rows, 12);
        area.setFont(Theme.font(size, false));
        area.setForeground(color);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        area.setBorder(BorderFactory.createEmptyBorder());
        return area;
    }

    /** Create an action button using the board's dark forest accent and rounded shape. */
    private static JButton actionButton(String text, boolean primary) {
        JButton button = new JButton(text) {
            private static final long serialVersionUID = 1L;
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = !isEnabled() ? new Color(228, 235, 230)
                        : primary ? (getModel().isRollover() ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_PRIMARY)
                        : Theme.SURFACE;
                g.setColor(fill);
                g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 13, 13);
                g.setColor(!isEnabled() ? Theme.KOALA_BORDER : primary ? fill : new Color(159, 190, 170));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 13, 13);
                if (isFocusOwner()) {
                    g.setColor(Theme.HIGHLIGHT);
                    g.setStroke(new BasicStroke(2));
                    g.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 11, 11);
                }
                g.setFont(getFont());
                g.setColor(!isEnabled() ? Theme.KOALA_MUTED : primary ? Color.WHITE : Theme.KOALA_PRIMARY_DARK);
                FontMetrics m = g.getFontMetrics();
                g.drawString(getText(), (getWidth() - m.stringWidth(getText())) / 2,
                        (getHeight() - m.getHeight()) / 2 + m.getAscent());
                g.dispose();
            }
        };
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setOpaque(false);
        button.setFocusPainted(false);
        button.setFont(Theme.font(14, true));
        button.setPreferredSize(new Dimension(125, 34));
        button.setBorder(new EmptyBorder(6, 13, 6, 13));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    /** Small, consistent hand-drawn Swing icons; no external asset dependency. */
    private static final class CardIcon implements Icon {
        private final ExtremeCard card;
        private final int size;
        CardIcon(ExtremeCard card, int size) { this.card = card; this.size = size; }
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }

        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.scale(size / 36.0, size / 36.0);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (card == null) {
                g.setColor(new Color(242, 183, 69)); g.fillOval(3, 3, 30, 30);
                g.setColor(new Color(188, 136, 34)); g.setStroke(new BasicStroke(2)); g.drawOval(4, 4, 28, 28);
                g.setColor(new Color(255, 224, 130)); g.drawOval(8, 8, 20, 20);
                g.setColor(new Color(126, 92, 24)); g.setFont(Theme.font(17, true)); g.drawString("•", 14, 24);
                g.dispose(); return;
            }
            g.setColor(Theme.SAFE_SOFT); g.fillRoundRect(0, 0, 36, 36, 13, 13);
            g.setColor(Theme.KOALA_PRIMARY_DARK); g.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (card) {
                case EXACT_MOVE -> { g.drawLine(8, 18, 27, 18); g.drawLine(21, 12, 27, 18); g.drawLine(21, 24, 27, 18); }
                case SHIELD -> {
                    Path2D p = new Path2D.Double(); p.moveTo(18, 7); p.lineTo(27, 11); p.lineTo(27, 20);
                    p.quadTo(25, 26, 18, 30); p.quadTo(11, 26, 9, 20); p.lineTo(9, 11); p.closePath(); g.draw(p);
                    g.drawLine(14, 18, 17, 21); g.drawLine(17, 21, 23, 15);
                }
                case DICE_LOCK -> {
                    g.drawRoundRect(7, 9, 20, 20, 5, 5); g.fillOval(12, 14, 4, 4); g.fillOval(19, 21, 4, 4);
                    g.drawArc(22, 5, 9, 11, 0, 180); g.fillRoundRect(21, 10, 11, 10, 3, 3);
                }
                case DOUBLE_REWARD -> { g.setFont(Theme.font(17, true)); g.drawString("×2", 7, 24); }
                case MANDATORY_QUESTION -> { g.setFont(Theme.font(22, true)); g.drawString("?", 12, 26); }
                case BASE_EXIT -> {
                    g.drawLine(7, 16, 18, 7); g.drawLine(18, 7, 29, 16); g.drawRect(10, 16, 16, 13);
                    g.drawLine(16, 29, 16, 23); g.drawLine(16, 23, 22, 23); g.drawLine(22, 23, 22, 29);
                }
                case CONDITIONAL_REROLL -> {
                    g.drawArc(7, 7, 22, 22, 35, 296); g.drawLine(28, 9, 28, 17); g.drawLine(28, 17, 20, 16);
                }
                case SNAKE_IMMUNITY -> {
                    Path2D p = new Path2D.Double(); p.moveTo(25, 9); p.curveTo(7, 2, 4, 18, 20, 19);
                    p.curveTo(35, 21, 25, 31, 12, 27); g.draw(p); g.fillOval(23, 7, 5, 5); g.drawLine(7, 29, 29, 7);
                }
            }
            g.dispose();
        }
    }
}
