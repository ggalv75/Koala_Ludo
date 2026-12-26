package View;

import Model.ExtremeCard;
import Model.ExtremeCardShop;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Arc2D;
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
        dialog.setSize(Math.min(1090, screen.width - 30), Math.min(860, screen.height - 40));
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
            case EXACT_MOVE -> new CardCopy("הוסיפו צעד אחד או שניים לתנועת כלי שלכם, אם המהלך חוקי.",
                    "אחרי ההטלה · לפני הזזת כלי");
            case SHIELD -> new CardCopy("כלי שלכם במסלול המשותף מוגן מאכילה. יריבים עדיין יכולים לעבור מעליו.",
                    "עד תחילת תורכם הבא (גם אם ידולג)");
            case DICE_LOCK -> new CardCopy("יריב שתבחרו יטיל רק את קוביית הצעדים, ללא קוביית מכפיל.",
                    "בכל ההטלות בתור הבא שבו היריב מטיל");
            case DOUBLE_REWARD -> new CardCopy("תשובה נכונה לשאלה הראשונה בתור מזכה בכפל מטבעות. טעות מבטלת את הכפל.",
                    "עד המענה הראשון או סוף התור");
            case MANDATORY_QUESTION -> new CardCopy("יריב נבחר יענה על שאלה לאחר נחיתה ראשונה במסלול המשותף, גם במשבצת רגילה.",
                    "בתור הבא של היריב בלבד");
            case BASE_EXIT -> new CardCopy("הוציאו כלי מהטירה למשבצת ההתחלה בלי להטיל 6. אין אכילה או אירוע נחיתה.",
                    "מיידי · לפני ההטלה הראשונה");
            case CONDITIONAL_REROLL -> new CardCopy("אם יצא 1 או 2 בקוביית הצעדים בהטלה הראשונה, מטילים אותה שוב. התוצאה החדשה קובעת.",
                    "פעם אחת · המכפיל לא משתנה");
            case SNAKE_IMMUNITY -> new CardCopy("הכלים שלכם לא יחליקו לאחור בנחיתה על נחש. אכילת כלי יריב עדיין אפשרית.",
                    "עד סוף התור, גם בהטלות נוספות");
        };
    }

    /** Contains the live shop, refreshes availability after a purchase and blocks repeated input. */
    private static final class ShopPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Supplier<ExtremeCardShop.Snapshot> load;
        private final Function<ExtremeCardShop.PurchaseRequest, ExtremeCardShop.PurchaseResult> purchase;
        private final Runnable close;
        private final JLabel player = label("", 12, false, new Color(213, 236, 223));
        private final JLabel wallet = label("", 23, true, new Color(81, 56, 16));
        private final JLabel timing = label("", 11, true, new Color(236, 250, 241));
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
            setLayout(new BorderLayout(0, 10));
            setBorder(new EmptyBorder(12, 18, 12, 18));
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
            JScrollBar scrollbar = scroll.getVerticalScrollBar();
            scrollbar.setUnitIncrement(20);
            scrollbar.setPreferredSize(new Dimension(10, 0));
            scrollbar.setUI(new BasicScrollBarUI() {
                @Override protected void configureScrollBarColors() {
                    thumbColor = new Color(153, 188, 170);
                    trackColor = new Color(229, 240, 233);
                }
                @Override protected JButton createDecreaseButton(int orientation) { return hiddenArrow(); }
                @Override protected JButton createIncreaseButton(int orientation) { return hiddenArrow(); }
                private JButton hiddenArrow() {
                    JButton button = new JButton();
                    Dimension zero = new Dimension(0, 0);
                    button.setPreferredSize(zero);
                    button.setMinimumSize(zero);
                    button.setMaximumSize(zero);
                    return button;
                }
            });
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
            JPanel panel = new HeroPanel();
            panel.setLayout(new BorderLayout(12, 2));
            panel.setBorder(new EmptyBorder(6, 15, 6, 15));
            panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            JPanel title = new JPanel();
            title.setLayout(new BoxLayout(title, BoxLayout.Y_AXIS));
            title.setOpaque(false);
            title.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JLabel heading = label("חנות הקלפים", 24, true, Color.WHITE);
            heading.setAlignmentX(Component.RIGHT_ALIGNMENT);
            player.setAlignmentX(Component.RIGHT_ALIGNMENT);
            title.add(heading);
            title.add(Box.createVerticalStrut(1));
            title.add(player);
            panel.add(title, BorderLayout.LINE_START);

            RoundedPanel balance = new RoundedPanel(new BorderLayout(8, 1),
                    new Color(255, 244, 213), new Color(233, 203, 134), 15);
            balance.setBorder(new EmptyBorder(3, 10, 3, 10));
            balance.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            JLabel caption = label("יתרת מטבעות", 12, true, new Color(126, 92, 24));
            JPanel walletText = new JPanel(new FlowLayout(FlowLayout.CENTER, 7, 0));
            walletText.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            walletText.setOpaque(false);
            walletText.add(caption);
            wallet.setName("shop-balance");
            walletText.add(wallet);
            balance.add(walletText, BorderLayout.CENTER);
            JLabel coin = new JLabel(new CardIcon(null, 29));
            balance.add(coin, BorderLayout.LINE_START);
            panel.add(balance, BorderLayout.LINE_END);

            JLabel limit = label("רכישה אחת בתור מלא", 11, true, new Color(225, 241, 223));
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
            Palette palette = Palette.forCard(card);
            Color border = offer.available() ? palette.frame() : new Color(199, 213, 203);
            CardTile panel = new CardTile(palette, offer.available(), border);
            panel.setLayout(new BorderLayout(0, 5));
            panel.setName("card-" + card.name());
            panel.setBorder(new EmptyBorder(8, 9, 9, 9));
            panel.setPreferredSize(new Dimension(236, 300));
            panel.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            // The artwork and price form a small illustrated, collectible-card face.
            ArtworkPanel art = new ArtworkPanel(card, palette);
            art.setName("art-" + card.name());
            art.setLayout(new BorderLayout());
            art.setBorder(new EmptyBorder(6, 6, 0, 6));
            art.setPreferredSize(new Dimension(210, 93));
            JPanel artTop = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            artTop.setOpaque(false);
            RoundedPanel priceBadge = new RoundedPanel(new BorderLayout(),
                    new Color(255, 248, 224), new Color(230, 192, 111), 13);
            priceBadge.setBorder(new EmptyBorder(3, 7, 3, 7));
            JLabel price = label(Integer.toString(card.price()), 15, true, new Color(97, 65, 15));
            price.setName("price-" + card.name());
            price.setIcon(new CardIcon(null, 17));
            price.setIconTextGap(4);
            price.setToolTipText(card.price() + " מטבעות");
            price.getAccessibleContext().setAccessibleName("מחיר: " + card.price() + " מטבעות");
            priceBadge.add(price);
            artTop.add(priceBadge);
            art.add(artTop, BorderLayout.NORTH);
            panel.add(art, BorderLayout.NORTH);

            JPanel details = new JPanel(new BorderLayout(0, 3));
            details.setOpaque(false);
            JLabel title = label(card.displayName(), 17, true, palette.ink());
            title.setName("title-" + card.name());
            title.setHorizontalAlignment(SwingConstants.RIGHT);
            details.add(title, BorderLayout.NORTH);
            JTextArea description = textArea(copy.description(), 13, Theme.KOALA_TEXT, 3);
            description.setName("description-" + card.name());
            details.add(description, BorderLayout.CENTER);
            JTextArea duration = textArea(copy.duration(), 12, new Color(81, 111, 97), 2);
            duration.setName("duration-" + card.name());
            duration.setBorder(new EmptyBorder(3, 0, 0, 0));
            details.add(duration, BorderLayout.SOUTH);
            panel.add(details, BorderLayout.CENTER);

            JPanel actions = new JPanel(new BorderLayout(0, 4));
            actions.setOpaque(false);
            actions.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

            JComboBox<ExtremeCardShop.Target> targets = new JComboBox<>(
                    offer.targets().toArray(ExtremeCardShop.Target[]::new));
            targets.setName("target-" + card.name());
            targets.setFont(Theme.font(12, false));
            targets.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            styleTargets(targets);
            targets.getAccessibleContext().setAccessibleName("בחירת מטרה: " + card.displayName());
            targets.setToolTipText("בחרו מטרה חוקית");
            targets.setRenderer(new DefaultListCellRenderer() {
                private static final long serialVersionUID = 1L;
                @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                        boolean selected, boolean focus) {
                    JLabel row = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                    row.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
                    row.setHorizontalAlignment(SwingConstants.RIGHT);
                    row.setText(value == null ? "בחרו מטרה..." : value.toString());
                    row.setBorder(new EmptyBorder(2, 7, 2, 7));
                    row.setBackground(selected ? new Color(221, 239, 229) : Theme.SURFACE);
                    row.setForeground(value == null ? Theme.KOALA_MUTED : Theme.KOALA_TEXT);
                    return row;
                }
            });
            boolean requiresChoice = offer.available() && !offer.targets().equals(java.util.List.of(ExtremeCardShop.NO_TARGET));
            if (requiresChoice && offer.targets().size() > 1) targets.setSelectedIndex(-1);

            JTextArea availability = textArea("", 12, Theme.KOALA_PRIMARY_DARK, 2);
            availability.setName("status-" + card.name());
            availability.setBorder(new EmptyBorder(2, 4, 2, 4));
            availability.setPreferredSize(new Dimension(100,
                    availability.getFontMetrics(availability.getFont()).getHeight() * 2 + 4));
            updateAvailability(availability, offer, requiresChoice && targets.getSelectedItem() == null);
            actions.add(availability, BorderLayout.NORTH);
            JPanel purchaseRow = new JPanel(new BorderLayout(5, 0));
            purchaseRow.setOpaque(false);
            purchaseRow.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            if (requiresChoice) purchaseRow.add(targets, BorderLayout.CENTER);

            JButton buy = actionButton("רכישה", true);
            buy.setName("buy-" + card.name());
            buy.setPreferredSize(new Dimension(requiresChoice ? 67 : 150, 31));
            buy.getAccessibleContext().setAccessibleName("רכישת " + card.displayName());
            buy.setEnabled(offer.available() && !busy && (!requiresChoice || targets.getSelectedItem() != null));
            targets.addActionListener(e -> {
                buy.setEnabled(offer.available() && !busy && targets.getSelectedItem() != null);
                updateAvailability(availability, offer, targets.getSelectedItem() == null);
            });
            buy.addActionListener(e -> {
                ExtremeCardShop.Target selected = requiresChoice
                        ? (ExtremeCardShop.Target) targets.getSelectedItem() : ExtremeCardShop.NO_TARGET;
                if (selected != null) buy(offer, selected, buy);
            });
            purchaseRow.add(buy, requiresChoice ? BorderLayout.LINE_END : BorderLayout.CENTER);
            actions.add(purchaseRow, BorderLayout.SOUTH);
            panel.add(actions, BorderLayout.SOUTH);
            panel.setTextAreas(description, duration, availability);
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
        CardGrid() { super(new GridLayout(0, 4, 10, 10)); }
        /** On a narrow viewport, stack the cards instead of reducing their text width. */
        private int columns() {
            int width = getParent() instanceof JViewport viewport ? viewport.getExtentSize().width : getWidth();
            if (width <= 0 || width >= 875) return 4;
            if (width >= 435) return 2;
            return 1;
        }
        /** Measure each wrapped card at the actual cell width before GridLayout assigns equal row heights. */
        private void sizeCards() {
            int columns = columns();
            GridLayout layout = (GridLayout) getLayout();
            layout.setColumns(columns);
            int width = getParent() instanceof JViewport viewport ? viewport.getExtentSize().width : getWidth();
            if (width <= 0) width = 1000;
            Insets insets = getInsets();
            int cardWidth = Math.max(120, (width - insets.left - insets.right
                    - (columns-1)*layout.getHgap())/columns);
            for (Component child : getComponents()) {
                if (child instanceof CardTile tile) tile.measure(cardWidth);
            }
        }
        @Override public Dimension getPreferredSize() {
            sizeCards();
            return super.getPreferredSize();
        }
        @Override public void doLayout() {
            sizeCards();
            super.doLayout();
        }
        public Dimension getPreferredScrollableViewportSize() { return new Dimension(1000, 630); }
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

    /** Keep availability explicit in text as well as color, including the reason for rejection. */
    private static void updateAvailability(JTextArea status, ExtremeCardShop.Offer offer, boolean needsChoice) {
        if (!offer.available()) {
            status.setText(offer.reason());
            status.setForeground(new Color(78, 97, 87));
            status.setBackground(new Color(237, 241, 238));
        } else if (needsChoice) {
            status.setText("יש לבחור מטרה");
            status.setForeground(new Color(126, 92, 24));
            status.setBackground(new Color(255, 245, 220));
        } else {
            status.setText("✓  זמין לרכישה");
            status.setForeground(Theme.KOALA_PRIMARY_DARK);
            status.setBackground(new Color(230, 245, 235));
        }
        status.setOpaque(true);
    }

    /** Match the forest theme while retaining the combo box's native selection and keyboard behavior. */
    private static void styleTargets(JComboBox<ExtremeCardShop.Target> targets) {
        targets.setBackground(Theme.SURFACE);
        targets.setForeground(Theme.KOALA_TEXT);
        targets.setPreferredSize(new Dimension(180, 27));
        targets.setMaximumSize(new Dimension(Integer.MAX_VALUE, 27));
        targets.setUI(new BasicComboBoxUI() {
            @Override public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                g.setColor(Theme.SURFACE);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }
            @Override protected JButton createArrowButton() {
                JButton arrow = new JButton() {
                    private static final long serialVersionUID = 1L;
                    @Override protected void paintComponent(Graphics graphics) {
                        Graphics2D g = (Graphics2D) graphics.create();
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g.setColor(Theme.KOALA_PRIMARY);
                        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        int x = getWidth() / 2, y = getHeight() / 2;
                        g.drawLine(x - 4, y - 2, x, y + 2);
                        g.drawLine(x, y + 2, x + 4, y - 2);
                        g.dispose();
                    }
                };
                arrow.setBorderPainted(false);
                arrow.setContentAreaFilled(false);
                arrow.setFocusable(false);
                arrow.setPreferredSize(new Dimension(26, 24));
                return arrow;
            }
        });
        targets.setBorder(BorderFactory.createLineBorder(new Color(166, 199, 178)));
        targets.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) {
                targets.setBorder(BorderFactory.createLineBorder(Theme.KOALA_PRIMARY));
            }
            @Override public void focusLost(java.awt.event.FocusEvent e) {
                targets.setBorder(BorderFactory.createLineBorder(new Color(166, 199, 178)));
            }
        });
    }

    /** Create an action button using the board's dark forest accent and rounded shape. */
    private static JButton actionButton(String text, boolean primary) {
        JButton button = new JButton(text) {
            private static final long serialVersionUID = 1L;
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = !isEnabled() ? new Color(228, 235, 230)
                        : primary ? (getModel().isPressed() || getModel().isRollover() ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_PRIMARY)
                        : Theme.SURFACE;
                g.setColor(fill);
                g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 13, 13);
                g.setColor(!isEnabled() ? Theme.KOALA_BORDER : primary ? fill : new Color(159, 190, 170));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 13, 13);
                if (isFocusOwner()) {
                    g.setColor(primary ? new Color(207, 235, 218) : Theme.KOALA_PRIMARY);
                    g.setStroke(new BasicStroke(1.5f));
                    g.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 11, 11);
                }
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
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

    /** A distinct illustrated palette for each card, within the Koala woodland theme. */
    private record Palette(Color light, Color dark, Color jewel, Color ink, Color frame) {
        static Palette forCard(ExtremeCard card) {
            return switch (card) {
                case EXACT_MOVE -> new Palette(hex(0xA2D9CB), hex(0x317C74), hex(0xDDF9EC), hex(0x226B61), hex(0xABCFC3));
                case SHIELD -> new Palette(hex(0xB7D7A3), hex(0x407D53), hex(0xEAF5D4), hex(0x326448), hex(0xB7CDB3));
                case DICE_LOCK -> new Palette(hex(0xA0B1D9), hex(0x4B548A), hex(0xEDF0FF), hex(0x4F5884), hex(0xC0C9E0));
                case DOUBLE_REWARD -> new Palette(hex(0xF4DA90), hex(0xBA7C30), hex(0xFFF1C5), hex(0x986620), hex(0xE5C58D));
                case MANDATORY_QUESTION -> new Palette(hex(0xE9B6AA), hex(0xA75F62), hex(0xFDE8DE), hex(0x974E54), hex(0xDEB9B6));
                case BASE_EXIT -> new Palette(hex(0xE7C38C), hex(0x8A7050), hex(0xFAE9C5), hex(0x805A32), hex(0xD9C5A5));
                case CONDITIONAL_REROLL -> new Palette(hex(0xA6D3E5), hex(0x407D9D), hex(0xE0F5FC), hex(0x306D8D), hex(0xB1CEDB));
                case SNAKE_IMMUNITY -> new Palette(hex(0xCDD49B), hex(0x6D8750), hex(0xF0F2CB), hex(0x5C753F), hex(0xC7D2AF));
            };
        }
    }

    /** A deep forest header with a quiet eucalyptus detail. */
    private static final class HeroPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        HeroPanel() { setOpaque(false); }
        @Override protected void paintComponent(Graphics graphic) {
            Graphics2D g = quality(graphic);
            RoundRectangle2D shell = new RoundRectangle2D.Double(0, 0, getWidth()-1, getHeight()-1, 22, 22);
            g.setPaint(new GradientPaint(0, 0, hex(0x184E3E), getWidth(), getHeight(), hex(0x377D61)));
            g.fill(shell);
            g.setClip(shell);
            g.setColor(new Color(255, 255, 255, 15));
            g.fillOval(getWidth()/2-105, -80, 220, 160);
            g.fillOval(getWidth()/2+55, 20, 160, 100);
            g.translate(getWidth()/2-22, 9);
            g.scale(1.1, 1.1);
            twig(g, 0, 0, 52, 0.65, new Color(208, 239, 209, 40));
            twig(g, 68, 55, 42, -1.7, new Color(208, 239, 209, 35));
            g.dispose();
        }
    }

    /** Raised card surface with a fine palette-colored frame and a soft lower shadow. */
    private static final class CardTile extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Palette palette;
        private final boolean available;
        private final Color border;
        private JTextArea[] textAreas = new JTextArea[0];
        CardTile(Palette palette, boolean available, Color border) {
            this.palette = palette; this.available = available; this.border = border;
            setOpaque(false);
        }

        void setTextAreas(JTextArea... areas) {
            textAreas = areas;
            for (JTextArea area : areas) {
                // Fixed row minimums would override the width-dependent measurements.
                area.setRows(0);
                area.setColumns(0);
            }
        }

        /** Respect Hebrew line wrapping and the platform font metrics instead of clipping text. */
        void measure(int width) {
            Insets border = getInsets();
            int innerWidth = width-border.left-border.right;
            for (JTextArea area : textAreas) {
                Insets insets = area.getInsets();
                int lineWidth = Math.max(20, innerWidth-insets.left-insets.right-3);
                FontMetrics metrics = area.getFontMetrics(area.getFont());
                int lines=1, used=0, gap=metrics.charWidth(' ');
                for (String word : area.getText().split("\\s+")) {
                    int wordWidth=metrics.stringWidth(word);
                    if (used>0 && used+gap+wordWidth>lineWidth) { lines++; used=0; }
                    if(wordWidth>lineWidth) { lines+=(wordWidth-1)/lineWidth; used=wordWidth%lineWidth; }
                    else used+=(used==0?0:gap)+wordWidth;
                }
                int height = lines*metrics.getHeight()+insets.top+insets.bottom+1;
                Dimension preferred = new Dimension(innerWidth,height);
                if(!preferred.equals(area.getPreferredSize())) area.setPreferredSize(preferred);
            }
            Dimension layoutPreferred = getLayout().preferredLayoutSize(this);
            Dimension preferred = new Dimension(width,Math.max(284,layoutPreferred.height));
            if(!preferred.equals(getPreferredSize())) setPreferredSize(preferred);
        }

        @Override protected void paintComponent(Graphics graphic) {
            Graphics2D g = quality(graphic);
            g.setColor(new Color(28, 66, 48, 22));
            g.fillRoundRect(1, 4, getWidth()-2, getHeight()-5, 20, 20);
            g.setPaint(new GradientPaint(0, 0, Color.WHITE, 0, getHeight(),
                    available ? hex(0xFBFDFB) : hex(0xF2F6F3)));
            g.fillRoundRect(1, 0, getWidth()-3, getHeight()-5, 20, 20);
            g.setColor(border);
            g.drawRoundRect(1, 0, getWidth()-4, getHeight()-6, 20, 20);
            g.setColor(palette.frame());
            g.drawLine(17, getHeight()-7, getWidth()-18, getHeight()-7);
            g.dispose();
        }
    }

    /** The face of an eight-card deck: original procedural illustration, not an external asset. */
    private static final class ArtworkPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private final ExtremeCard card;
        private final Palette palette;
        ArtworkPanel(ExtremeCard card, Palette palette) {
            this.card = card; this.palette = palette;
            setOpaque(false);
        }
        @Override protected void paintComponent(Graphics graphic) {
            Graphics2D g = quality(graphic);
            int w = getWidth(), h = getHeight();
            RoundRectangle2D shell = new RoundRectangle2D.Double(0, 0, w-1, h-1, 13, 13);
            g.setPaint(new GradientPaint(0, 0, palette.light(), w, h, palette.dark()));
            g.fill(shell);
            g.setClip(shell);
            g.setColor(new Color(255, 255, 255, 24));
            g.fillOval(-26, h-49, 120, 66);
            g.fillOval(w-74, -40, 112, 118);
            g.setColor(new Color(255, 255, 255, 54));
            g.drawRoundRect(4, 4, w-9, h-9, 10, 10);
            // The same organic decoration gives the eight faces a unified visual language.
            twig(g, 17, h+2, 59, -1.13, new Color(255, 255, 255, 67));
            twig(g, w-18, h+3, 66, -2.01, new Color(255, 255, 255, 70));
            star(g, w-27, 17, 5, new Color(255, 255, 255, 140));
            star(g, w-52, 29, 2.5, new Color(255, 255, 255, 115));
            star(g, 37, h-23, 3, new Color(255, 255, 255, 150));

            // Work in one coordinate system for clean scaling across screen sizes.
            double scale = Math.min(h/93.0, (w-63)/138.0);
            g.translate(w/2.0+8, h/2.0+1);
            g.scale(scale, scale);
            g.translate(-70, -46);
            g.setColor(new Color(255,255,255,44));
            g.fillOval(27, 6, 83, 83);
            g.setColor(new Color(255,255,255,92));
            g.setStroke(new BasicStroke(1));
            g.drawOval(24, 3, 89, 89);
            g.setColor(new Color(20,45,31,32));
            g.fillOval(33, 77, 78, 9);
            switch (card) {
                case EXACT_MOVE -> exactArt(g, palette);
                case SHIELD -> shieldArt(g, palette);
                case DICE_LOCK -> lockArt(g, palette);
                case DOUBLE_REWARD -> doubleArt(g, palette);
                case MANDATORY_QUESTION -> questionArt(g, palette);
                case BASE_EXIT -> castleArt(g, palette);
                case CONDITIONAL_REROLL -> rerollArt(g, palette);
                case SNAKE_IMMUNITY -> snakeArt(g, palette);
            }
            g.dispose();
        }
    }

    private static Color hex(int rgb) { return new Color(rgb); }
    private static Graphics2D quality(Graphics graphic) {
        Graphics2D g = (Graphics2D) graphic.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }
    private static void stroke(Graphics2D g, float width, Color color) {
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color);
    }
    private static Path2D path(double... coordinates) {
        Path2D p = new Path2D.Double();
        p.moveTo(coordinates[0], coordinates[1]);
        for (int i=2; i<coordinates.length; i+=2) p.lineTo(coordinates[i], coordinates[i+1]);
        p.closePath(); return p;
    }
    private static void gradientShape(Graphics2D g, Shape shape, Color light, Color dark, float y1, float y2) {
        g.setPaint(new GradientPaint(0, y1, light, 0, y2, dark));
        g.fill(shape);
    }
    private static void outlined(Graphics2D g, Shape shape, Color light, Color dark, Color edge, float y1, float y2) {
        gradientShape(g, shape, light, dark, y1, y2);
        stroke(g, 1.6f, edge); g.draw(shape);
    }
    private static void star(Graphics2D g, double x, double y, double radius, Color color) {
        g.setColor(color);
        g.fill(path(x, y-radius, x+radius*.26, y-radius*.26, x+radius, y,
                x+radius*.26, y+radius*.26, x, y+radius, x-radius*.26, y+radius*.26,
                x-radius, y, x-radius*.26, y-radius*.26));
    }
    /** Draw a small eucalyptus sprig with alternating tapered leaves. */
    private static void twig(Graphics2D original, double x, double y, double length, double angle, Color color) {
        Graphics2D g = (Graphics2D) original.create();
        g.translate(x,y); g.rotate(angle);
        stroke(g, 1.3f, color); g.drawLine(0,0,(int)length,0);
        for(int i=1;i<=4;i++) {
            double at = length*i/5;
            g.setColor(color);
            g.fill(new Ellipse2D.Double(at-8, -8, 17, 6));
            g.fill(new Ellipse2D.Double(at-4, 2, 17, 6));
        }
        g.dispose();
    }

    private static void exactArt(Graphics2D g, Palette palette) {
        // A stepped target and a directional arrow: precise movement.
        for (int i=0; i<3; i++) {
            int x=25+i*16, y=61-i*5;
            outlined(g, new RoundRectangle2D.Double(x,y,20,15,4,4),
                    hex(0xEDF7DF),hex(0xADD3AF),palette.ink(),y,y+15);
        }
        g.setColor(hex(0x245A52)); g.fillOval(50,15,58,58);
        outlined(g, new Ellipse2D.Double(50,10,58,58), hex(0xF7FFED),hex(0xB9E3C8),palette.ink(),10,68);
        g.setColor(hex(0x4B9C87)); g.fillOval(57,17,44,44);
        g.setColor(hex(0xE7F7E4)); g.fillOval(64,24,30,30);
        g.setColor(hex(0xD49C45)); g.fillOval(71,31,16,16);
        stroke(g, 5.5f, hex(0x375C4C)); g.drawLine(79,39,111,13);
        stroke(g, 3, hex(0xF8E6AE)); g.drawLine(79,37,110,11);
        outlined(g, path(110,4,119,9,110,20,103,15), hex(0xFFF2C2),hex(0xD7A34A),hex(0x805F2F),4,20);
    }

    private static Path2D shield(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        p.moveTo(x+w/2,y);
        p.quadTo(x+w*.77,y+h*.13,x+w,y+h*.18);
        p.lineTo(x+w*.94,y+h*.55);
        p.quadTo(x+w*.85,y+h*.83,x+w/2,y+h);
        p.quadTo(x+w*.15,y+h*.83,x+w*.06,y+h*.55);
        p.lineTo(x,y+h*.18); p.quadTo(x+w*.23,y+h*.13,x+w/2,y); p.closePath();
        return p;
    }
    private static void shieldArt(Graphics2D g, Palette palette) {
        g.setColor(hex(0x315B42)); g.fill(shield(39,15,66,69));
        outlined(g,shield(36,9,67,69),hex(0xFFF2BF),hex(0xBE9A59),hex(0x3C6647),9,78);
        outlined(g,shield(44,17,51,51),hex(0x9CD6A2),hex(0x397F59),hex(0x528963),17,68);
        g.setColor(new Color(255,255,255,47)); g.fill(path(70,19,49,26,51,47,70,63));
        stroke(g, 7, hex(0x31704C)); g.drawLine(55,42,65,52);g.drawLine(65,52,84,32);
        stroke(g, 5, hex(0xFFF2C6)); g.drawLine(55,40,65,50); g.drawLine(65,50,84,30);
        star(g,101,15,6,hex(0xFFF0C3));
    }

    private static void die(Graphics2D original, double x, double y, double size, double rotation,
                            int number, Color edge) {
        Graphics2D g = (Graphics2D) original.create();
        g.translate(x,y);g.rotate(rotation, size/2,size/2);
        g.setColor(edge);g.fillRoundRect(0,4,(int)size,(int)size,10,10);
        Shape face=new RoundRectangle2D.Double(0,0,size,size,10,10);
        outlined(g,face,hex(0xFFFFF3),hex(0xCCD8DF),edge,0,(float)size);
        g.setColor(new Color(255,255,255,120));g.fillRoundRect(5,4,(int)size-10,4,4,4);
        double[][] coords = switch(number) {
            case 1 -> new double[][]{{.5,.5}};
            case 2 -> new double[][]{{.27,.27},{.73,.73}};
            case 3 -> new double[][]{{.27,.27},{.5,.5},{.73,.73}};
            default -> new double[][]{{.27,.27},{.73,.27},{.5,.5},{.27,.73},{.73,.73}};
        };
        g.setColor(edge);
        for(double[] p:coords) g.fill(new Ellipse2D.Double(p[0]*size-size*.07,p[1]*size-size*.07,size*.14,size*.14));
        g.dispose();
    }
    private static void lockArt(Graphics2D g, Palette palette) {
        die(g,30,21,43,-.19,3,hex(0x4B5582));
        die(g,63,12,38,.20,5,hex(0x4B5582));
        stroke(g, 8, hex(0x706052));g.draw(new Arc2D.Double(78,30,29,36,0,180,Arc2D.OPEN));
        stroke(g, 5, hex(0xFBEAC2));g.draw(new Arc2D.Double(78,29,29,36,0,180,Arc2D.OPEN));
        outlined(g,new RoundRectangle2D.Double(70,48,46,32,8,8),
                hex(0xFFE19B),hex(0xD6A24D),hex(0x896238),48,80);
        g.setColor(hex(0x6E583C));g.fillOval(89,55,9,9);g.fillRoundRect(92,61,3,8,2,2);
    }

    private static void coin(Graphics2D g, int cx, int cy, int radius) {
        g.setColor(hex(0x95661E));g.fillOval(cx-radius,cy-radius+3,radius*2,radius*2);
        outlined(g,new Ellipse2D.Double(cx-radius,cy-radius,radius*2,radius*2),
                hex(0xFFEDB4),hex(0xDDA943),hex(0xBB852F),cy-radius,cy+radius);
        stroke(g, 1.4f, hex(0xFCEFBB));g.drawOval(cx-radius+4,cy-radius+4,radius*2-8,radius*2-8);
        star(g,cx,cy,radius*.5,hex(0xB07B2D));
    }
    private static void doubleArt(Graphics2D g, Palette palette) {
        for(int i=0;i<4;i++){
            int x=38+i*1,y=73-i*7;
            outlined(g,new RoundRectangle2D.Double(x,y,43,9,7,7),
                    hex(0xFFE4A0),hex(0xD49C3D),hex(0xA7762B),y,y+9);
        }
        coin(g,59,44,22);
        coin(g,87,34,24);
        outlined(g,new RoundRectangle2D.Double(79,55,39,25,10,10),
                hex(0xFFF4CC),hex(0xE3B65C),hex(0x946628),55,80);
        g.setFont(new Font(Font.DIALOG,Font.BOLD,18));
        g.setColor(hex(0x805521));g.drawString("×2",84,73);
        star(g,39,17,7,hex(0xFFF3C8));star(g,113,12,4,hex(0xFFF3C8));
    }

    private static void questionArt(Graphics2D g, Palette palette) {
        Shape sheet = new RoundRectangle2D.Double(45,15,54,60,9,9);
        g.setColor(hex(0x8B5054));g.fill(new RoundRectangle2D.Double(48,19,54,60,9,9));
        outlined(g,sheet,hex(0xFFF4DC),hex(0xE8C9AD),hex(0x985F59),15,75);
        outlined(g,new RoundRectangle2D.Double(35,12,72,11,5,5),
                hex(0xFFEFCC),hex(0xD6A28F),hex(0x995F58),12,23);
        outlined(g,new RoundRectangle2D.Double(35,65,76,12,5,5),
                hex(0xFFF1CD),hex(0xD6A28F),hex(0x995F58),65,77);
        g.setColor(hex(0xAC665F));g.setFont(new Font(Font.DIALOG,Font.BOLD,42));
        g.drawString("?",58,58);
        star(g,112,26,6,hex(0xFFE6CD));
    }

    private static void castleArt(Graphics2D g, Palette palette) {
        Color edge=hex(0x725D46);
        Shape wall=path(34,31,34,15,44,15,44,24,52,24,52,15,62,15,62,29,82,29,82,15,
                92,15,92,24,100,24,100,15,110,15,110,67,34,67);
        g.setColor(hex(0x655340));g.translate(1,3);g.fill(wall);g.translate(-1,-3);
        outlined(g,wall,hex(0xF6E5BD),hex(0xC6A779),edge,15,67);
        stroke(g,1,hex(0xAE9272));for(int y=34;y<=59;y+=9) {g.drawLine(36,y,62,y);g.drawLine(84,y,108,y);}
        Path2D gate=new Path2D.Double();gate.moveTo(61,67);gate.lineTo(61,49);gate.quadTo(72,32,83,49);
        gate.lineTo(83,67);gate.closePath();outlined(g,gate,hex(0x7F6E51),hex(0x3F4A32),edge,40,67);
        outlined(g,path(60,67,84,67,95,83,48,83),hex(0xF0D6A2),hex(0xB69A6E),edge,67,83);
        outlined(g,path(67,56,77,56,77,69,85,69,72,83,59,69,67,69),
                hex(0xE5F2B8),hex(0x81B36B),hex(0x597C48),56,83);
        stroke(g,2,edge);g.drawLine(73,5,73,25);
        g.setColor(hex(0xBC674B));g.fill(path(73,5,92,11,73,16));
    }

    private static void rerollArt(Graphics2D g, Palette palette) {
        stroke(g,6,hex(0x315D79));g.draw(new Arc2D.Double(34,10,75,75,43,146,Arc2D.OPEN));
        g.draw(new Arc2D.Double(34,10,75,75,223,146,Arc2D.OPEN));
        stroke(g,4,hex(0xDDF8FF));g.draw(new Arc2D.Double(34,8,75,75,43,146,Arc2D.OPEN));
        g.draw(new Arc2D.Double(34,8,75,75,223,146,Arc2D.OPEN));
        outlined(g,path(31,44,43,41,31,58),hex(0xE4FAFF),hex(0x93CEDE),hex(0x3B708D),41,58);
        outlined(g,path(112,48,100,50,111,34),hex(0xE4FAFF),hex(0x93CEDE),hex(0x3B708D),34,50);
        die(g,49,25,46,-.13,2,hex(0x436C89));
        star(g,106,15,5,hex(0xDDF8FF));
    }

    private static void snakeArt(Graphics2D g, Palette palette) {
        outlined(g,shield(41,7,65,70),hex(0xF4F3C9),hex(0xC9D8A2),hex(0x627B48),7,77);
        Path2D body=new Path2D.Double();body.moveTo(59,62);
        body.curveTo(45,47,95,49,87,36);body.curveTo(79,23,51,45,58,29);body.curveTo(61,22,72,20,83,22);
        stroke(g,12,hex(0x3F6344));g.draw(body);
        stroke(g,9,hex(0x72AB64));g.draw(body);
        g.setColor(hex(0x9CD387));g.fillOval(76,15,21,15);
        g.setColor(hex(0x294A35));g.fillOval(87,18,3,3);
        stroke(g,1.5f,hex(0xA75850));g.drawLine(96,24,102,26);
        stroke(g,7,hex(0xFDF8D5));g.drawLine(47,64,101,15);
        stroke(g,4,hex(0xA86B57));g.drawLine(47,64,101,15);
    }

    /** A gold coin matching the deck's illustrated price tokens. */
    private static final class CardIcon implements Icon {
        private final int size;
        CardIcon(ExtremeCard card, int size) { this.size = size; }
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }
        @Override public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = quality(graphics);
            g.translate(x,y);
            g.scale(size/36.0,size/36.0);
            coin(g,18,16,14);
            g.dispose();
        }
    }

}
