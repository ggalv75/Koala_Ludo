package View;

import Model.*;
import View.GameSounds.SoundEffect;
import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.geom.Path2D;
import java.awt.*;
import java.util.List;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.function.Function;

public final class GameBoardView extends JPanel implements GameListener {
    private static final long serialVersionUID = 1L;
    private final BoardCanvas canvas;
    private final JLabel clock = Theme.label("00:00:00",24,true);
    private final JLabel level = Theme.label("",14,false);
    private final JLabel turn = Theme.label("",18,true);
    private final JLabel snakeImmunity = Theme.label("חסינות מנחשים פעילה עד סוף התור",13,true);
    private final DieFace die = new DieFace();
    /** Boost / UltraBoost die, shown only when the throw has one (FR-15, FR-21). */
    private final DieFace multiplierDie = new DieFace();
    /** Name under the multiplier die (Boost / UltraBoost), so the two dice are not confused. */
    private final JLabel multiplierCaption = Theme.label("",12,true);
    private JPanel multiplierColumn;
    private final JLabel rollInfo = Theme.label("",14,false);
    /** FR-15, FR-16: multiplier die value and steps on the track; hidden when there is no multiplier. */
    private final JLabel multiplierInfo = Theme.label("",13,false);
    private final JLabel trackStepsInfo = Theme.label("",13,false);
    private final JButton exit;
    private final JButton rollButton = createGameButton("הטלת קובייה",true);
    private final JLabel status = Theme.label("",14,false);
    private final JPanel playersList = new JPanel(new GridLayout(0,1,0,6));
    private JPanel playersCard;
    private final JTextArea log = new JTextArea();
    private final LongSupplier elapsedSeconds;
    private final Timer clockTimer;
    private GameState displayedState;
    private final List<VisualEvent> pendingVisualEvents = new ArrayList<>();
    private final Deque<VisualFrame> visualFrames = new ArrayDeque<>();
    private final List<Runnable> afterVisualSequence = new ArrayList<>();
    private MovementVisual lastMovement;
    private boolean visualSequenceRunning;
    private Timer surpriseTimer;
    private final JLabel surpriseInfo = Theme.label("",14,true);
    private JPanel surpriseCard;
    private final JButton shopButton = createShopButton();
    private final Runnable onOpenShop;
    private final ToIntFunction<Player> coinsOf;
    private final Function<Player, Set<ExtremeCard>> cardsOn;

    private boolean shopOpen;
    private boolean disposed;

    private interface VisualEvent { }

    private static final class MovementVisual implements VisualEvent {
        private final Move move;
        private PieceInteractionEvent interaction;
        private PlayerFinishEvent playerFinish;

        private MovementVisual(Move move) { this.move = move; }
    }

    private record SurpriseVisual(SurpriseEvent event) implements VisualEvent { }

    private record VisualFrame(GameState state,VisualEvent event, Map<Integer,Integer> steps) { }
    private final GameSounds sounds;


	/** Board without audio (used by tests and anywhere sound is not needed). */
	public GameBoardView(LongSupplier elapsedSeconds,Runnable onRoll,IntConsumer onPieceClick,Runnable onExit) {
	    this(elapsedSeconds,onRoll,onPieceClick,onExit,GameSounds.silent());
	}
	
	/** Board with audio, preserving compatibility with existing callers. */
	public GameBoardView(LongSupplier elapsedSeconds,Runnable onRoll,IntConsumer onPieceClick,Runnable onExit,
	                     GameSounds sounds) {
	    this(elapsedSeconds,onRoll,onPieceClick,onExit,sounds,
	            () -> { },
	            player -> 0,
	            player -> Set.of());
	}
	
	/** Initializes the board with audio and Extreme shop support. */
	public GameBoardView(LongSupplier elapsedSeconds,Runnable onRoll,IntConsumer onPieceClick,Runnable onExit,
	                     GameSounds sounds,Runnable onOpenShop,ToIntFunction<Player> coinsOf,
	                     Function<Player,Set<ExtremeCard>> cardsOn) {
	
	    this.elapsedSeconds = elapsedSeconds;
	    this.sounds = Objects.requireNonNull(sounds);
	    this.onOpenShop = Objects.requireNonNull(onOpenShop);
	    this.coinsOf = Objects.requireNonNull(coinsOf);
	    this.cardsOn = Objects.requireNonNull(cardsOn);
	
	    this.canvas = new BoardCanvas(pieceId -> {
	        if (!visualSequenceRunning && !shopOpen && !disposed) {
	            onPieceClick.accept(pieceId);
	        }
	    });
	
	    canvas.setOnSquareLanded(() -> sounds.play(SoundEffect.STEP));
	    canvas.setOpaque(false);
	    setLayout(new BorderLayout(0,10));
	    setBackground(Theme.KOALA_BACKGROUND);
	    setBorder(BorderFactory.createEmptyBorder(10,14,10,14));
	
	    JPanel header = new JPanel(new BorderLayout());
	    header.setOpaque(false);
	
	    JLabel gameTitle = Theme.label("לודו קואלה",24,true);
	    gameTitle.setForeground(Theme.KOALA_PRIMARY_DARK);
	    header.add(gameTitle,BorderLayout.LINE_START);
	
	    exit = createGameButton("יציאה למסך הפתיחה",false);
	    exit.setName("board-exit");
	    exit.addActionListener(e -> onExit.run());
	
	    JPanel headerActions = new JPanel(new FlowLayout(FlowLayout.LEADING,8,0));
	    headerActions.setOpaque(false);
	
	    headerActions.add(new SoundToggle(SoundToggle.Kind.MUSIC,sounds));
	    headerActions.add(new SoundToggle(SoundToggle.Kind.EFFECTS,sounds));
	
	    // Extreme shop button.
	    shopButton.setName("shop-button");
	    shopButton.setVisible(false);
	    shopButton.setEnabled(false);
	
	    shopButton.addActionListener(e -> {
	        if (canOpenShop()) {
	            this.onOpenShop.run();
	        }
	    });
	
	    // Extreme: place the highlighted shop button to the right of the sound controls.
	    headerActions.add(shopButton, 0);
	    headerActions.add(exit);
	    header.add(headerActions, BorderLayout.LINE_END);
	
	    add(header,BorderLayout.NORTH);
	
	    JPanel boardCard = createBoardCard();
	    boardCard.add(canvas,BorderLayout.CENTER);
	
	    add(boardCard,BorderLayout.CENTER);
	    add(createSidePanel(onRoll),BorderLayout.LINE_START);
	
	    clockTimer = new Timer(1000,e -> clock.setText(
	            GameClock.format(elapsedSeconds.getAsLong())));
	
	    clockTimer.start();
	}
	
	/** Whether the current game allows opening the Extreme shop. */
	public boolean canOpenShop() {
	    return !disposed
	            && !shopOpen
	            && displayedState != null
	            && displayedState.difficulty().hasCards()
	            && displayedState.cardWindow() != CardWindow.CLOSED
	            && !visualSequenceRunning
	            && !canvas.isBusy()
	            && !die.isRolling()
	            && !multiplierDie.isRolling();
	}

	/** Prevent board actions while the modal shop is open. */
	public void setShopOpen(boolean open) {
	    shopOpen = open;
	    updateRollButton();
	}

	/** Refresh shop visibility and availability. */
	private void updateShopButton() {
	    boolean extreme = displayedState != null
	            && displayedState.difficulty().hasCards();

	    shopButton.setVisible(extreme);
	    shopButton.setEnabled(canOpenShop());

	    shopButton.setToolTipText(
	            canOpenShop()
	                    ? "פתיחת חנות הקלפים"
	                    : "החנות אינה זמינה בשלב הנוכחי של התור"
	    );
	}

    /** Paint the game screen using the shared Koala gradient. */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setPaint(new GradientPaint(0, 0, new Color(232, 244, 236), 0, getHeight(), new Color(195, 221, 208)));
        g2.fillRect(0,0,getWidth(),getHeight());
        g2.dispose();
    }

    /** Create the rounded forest-themed board container. */
    private static JPanel createBoardCard() {
        JPanel card = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);

                int w = getWidth();
                int h = getHeight();

                // Soft shadow.
                g2.setColor(new Color(24,70,52,58));
                g2.fillRoundRect(3,4,w - 5,h - 5,28,28);

                // Forest gradient.
                g2.setPaint(new GradientPaint(0,0,new Color(214,236,220),w,h,new Color(146,191,165)));
                g2.fillRoundRect(1,1,w - 5,h - 6,28,28);

                // Subtle eucalyptus decorations in the side margins.
                int margin = Math.max(0,(w - h) / 2);

                if (margin >= 70) {
                    double scale = Math.min(1.35,(margin - 24) / 100.0);

                    Graphics2D left = (Graphics2D) g2.create();
                    left.clipRect(10,10,margin - 20,h - 20);
                    drawForestBranch(left,margin / 2.0,h * 0.28,scale,-0.25);
                    left.dispose();

                    Graphics2D right = (Graphics2D) g2.create();
                    right.clipRect(w - margin + 10,10,margin - 20,h - 20);
                    drawForestBranch(right,w - margin / 2.0,h * 0.72,scale,Math.PI - 0.25);
                    right.dispose();
                }

                // Rounded outline.
                g2.setColor(new Color(95,150,120));
                g2.drawRoundRect(1,1,w - 5,h - 6,28,28);
                g2.dispose();
            }
        };

        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        return card;
    }

    /** Paint a subtle eucalyptus branch without external images. */
    private static void drawForestBranch(Graphics2D g,double x,double y,double scale,double angle) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x,y);
        g2.rotate(angle);
        g2.scale(scale,scale);

        // Branch stem.
        g2.setColor(new Color(77,136,104,95));
        g2.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g2.draw(new java.awt.geom.QuadCurve2D.Double(-10,78,22,0,0,-78));

        // Eucalyptus leaves.
        for (int i = 0; i < 5; i++) {
            int leafY = -65 + i * 29;

            Graphics2D left = (Graphics2D) g2.create();
            left.translate(-9,leafY);
            left.rotate(-0.85);
            left.setColor(new Color(77,136,104,78));
            left.fillOval(-10,-22,20,44);
            left.dispose();

            Graphics2D right = (Graphics2D) g2.create();
            right.translate(17,leafY + 12);
            right.rotate(0.85);
            right.setColor(new Color(77,136,104,78));
            right.fillOval(-10,-22,20,44);
            right.dispose();
        }

        g2.dispose();
    }

    /** Create a rounded action button using the Koala theme. */
    private static JButton createGameButton(String text,boolean primary) {
        JButton button = new JButton(text) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);

                Color fill;

                if (!isEnabled()) {
                    fill = new Color(226,233,228);
                } else if (primary) {
                    fill = getModel().isPressed()
                            ? Theme.KOALA_PRIMARY_DARK
                            : getModel().isRollover()
                            ? new Color(47,130,99)
                            : Theme.KOALA_PRIMARY;
                } else {
                    fill = getModel().isPressed()
                            ? new Color(220,236,225)
                            : getModel().isRollover()
                            ? new Color(235,244,239)
                            : Color.WHITE;
                }

                g2.setColor(fill);
                g2.fillRoundRect(0,0,getWidth() - 1,getHeight() - 1,14,14);

                if (!primary || isFocusOwner()) {
                    g2.setColor(isFocusOwner() ? Theme.KOALA_PRIMARY : Theme.KOALA_BORDER);
                    g2.drawRoundRect(0,0,getWidth() - 1,getHeight() - 1,14,14);
                }

                g2.dispose();
                super.paintComponent(g);
            }
        };

        button.setFont(Theme.font(15,true));
        button.setForeground(primary ? Color.WHITE : Theme.KOALA_PRIMARY_DARK);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setRolloverEnabled(true);
        button.setBorder(BorderFactory.createEmptyBorder(10,20,10,20));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }
    
    /**
     * Creates the highlighted Extreme shop button.
     * Uses a dedicated gold palette without affecting other game controls.
     */
    private static JButton createShopButton() {
        JButton button = new JButton("חנות הקלפים") {
            private static final long serialVersionUID = 1L;
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill;
                // Extreme: distinguish normal, hover, pressed and disabled states.
                if (!isEnabled()) {
                    fill = new Color(224, 216, 190);
                } else if (getModel().isPressed()) {
                    fill = new Color(194, 147, 43);
                } else if (getModel().isRollover()) {
                    fill = new Color(218, 169, 62);
                } else {
                    fill = new Color(232, 189, 85);
                }
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.setColor(isEnabled()
                        ? new Color(196, 154, 55)
                        : new Color(201, 193, 169));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                // Preserve keyboard accessibility with a subtle focus indicator.
                if (isEnabled() && isFocusOwner()) {
                    g2.setColor(new Color(89, 67, 19));
                    g2.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 10, 10);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        button.setFont(Theme.font(14, true));
        button.setForeground(new Color(89, 67, 19));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setRolloverEnabled(true);
        button.setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        // A compact storefront symbol, drawn locally to match the other header icons.
        Icon storefront = new ShopIcon();
        button.setIcon(storefront);
        button.setDisabledIcon(storefront);
        button.setIconTextGap(7);
        button.setHorizontalTextPosition(SwingConstants.LEFT);
        button.setHorizontalAlignment(SwingConstants.CENTER);
        // Let the text, icon and padding determine the compact size rather than a fixed 270px width.
        button.getAccessibleContext().setAccessibleName("פתיחת חנות הקלפים");
        return button;
    }

    /** Storefront with a striped canopy, display window and entrance. */
    private static final class ShopIcon implements Icon {
        private static final int SIZE = 20;

        @Override public int getIconWidth() { return SIZE; }
        @Override public int getIconHeight() { return SIZE; }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color ink = component.isEnabled() ? new Color(89, 67, 19) : new Color(136, 126, 100);
            g.setColor(ink);
            g.setStroke(new BasicStroke(1.55f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            // Facade, doorway and shop window.
            g.drawRoundRect(4, 8, 12, 10, 2, 2);
            g.drawRect(11, 12, 3, 6);
            g.drawRoundRect(6, 11, 3, 3, 1, 1);
            // Awning with four scalloped sections.
            Path2D awning = new Path2D.Double();
            awning.moveTo(5, 3);
            awning.lineTo(15, 3);
            awning.lineTo(18, 7);
            awning.quadTo(18, 10, 16, 10);
            awning.quadTo(14, 10, 14, 8);
            awning.quadTo(14, 10, 12, 10);
            awning.quadTo(10, 10, 10, 8);
            awning.quadTo(10, 10, 8, 10);
            awning.quadTo(6, 10, 6, 8);
            awning.quadTo(6, 10, 4, 10);
            awning.quadTo(2, 10, 2, 7);
            awning.closePath();
            g.setColor(component.isEnabled() ? new Color(255, 229, 153) : new Color(234, 228, 208));
            g.fill(awning);
            g.setColor(ink);
            g.draw(awning);
            g.drawLine(8, 3, 7, 7);
            g.drawLine(12, 3, 13, 7);
            g.drawLine(2, 7, 18, 7);
            g.dispose();
        }
    }

    /** Builds the sidebar containing game status, dice controls, players and event log. */
    private JComponent createSidePanel(Runnable onRoll) {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side,BoxLayout.Y_AXIS));
        side.setOpaque(false);
        JPanel info = roundedPanel(new BorderLayout(0,7),new Color(255,254,250),Theme.KOALA_BORDER);
        JPanel infoTop = new JPanel(new BorderLayout(8,0));
        infoTop.setOpaque(false);
        clock.setFont(Theme.font(22,true));
        clock.setForeground(Theme.KOALA_PRIMARY_DARK);
        clock.setHorizontalAlignment(SwingConstants.RIGHT);
        level.setForeground(Theme.KOALA_MUTED);
        infoTop.add(clock,BorderLayout.EAST);
        infoTop.add(level,BorderLayout.WEST);
        info.add(infoTop,BorderLayout.NORTH);
        turn.setForeground(Theme.KOALA_TEXT);
        turn.setHorizontalAlignment(SwingConstants.RIGHT);
        turn.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        info.add(turn,BorderLayout.CENTER);
        snakeImmunity.setName("snake-immunity");
        snakeImmunity.setHorizontalAlignment(SwingConstants.CENTER);
        snakeImmunity.setOpaque(true);
        snakeImmunity.setBackground(Theme.SAFE_SOFT);
        snakeImmunity.setForeground(Theme.KOALA_PRIMARY_DARK);
        snakeImmunity.setBorder(BorderFactory.createEmptyBorder(3,4,3,4));
        snakeImmunity.setVisible(false);
        info.add(snakeImmunity,BorderLayout.SOUTH);
        side.add(fullWidth(info,125));
        side.add(Box.createVerticalStrut(10));
        JPanel dice = roundedPanel(new BorderLayout(0,8),new Color(255,254,250),Theme.KOALA_BORDER);
        JLabel diceTitle = Theme.label("הטלת קובייה",16,true);
        diceTitle.setForeground(Theme.KOALA_TEXT);
        diceTitle.setHorizontalAlignment(SwingConstants.RIGHT);
        dice.add(diceTitle,BorderLayout.NORTH);
        JPanel dieRow = new JPanel(new BorderLayout(8,0));
        dieRow.setOpaque(false);
        // BoxLayout skips hidden components, so at Easy the step die keeps the whole width.
        JPanel diceFaces = new JPanel();
        diceFaces.setLayout(new BoxLayout(diceFaces,BoxLayout.LINE_AXIS));
        diceFaces.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        diceFaces.setOpaque(false);
        diceFaces.add(captionedDie(die,Theme.label("קובייה",12,true)));
        multiplierDie.setName("multiplier-die");
        multiplierDie.setVisible(false);
        multiplierCaption.setName("multiplier-caption");
        multiplierColumn = captionedDie(multiplierDie,multiplierCaption);
        multiplierColumn.setVisible(false);
        diceFaces.add(Box.createHorizontalStrut(6));
        diceFaces.add(multiplierColumn);
        dieRow.add(diceFaces,BorderLayout.CENTER);
        dieRow.add(rollInfoColumn(),BorderLayout.EAST);
        dice.add(dieRow,BorderLayout.CENTER);
        JPanel diceBottom = new JPanel(new BorderLayout(0,6));
        diceBottom.setOpaque(false);
        rollButton.setName("roll-button");
        rollButton.addActionListener(e -> startVisualRoll(onRoll));
        rollButton.setPreferredSize(new Dimension(260,40));
        diceBottom.add(rollButton,BorderLayout.NORTH);
        status.setFont(Theme.font(13,false));
        status.setForeground(Theme.KOALA_MUTED);
        status.setVerticalAlignment(SwingConstants.CENTER);
        status.setHorizontalAlignment(SwingConstants.RIGHT);
        status.setPreferredSize(new Dimension(260,22));
        diceBottom.add(status,BorderLayout.SOUTH);
        dice.add(diceBottom,BorderLayout.SOUTH);
        side.add(fullWidth(dice,222));
        side.add(Box.createVerticalStrut(10));
        surpriseCard = roundedPanel(new BorderLayout(),new Color(255,248,221),Theme.KOALA_BORDER);
        surpriseInfo.setName("surprise-info");
        surpriseInfo.setHorizontalAlignment(SwingConstants.RIGHT);
        surpriseInfo.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        surpriseInfo.setForeground(Theme.KOALA_PRIMARY_DARK);
        surpriseCard.add(surpriseInfo,BorderLayout.CENTER);
        surpriseCard.setVisible(false);
        side.add(fullWidth(surpriseCard,100));
        side.add(Box.createVerticalStrut(10));
        playersCard = roundedPanel(new BorderLayout(0,8),new Color(255,254,250),Theme.KOALA_BORDER);
        playersCard.setName("board-players-card");
        JLabel playersTitle = Theme.label("שחקנים",16,true);
        playersTitle.setForeground(Theme.KOALA_TEXT);
        playersTitle.setHorizontalAlignment(SwingConstants.RIGHT);
        playersCard.add(playersTitle,BorderLayout.NORTH);
        playersList.setOpaque(false);
        playersList.setName("board-players-list");
        playersList.setBorder(BorderFactory.createEmptyBorder(0,10,0,10));
        playersCard.add(playersList,BorderLayout.CENTER);
        side.add(fullWidth(playersCard,150));
        side.add(Box.createVerticalStrut(10));
        JPanel logCard = roundedPanel(new BorderLayout(0,7),new Color(255,254,250),Theme.KOALA_BORDER);
        JLabel logTitle = Theme.label("מהלך המשחק",16,true);
        logTitle.setForeground(Theme.KOALA_TEXT);
        logTitle.setHorizontalAlignment(SwingConstants.RIGHT);
        logCard.add(logTitle,BorderLayout.NORTH);
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(Theme.font(13,false));
        log.setForeground(Theme.KOALA_TEXT);
        log.setBackground(Theme.KOALA_ROW_BACKGROUND);
        log.setMargin(new Insets(8,8,8,8));
        log.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
        JScrollPane logScroll = new JScrollPane(log);
        logScroll.setName("board-log-scroll");
        logScroll.setBorder(BorderFactory.createLineBorder(Theme.KOALA_BORDER));
        styleBoardScrollPane(logScroll, 12);
        logCard.add(logScroll,BorderLayout.CENTER);
        side.add(fullWidth(logCard,180));
        JScrollPane sidebar = new JScrollPane(side,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sidebar.setName("board-sidebar-scroll");
        sidebar.setBorder(null);
        sidebar.setOpaque(false);
        sidebar.getViewport().setOpaque(false);
        sidebar.setPreferredSize(new Dimension(338,700));
        styleBoardScrollPane(sidebar, 16);
        return sidebar;
    }

    /** Match the slim green scroll bars used in questions and rules; change only this board's panes. */
    private static void styleBoardScrollPane(JScrollPane pane, int unitIncrement) {
        JScrollBar bar = pane.getVerticalScrollBar();
        bar.setUI(new BoardScrollBarUI());
        bar.setPreferredSize(new Dimension(13, 0));
        bar.setUnitIncrement(unitIncrement);
        pane.setWheelScrollingEnabled(true);
    }

    /** Rounded green thumb without the default Swing blue chrome or arrow buttons. */
    private static final class BoardScrollBarUI extends BasicScrollBarUI {
        @Override protected void configureScrollBarColors() {
            thumbColor = new Color(160, 199, 177);
            trackColor = Theme.KOALA_BACKGROUND;
        }

        @Override protected JButton createDecreaseButton(int orientation) { return hiddenArrow(); }
        @Override protected JButton createIncreaseButton(int orientation) { return hiddenArrow(); }

        private static JButton hiddenArrow() {
            JButton button = new JButton();
            Dimension zero = new Dimension(0, 0);
            button.setPreferredSize(zero);
            button.setMinimumSize(zero);
            button.setMaximumSize(zero);
            button.setFocusable(false);
            return button;
        }

        @Override protected Dimension getMinimumThumbSize() { return new Dimension(9, 28); }

        @Override protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
            graphics.setColor(trackColor);
            graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
        }

        @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
            if (bounds.isEmpty() || !component.isEnabled()) return;
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(isDragging ? Theme.KOALA_PRIMARY_DARK
                    : isThumbRollover() ? Theme.KOALA_PRIMARY : thumbColor);
            g.fillRoundRect(bounds.x + 3, bounds.y + 2, Math.max(1, bounds.width - 6),
                    Math.max(1, bounds.height - 4), 10, 10);
            g.dispose();
        }
    }

    /** Creates a rounded panel with a custom background and border. */
    private static JPanel roundedPanel(LayoutManager layout,Color background,Color outline) {
        JPanel panel = new JPanel(layout) {
            /** Paints the panel's rounded background and outline. */
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(background);
                g2.fillRoundRect(0,0,getWidth() - 1,getHeight() - 1,18,18);
                g2.setColor(outline);
                g2.drawRoundRect(0,0,getWidth() - 1,getHeight() - 1,18,18);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
        return panel;
    }

    /** Sets consistent width constraints for sidebar sections. */
    private static JComponent fullWidth(JComponent component,int height) {
        component.setAlignmentX(Component.CENTER_ALIGNMENT);
        component.setMinimumSize(new Dimension(0,height));
        component.setPreferredSize(new Dimension(320,height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        return component;
    }

    /** Preserve every committed movement in the order published by the Model. */
    @Override
    public void onPieceMoved(Move move) {
        lastMovement = new MovementVisual(Objects.requireNonNull(move));
        pendingVisualEvents.add(lastMovement);
    }

    @Override
    public void onPieceInteraction(PieceInteractionEvent event) {
        ensureMovementVisual().interaction = event;
    }

    @Override
    public void onPlayerFinished(PlayerFinishEvent event) {
        ensureMovementVisual().playerFinish = event;
    }

    /** Observer callback: present the surprise after the movement that triggered it. */
    @Override
    public void onSurpriseDrawn(SurpriseEvent event) {
        pendingVisualEvents.add(new SurpriseVisual(Objects.requireNonNull(event)));
        lastMovement = null;
    }

    private MovementVisual ensureMovementVisual() {
        if (lastMovement == null) {
            lastMovement = new MovementVisual(null);
            pendingVisualEvents.add(lastMovement);
        }
        return lastMovement;
    }

    /** Refreshes the board and sidebar from the latest game state. */
    @Override
    public void onStateChanged(GameState state) {
        displayedState = state;
        exit.setEnabled(state.phase() != GameState.Phase.GAME_OVER);
        enqueueVisualFrames(state);
        clock.setText(GameClock.format(elapsedSeconds.getAsLong()));
        level.setText("רמת קושי: " + state.difficulty().displayName());
        Player current = state.currentPlayer();
        turn.setText("התור של " + current.name());
        turn.setIcon(KoalaPiecePainter.icon(current.color(),24));
        snakeImmunity.setVisible(state.snakeImmunityActive());
        DiceRoll latest = state.latestRoll();
        die.setValue(latest == null ? 0 : latest.value());
        updateMultiplierDie(state,latest);
        if (!die.isRolling()) showRollText(state);
        updateRollButton();
        String feedback = state.feedbackMessage();
        status.setText(feedback != null ? feedback : state.phase() == GameState.Phase.GAME_OVER ? "המשחק הסתיים" : "התור של " + current.name());
        status.setToolTipText(feedback);
        updatePlayers(state);
        log.setText(buildLogText(state));
        log.setCaretPosition(0);
        log.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
    }

    /**
     * Reconstruct intermediate piece positions from the final state and ordered
     * movement/capture events. These maps belong to the View only.
     */
    private void enqueueVisualFrames(GameState state) {
        if (pendingVisualEvents.isEmpty()) {
            if (!visualSequenceRunning) canvas.setState(state);
            return;
        }
        List<VisualEvent> events = List.copyOf(pendingVisualEvents);
        pendingVisualEvents.clear();
        lastMovement = null;
        Map<Integer,Integer> steps = new HashMap<>();
        for (Piece piece : state.pieces()) steps.put(piece.id(),piece.step());

        for (int i = events.size() - 1; i >= 0; i--) {
            if (!(events.get(i) instanceof MovementVisual movement)) continue;
            if (movement.interaction != null && movement.interaction.capture() != null) {
                PieceInteractionEvent.Capture capture = movement.interaction.capture();
                Piece victim = state.piece(capture.pieceId());
                int previousStep = state.board().route(victim.color()).indexOf(capture.square());
                steps.put(victim.id(),previousStep);
            }
            if (movement.move != null) {
                steps.put(movement.move.pieceId(),movement.move.fromStep());
            }
        }

        for (VisualEvent event : events) {
            if (event instanceof MovementVisual movement) {
                if (movement.move != null) {
                    steps.put(movement.move.pieceId(),movement.move.toStep());
                }
                if (movement.interaction != null && movement.interaction.capture() != null) {
                    steps.put(movement.interaction.capture().pieceId(),Piece.IN_CASTLE);
                }
            }
            visualFrames.addLast(new VisualFrame(state,event,Map.copyOf(steps)));
        }
        if (!visualSequenceRunning) {
            visualSequenceRunning = true;
            canvas.setInteractionBlocked(true);
            advanceVisualSequence();
        }
    }

    /** Play each movement and surprise once, without allowing input between frames. */
    private void advanceVisualSequence() {
        while (!visualFrames.isEmpty()) {
            VisualFrame frame = visualFrames.removeFirst();
            if (frame.event() instanceof SurpriseVisual surprise) {
                canvas.setState(frame.state(),null,null,null,frame.steps());
                showSurprise(surprise.event(),frame.state());
                surpriseTimer = new Timer(1100,event -> {
                    Timer source = (Timer) event.getSource();
                    source.stop();
                    if (source != surpriseTimer) return;
                    surpriseTimer = null;
                    advanceVisualSequence();
                });
                surpriseTimer.setRepeats(false);
                surpriseTimer.start();
                updateRollButton();
                return;
            }
            MovementVisual movement = (MovementVisual) frame.event();
            canvas.setState(frame.state(),movement.move,movement.interaction,
                    movement.playerFinish,frame.steps());
            if (canvas.isBusy()) {
                canvas.whenEffectsFinish(this::advanceVisualSequence);
                updateRollButton();
                return;
            }
        }
        visualSequenceRunning = false;
        if (displayedState != null) canvas.setState(displayedState);
        canvas.setInteractionBlocked(false);
        updateRollButton();
        List<Runnable> callbacks = List.copyOf(afterVisualSequence);
        afterVisualSequence.clear();
        for (Runnable callback : callbacks) callback.run();
    }

    private void showSurprise(SurpriseEvent event,GameState state) {
        String player = state.players().get(event.playerIndex()).name();
        String text = "הפתעה ל" + player + ": " + event.displayName();
        if (event.type() == SurpriseType.MOVE_OPPONENT_BACKWARD
                && state.phase() == GameState.Phase.WAITING_FOR_SURPRISE_CHOICE) {
            text += "\nבחר כלי יריב מסומן על הלוח.";
        }
        surpriseInfo.setText("<html><div dir='rtl' style='width:250px'>"
                + Dialogs.escape(text).replace("\n","<br>") + "</div></html>");
        surpriseInfo.setToolTipText(text);
        surpriseCard.setVisible(true);
    }

    /** Returns the active roll result or the most recent completed roll. */
    private static String rollText(GameState state) {
        DiceRoll active = state.lastRoll();
        if (state.phase() == GameState.Phase.WAITING_FOR_MOVE && active != null) return "תוצאת ההטלה: " + active.value();
        DiceRoll latest = state.latestRoll();
        return latest == null ? "ממתין להטלה" : "ההטלה האחרונה: " + latest.value();
    }

    /** The roll text column: step die result, then the multiplier lines when there are any. */
    private JComponent rollInfoColumn() {
        JPanel column = new JPanel();
        column.setLayout(new BoxLayout(column,BoxLayout.PAGE_AXIS));
        column.setOpaque(false);
        column.add(Box.createVerticalGlue());
        for (JLabel label : List.of(rollInfo,multiplierInfo,trackStepsInfo)) {
            label.setForeground(Theme.KOALA_MUTED);
            label.setHorizontalAlignment(SwingConstants.RIGHT);
            label.setAlignmentX(Component.RIGHT_ALIGNMENT);
            column.add(label);
        }
        multiplierInfo.setName("multiplier-info");
        trackStepsInfo.setName("track-steps-info");
        multiplierInfo.setVisible(false);
        trackStepsInfo.setVisible(false);
        column.add(Box.createVerticalGlue());
        return column;
    }

    /** FR-16: show the dice result and, after Exact Move, its extended track distance. */
    private void showRollText(GameState state) {
        rollInfo.setText(rollText(state));

        DiceRoll shown = state.latestRoll();
        boolean multiplier = shown != null && shown.hasMultiplier();
        boolean exactMove = state.hasDisplayedTrackStepsOverride();

        multiplierInfo.setVisible(multiplier);
        trackStepsInfo.setVisible(multiplier || exactMove);

        if (multiplier) {
            multiplierInfo.setText(
                    "קוביית " + shown.multiplierDie().displayName()
                            + ": " + shown.multiplierValue());
        }

        if (multiplier || exactMove) {
            trackStepsInfo.setText(
                    "צעדים במסלול: " + state.displayedTrackSteps());
        }
    }

    /**
     * Shows the multiplier die when the next throw has one, or keeps showing the last
     * multiplier result until the next roll. Hidden at Easy outside the UltraBoost surprise, and
     * during a whole turn with locked dice (Extreme).
     */
    private void updateMultiplierDie(GameState state,DiceRoll latest) {
        MultiplierDie upcoming = state.phase() == GameState.Phase.WAITING_FOR_ROLL
                ? state.nextThrowMultiplier() : MultiplierDie.NONE;
        MultiplierDie shown = upcoming != MultiplierDie.NONE ? upcoming
                : latest != null && !state.diceLocked() ? latest.multiplierDie() : MultiplierDie.NONE;
        multiplierDie.setVisible(shown != MultiplierDie.NONE);
        multiplierColumn.setVisible(shown != MultiplierDie.NONE);
        if (shown == MultiplierDie.NONE) return;
        multiplierCaption.setText(shown.displayName() + " (1-" + shown.faces() + ")");
        multiplierCaption.setForeground(multiplierTint(shown).darker().darker());
        multiplierDie.setKind(shown.faces(),multiplierTint(shown));
        multiplierDie.setToolTipText("קוביית " + shown.displayName());
        boolean sameDieAsLatest = latest != null && latest.multiplierDie() == shown;
        multiplierDie.setValue(sameDieAsLatest ? latest.multiplierValue() : 0);
    }

    /** Boost and UltraBoost get their own face colours so players can tell them apart. */
    private static Color multiplierTint(MultiplierDie die) {
        return die == MultiplierDie.BOOST ? new Color(255,196,120) : new Color(190,150,255);
    }

    /** A die with its name centered under it. */
    private static JPanel captionedDie(DieFace face,JLabel caption) {
        JPanel column = new JPanel(new BorderLayout(0,2));
        column.setOpaque(false);
        caption.setHorizontalAlignment(SwingConstants.CENTER);
        if (caption.getForeground().equals(Theme.INK)) caption.setForeground(Theme.KOALA_MUTED);
        column.add(face,BorderLayout.CENTER);
        column.add(caption,BorderLayout.SOUTH);
        return column;
    }

    /** Formats recent game events with the newest message first. */
    private static String buildLogText(GameState state) {
        return String.join("\n",state.recentLog());
    }

    /** Plays the dice animation before requesting a roll from the Controller. */
    private void startVisualRoll(Runnable onRoll) {
    	if (disposed || shopOpen || displayedState == null || displayedState.phase() != GameState.Phase.WAITING_FOR_ROLL
    			|| visualSequenceRunning || canvas.isBusy() || die.isRolling()) {
    	    return;
    	}      
    	surpriseCard.setVisible(false);
        sounds.play(SoundEffect.DICE_ROLL);

        // Only the dice of the coming throw tumble; a die left over from an earlier throw stays still.
        if (displayedState.nextThrowMultiplier() != MultiplierDie.NONE) {
            multiplierDie.animateRoll(this::updateRollButton);
        }
        die.animateRoll(() -> {
            try {
                if (displayedState != null && displayedState.phase() == GameState.Phase.WAITING_FOR_ROLL) onRoll.run();
            } finally {
                updateRollButton();
            }
        });
        rollInfo.setText("הקובייה מתגלגלת...");
        multiplierInfo.setVisible(false);
        trackStepsInfo.setVisible(false);
        updateRollButton();
    }

    /** Rebuilds player rows with current-turn highlighting, ranks and finish progress. */
    private void updatePlayers(GameState state) {
        playersList.removeAll();
        boolean extreme = state.difficulty().hasCards();
        // Only Extreme needs variable-height rows for the visible card names.
        playersList.setLayout(extreme ? new BoxLayout(playersList, BoxLayout.Y_AXIS)
                : new GridLayout(0, 1, 0, 6));
        for (Player player : state.players()) {
            boolean active = player == state.currentPlayer();
            JPanel row = roundedPanel(new BorderLayout(0,3),active ? Theme.softColorOf(player.color()) : Theme.KOALA_ROW_BACKGROUND,active ? Theme.colorOf(player.color()) : Theme.KOALA_BORDER);
            row.setBorder(BorderFactory.createEmptyBorder(3,8,3,8));
            JPanel rowTop = new JPanel(new BorderLayout(4,0));
            rowTop.setOpaque(false);
            String nameText = player.name() + (player.isFinished() ? "  |  מקום " + player.rank() : "")
                    + (state.losesNextTurn(player) ? "  |  מפסיד/ה תור" : "");
            JLabel name = Theme.label(nameText,13,active);
            name.setIcon(KoalaPiecePainter.icon(player.color(),20));
            name.setIconTextGap(6);
            name.setHorizontalAlignment(SwingConstants.RIGHT);
            name.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            rowTop.add(name,BorderLayout.EAST);
            int finished = state.finishedPieceCount(player);
            JLabel counter = Theme.label(finished + "/" + GameRules.PIECES_PER_PLAYER + " בבית",12,false);
            counter.setForeground(Theme.KOALA_MUTED);
            rowTop.add(counter,BorderLayout.WEST);
            if (state.difficulty().hasCards()) {
                JPanel playerDetails = new JPanel(new BorderLayout(0, 3));
                playerDetails.setOpaque(false);

                playerDetails.add(rowTop, BorderLayout.NORTH);
                playerDetails.add(createExtremePlayerInfo(player), BorderLayout.CENTER);

                row.add(playerDetails, BorderLayout.CENTER);
            } else {
                row.add(rowTop, BorderLayout.CENTER);
            }
            JProgressBar progress = new JProgressBar(0,GameRules.PIECES_PER_PLAYER);
            progress.setValue(finished);
            progress.setForeground(Theme.colorOf(player.color()));
            progress.setBackground(new Color(226,233,227));
            progress.setBorderPainted(false);
            progress.setPreferredSize(new Dimension(10,5));
            row.add(progress,BorderLayout.SOUTH);
            JPanel shiftedRow = new JPanel(new BorderLayout());
            shiftedRow.setOpaque(false);
            shiftedRow.setBorder(BorderFactory.createEmptyBorder(0,5,0,5));
            shiftedRow.add(row,BorderLayout.CENTER);
            if (extreme) {
                int preferredHeight = Math.max(59, shiftedRow.getPreferredSize().height);
                shiftedRow.setAlignmentX(Component.CENTER_ALIGNMENT);
                shiftedRow.setMinimumSize(new Dimension(0, preferredHeight));
                shiftedRow.setPreferredSize(new Dimension(0, preferredHeight));
                shiftedRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, preferredHeight));
                if (playersList.getComponentCount() > 0) playersList.add(Box.createVerticalStrut(6));
            }
            playersList.add(shiftedRow);
        }
        int rowHeight = extreme ? 65 : 43;
        int height = 52 + state.players().size() * rowHeight;
        if (extreme) {
            ((BoxLayout) playersList.getLayout()).invalidateLayout(playersList);
            height = Math.max(height, playersCard.getLayout().preferredLayoutSize(playersCard).height);
        }
        playersCard.setMinimumSize(new Dimension(0,height));
        playersCard.setPreferredSize(new Dimension(320,height));
        playersCard.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        playersCard.revalidate();
        playersList.revalidate();
        if (extreme && playersCard.getParent() instanceof JPanel sidebarContent
                && sidebarContent.getLayout() instanceof BoxLayout sidebarLayout) {
            // Refresh the entire scrollable sidebar's cached heights when effects appear or expire.
            sidebarLayout.invalidateLayout(sidebarContent);
            sidebarContent.revalidate();
        }
        playersList.repaint();
    }

    /** Enables actions only when the game and animations allow them. */
    private void updateRollButton() {
        rollButton.setEnabled(
                !disposed
                && !shopOpen
                && displayedState != null
                && displayedState.phase()
                        == GameState.Phase.WAITING_FOR_ROLL
                && !visualSequenceRunning
                && !canvas.isBusy()
                && !die.isRolling()
        );

        boolean special = displayedState != null
                && displayedState.specialRollPending();

        boolean locked = displayedState != null
                && displayedState.diceLocked();

        rollButton.setText(
                die.isRolling()
                        ? "הקובייה מתגלגלת..."
                        : locked
                                ? "קוביות נעולות - צעדים בלבד"
                                : special
                                        ? "הטלה מיוחדת - UltraBoost"
                                        : "הטלת קובייה"
        );

        updateShopButton();
    }

    /** Runs the continuation after all board visual effects finish. */
    public void whenVisualEffectsFinish(Runnable continuation) {
        Objects.requireNonNull(continuation);
        if (visualSequenceRunning) afterVisualSequence.add(continuation);
        else canvas.whenEffectsFinish(continuation);
    }

    /** Stops the clock timer, dice animation and board effects. */
    public void stopClock() {
    	disposed = true;
    	shopOpen = false;

    	shopButton.setEnabled(false);
        clockTimer.stop();
        die.cancelRollAnimation();
        multiplierDie.cancelRollAnimation();
        if (surpriseTimer != null) surpriseTimer.stop();
        surpriseTimer = null;
        visualFrames.clear();
        pendingVisualEvents.clear();
        afterVisualSequence.clear();
        lastMovement = null;
        visualSequenceRunning = false;
        canvas.setInteractionBlocked(false);
        canvas.stopEffects();
    }
    
    /** Displays the balance and every active card name directly, without hover popups. */
    private JComponent createExtremePlayerInfo(Player player) {
        JPanel panel = new JPanel(new BorderLayout(0, 3));
        panel.setOpaque(false);

        JLabel balance = Theme.label(coinsOf.applyAsInt(player) + " מטבעות", 12, true);
        balance.setName("coin-balance-" + player.index());
        balance.setForeground(new Color(145, 105, 25));
        balance.setHorizontalAlignment(SwingConstants.RIGHT);
        panel.add(balance, BorderLayout.NORTH);

        Set<ExtremeCard> activeCards = cardsOn.apply(player);
        if (!activeCards.isEmpty()) {
            List<String> names = new ArrayList<>();
            // Use the enum order so the list stays stable across state refreshes.
            for (ExtremeCard card : ExtremeCard.values()) {
                if (!activeCards.contains(card)) continue;
                String name = card.displayName();
                if (card == ExtremeCard.SHIELD) {
                    String pieces = displayedState.piecesOf(player).stream()
                            .filter(displayedState::isShielded)
                            .map(piece -> Integer.toString(piece.number()))
                            .collect(java.util.stream.Collectors.joining(", "));
                    if (!pieces.isEmpty()) name += " (כלי " + pieces + ")";
                }
                names.add(name);
            }

            String summary = names.size() == 1
                    ? "קלף פעיל: " + names.get(0)
                    : "<html><div dir='rtl' align='right'>קלפים פעילים:<br>"
                            + String.join("<br>", names) + "</div></html>";
            JLabel effects = Theme.label(summary, 12, true);
            effects.setName("active-cards-" + player.index());
            effects.setForeground(Theme.KOALA_PRIMARY_DARK);
            effects.setHorizontalAlignment(SwingConstants.RIGHT);
            effects.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
            effects.getAccessibleContext().setAccessibleName("קלפים פעילים: " + String.join(", ", names));
            // Keep the usual compact player row when one card fits beside the balance.
            if (names.size() == 1
                    && balance.getPreferredSize().width + effects.getPreferredSize().width + 6 <= 230) {
                panel.setLayout(new BorderLayout(6, 0));
                panel.remove(balance);
                panel.add(balance, BorderLayout.EAST);
                panel.add(effects, BorderLayout.WEST);
            } else {
                panel.add(effects, BorderLayout.CENTER);
            }
        }

        return panel;
    }
}
