package View;

import Model.GameResult;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.*;

/** FR-49: show the final standings, level and duration supplied by the Model. */
public final class ResultsView extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Color GOLD = new Color(0xF4BE38);
    private static final Color GOLD_EDGE = new Color(0xD79A17);

    public ResultsView(GameResult result, Runnable onMainMenu) {
        super(new GridBagLayout());
        setBackground(Theme.KOALA_BACKGROUND);

        JPanel card = roundedPanel(new BorderLayout(0, 22), Color.WHITE, Theme.KOALA_BORDER, 32);
        card.setBorder(BorderFactory.createEmptyBorder(28, 34, 28, 34));

        JLabel title = Theme.label("תוצאות המשחק", 32, true);
        title.setForeground(Theme.KOALA_PRIMARY_DARK);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        title.setIcon(new AwardIcon(0));
        title.setIconTextGap(14);
        card.add(title, BorderLayout.NORTH);

        JPanel places = new JPanel(new GridLayout(0, 1, 0, 10));
        places.setOpaque(false);
        for (GameResult.Standing standing : result.standings()) {
            places.add(rankingRow(standing));
        }
        card.add(places, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 18));
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.KOALA_BORDER),
                BorderFactory.createEmptyBorder(16, 0, 0, 0)));

        JLabel info = Theme.label("רמת קושי: " + result.difficulty().displayName()
                + "   |   משך המשחק: " + result.formattedDuration(), 16, true);
        info.setForeground(Theme.KOALA_TEXT);
        info.setHorizontalAlignment(SwingConstants.CENTER);
        bottom.add(info, BorderLayout.NORTH);

        JButton menu = Theme.button("חזרה למסך הפתיחה", true);
        menu.setName("results-main-menu");
        menu.setOpaque(false);
        menu.setContentAreaFilled(false);
        menu.setBorder(BorderFactory.createEmptyBorder(13, 56, 13, 56));
        menu.addActionListener(e -> onMainMenu.run());

        JPanel buttonBar = new JPanel(new GridBagLayout());
        buttonBar.setOpaque(false);
        JPanel pill = roundedPanel(new BorderLayout(), Theme.KOALA_PRIMARY,
                Theme.KOALA_PRIMARY_DARK, 48);
        pill.add(menu);
        buttonBar.add(pill);

        bottom.add(buttonBar, BorderLayout.SOUTH);
        card.add(bottom, BorderLayout.SOUTH);
        add(card);
    }

    private static JPanel rankingRow(GameResult.Standing standing) {
        boolean winner = standing.rank() == 1;
        JPanel panel = roundedPanel(new BorderLayout(18, 0),
                winner ? new Color(0xFFF5D4) : Theme.KOALA_ROW_BACKGROUND,
                winner ? GOLD_EDGE : Theme.KOALA_BORDER, 20);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 22, 8, 22));

        JLabel medal = new JLabel("", new AwardIcon(standing.rank()), SwingConstants.CENTER);
        panel.add(medal, BorderLayout.LINE_START);

        String text = "מקום " + standing.rank() + ":  " + standing.name();
        JLabel row = Theme.label(text, winner ? 23 : 20, winner);
        row.setForeground(winner ? Theme.KOALA_PRIMARY_DARK : Theme.KOALA_TEXT);
        row.setIcon(KoalaPiecePainter.icon(standing.color(), winner ? 46 : 40));
        row.setIconTextGap(16);
        row.setHorizontalAlignment(SwingConstants.LEADING);
        panel.add(row, BorderLayout.CENTER);
        panel.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        int width = Math.max(554, panel.getPreferredSize().width + 12);
        panel.setPreferredSize(new Dimension(width, 74));
        return panel;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D pen = (Graphics2D) g.create();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setPaint(Theme.koalaBackgroundGradient(getWidth(), getHeight()));
        pen.fillRect(0, 0, getWidth(), getHeight());

        // Decorative eucalyptus branches and card shadow.
        paintBackgroundLeaves(pen);
        paintCardShadow(pen);
        pen.dispose();
    }

    /** Paint decorative leaves in opposite corners. */
    private void paintBackgroundLeaves(Graphics2D g) {
        double scale = Math.min(getWidth() / 1000.0, getHeight() / 720.0);
        scale = Math.min(scale, 1.5);

        // Top-right branch.
        Graphics2D top = (Graphics2D) g.create();
        top.translate(getWidth() - 18 * scale, 18 * scale);
        top.scale(-scale, scale);
        drawEucalyptusBranch(top);
        top.dispose();

        // Bottom-left branch.
        Graphics2D bottom = (Graphics2D) g.create();
        bottom.translate(18 * scale, getHeight() - 18 * scale);
        bottom.scale(scale, -scale);
        drawEucalyptusBranch(bottom);
        bottom.dispose();
    }

    /** Draw a eucalyptus branch using vector graphics. */
    private static void drawEucalyptusBranch(Graphics2D g) {
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(85, 125, 101, 145));

        Path2D stem = new Path2D.Double();
        stem.moveTo(-15, -10);
        stem.curveTo(25, 55, 85, 135, 145, 250);
        g.draw(stem);

        drawLeaf(g, 12, 33, 72, 27, -70, new Color(91, 145, 115, 150));
        drawLeaf(g, 25, 55, 76, 30, 12, new Color(124, 170, 140, 165));
        drawLeaf(g, 43, 81, 82, 31, -65, new Color(72, 133, 104, 155));
        drawLeaf(g, 59, 108, 82, 30, 18, new Color(143, 183, 150, 160));
        drawLeaf(g, 76, 137, 77, 28, -65, new Color(104, 156, 121, 150));
        drawLeaf(g, 94, 168, 75, 27, 25, new Color(80, 139, 108, 145));
        drawLeaf(g, 112, 199, 68, 25, -58, new Color(139, 180, 148, 150));
        drawLeaf(g, 130, 231, 62, 24, 40, new Color(97, 151, 116, 145));
        drawLeaf(g, 145, 250, 57, 22, 58, new Color(116, 165, 132, 150));
    }

    /** Draw a single leaf with a subtle central vein. */
    private static void drawLeaf(Graphics2D g, double x, double y,
            double length, double width, double angle, Color color) {
        Graphics2D leaf = (Graphics2D) g.create();
        leaf.translate(x, y);
        leaf.rotate(Math.toRadians(angle));

        Path2D shape = new Path2D.Double();
        shape.moveTo(0, 0);
        shape.curveTo(length * 0.25, -width * 0.70,
                length * 0.75, -width * 0.70, length, 0);
        shape.curveTo(length * 0.75, width * 0.70,
                length * 0.25, width * 0.70, 0, 0);
        shape.closePath();

        leaf.setColor(color);
        leaf.fill(shape);
        leaf.setColor(new Color(65, 110, 83, 90));
        leaf.setStroke(new BasicStroke(0.8f));
        leaf.draw(shape);

        // Central leaf vein.
        leaf.setColor(new Color(65, 110, 83, 105));
        leaf.setStroke(new BasicStroke(1.0f));
        leaf.draw(new Line2D.Double(2, 0, length - 5, 0));

        // Secondary veins.
        leaf.setColor(new Color(65, 110, 83, 55));
        leaf.setStroke(new BasicStroke(0.6f));
        for (int i = 1; i <= 3; i++) {
            double position = length * i / 5.0;
            leaf.draw(new Line2D.Double(position, 0,
                    position + length * 0.12, -width * 0.28));
            leaf.draw(new Line2D.Double(position, 0,
                    position + length * 0.12, width * 0.28));
        }
        leaf.dispose();
    }

    /** Draw a soft layered shadow behind the results card. */
    private void paintCardShadow(Graphics2D g) {
        if (getComponentCount() == 0) {
            return;
        }

        Rectangle bounds = getComponent(0).getBounds();
        if (bounds.width <= 0 || bounds.height <= 0) {
            return;
        }

        for (int spread = 18; spread >= 1; spread--) {
            g.setColor(new Color(35, 80, 60, 3));
            g.fillRoundRect(bounds.x - spread, bounds.y - spread + 7,
                    bounds.width + spread * 2, bounds.height + spread * 2,
                    32 + spread * 2, 32 + spread * 2);
        }
    }

    private static JPanel roundedPanel(LayoutManager layout, Color fill, Color edge, int arc) {
        JPanel panel = new JPanel(layout) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D pen = (Graphics2D) g.create();
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setColor(fill);
                pen.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, arc, arc);
                pen.setColor(edge);
                pen.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
                pen.dispose();
            }
        };
        panel.setOpaque(false);
        return panel;
    }

    /** Draw the title trophy and rank badges without external files. */
    private record AwardIcon(int rank) implements Icon {

        @Override
        public int getIconWidth() {
            return 44;
        }

        @Override
        public int getIconHeight() {
            return 44;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D pen = (Graphics2D) g.create();
            pen.translate(x, y);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (rank == 0) {
                pen.setColor(GOLD_EDGE);
                pen.setStroke(new BasicStroke(3));
                pen.drawRoundRect(3, 8, 38, 15, 14, 14);
                pen.fillRect(19, 25, 6, 12);
                pen.fillRoundRect(11, 35, 22, 6, 4, 4);

                pen.setColor(GOLD);
                pen.fillArc(9, 1, 26, 29, 180, 180);
                pen.fillRect(9, 5, 26, 11);

                pen.setColor(GOLD_EDGE);
                pen.fillRoundRect(7, 3, 30, 4, 4, 4);
                pen.setColor(Color.WHITE);
                pen.fillRoundRect(13, 9, 3, 9, 3, 3);
            } else {
                Color metal = switch (rank) {
                    case 1 -> GOLD;
                    case 2 -> new Color(0xB9C6D1);
                    case 3 -> new Color(0xD89968);
                    default -> Theme.KOALA_BORDER;
                };

                pen.setPaint(new GradientPaint(0, 2, metal.brighter(), 0, 42, metal));
                pen.fillOval(2, 2, 40, 40);
                pen.setColor(metal.darker());
                pen.drawOval(2, 2, 40, 40);
                pen.drawOval(6, 6, 32, 32);

                pen.setColor(Theme.KOALA_TEXT);
                pen.setFont(Theme.font(19, true));
                String number = Integer.toString(rank);
                FontMetrics fm = pen.getFontMetrics();
                pen.drawString(number, 22 - fm.stringWidth(number) / 2,
                        22 + (fm.getAscent() - fm.getDescent()) / 2);
            }
            pen.dispose();
        }
    }
}