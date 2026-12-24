package View;

import Model.Board;
import Model.Jump;
import Model.Position;
import java.awt.*;
import java.awt.geom.*;

/** Draws one-way links in cell units. The start of a snake is its head. */
final class JumpPainter {
    static final int LEGEND_HEIGHT = 26;
    private static final Color WOOD = new Color(95, 50, 23);
    private static final Color HONEY = new Color(255, 185, 76);
    private static final Color PINE = new Color(12, 76, 65);
    private static final Color LEAF = new Color(77, 192, 109);

    private JumpPainter() { }

    static void draw(Graphics2D graphics, Board board, int originX, int originY, int cell) {
        if (board.jumps().isEmpty()) return;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(originX + cell * 0.5, originY + cell * 0.5);
            g.scale(cell, cell);
            for (Jump jump : board.jumps()) {
                drawLink(g, jump, board.size());
            }
        } finally {
            g.dispose();
        }
    }

    /** Reuse the board symbols so that the legend always matches each entry. */
    static void drawLegend(Graphics2D graphics, int width, int top) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setFont(Theme.font(width < 420 ? 11 : 13, true));
            FontMetrics metrics = g.getFontMetrics();
            String ladderLabel = width < 360 ? "סולם קדימה" : "סולם מהחץ קדימה";
            String snakeLabel = width < 360 ? "נחש אחורה" : "נחש מהראש אחורה";
            int icon = width < 360 ? 30 : 45;
            int gap = width < 360 ? 8 : 24;
            int total = metrics.stringWidth(ladderLabel) + metrics.stringWidth(snakeLabel)
                    + 2 * icon + gap;
            int left = (width - total) / 2;
            int mid = top + LEGEND_HEIGHT / 2;
            int baseline = mid + (metrics.getAscent() - metrics.getDescent()) / 2;
            g.setColor(PINE);
            g.drawString(snakeLabel, left, baseline);
            int head = left + metrics.stringWidth(snakeLabel) + 6;
            legendLink(g, head, mid, icon, false);
            int right = head + icon - 6 + gap;
            g.setColor(WOOD);
            g.drawString(ladderLabel, right, baseline);
            legendLink(g, right + metrics.stringWidth(ladderLabel) + 6, mid, icon, true);
        } finally {
            g.dispose();
        }
    }

    private static void legendLink(Graphics2D graphics, int x, int y, int width, boolean up) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x + 3, y);
            double scale = (width - 12) / 2.0;
            g.scale(scale, scale);
            if (up) ladder(g, 2, 0);
            else snake(g, 2, 0);
        } finally {
            g.dispose();
        }
    }

    private static void drawLink(Graphics2D base, Jump jump, int size) {
        Position a = jump.entry();
        Position b = jump.target();
        int dx = b.col() - a.col();
        int dy = b.row() - a.row();
        double len = Math.hypot(dx, dy);
        Graphics2D g = (Graphics2D) base.create();
        try {
            g.translate(a.col(), a.row());
            g.rotate(Math.atan2(dy, dx));
            double offset = offset(a, dx, dy, size);
            if (jump.kind() == Jump.Kind.LADDER) {
                ladder(g, len, offset);
            } else {
                snake(g, len, offset);
            }
        } finally {
            g.dispose();
        }
    }

    private static void stroke(Graphics2D g, Shape s, Color color, double width) {
        g.setColor(color);
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
    }

    private static void dot(Graphics2D g, double x, double y, double r, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    }

    private static void ladder(Graphics2D g, double length, double offset) {
        double gap = offset == 0 ? 0.14 : 0.095;
        double inset = offset == 0 ? 0.16 : 0.34;
        int count = (int) Math.round((length - 2 * inset) / 0.35);
        Path2D rails = new Path2D.Double();
        for (double y : new double[] { -gap, gap }) {
            rails.append(rail(length, offset, y), false);
        }
        Path2D rungs = new Path2D.Double();
        for (int i = 0; i <= count; i++) {
            double x = inset + (length - 2 * inset) * i / count;
            rungs.moveTo(x, offset - gap);
            rungs.lineTo(x, offset + gap);
        }
        stroke(g, rungs, WOOD, 0.087);
        stroke(g, rungs, HONEY, 0.045);
        stroke(g, rails, WOOD, 0.108);
        stroke(g, rails, HONEY, 0.055);
        dot(g, 0, 0, .235, WOOD);
        dot(g, 0, 0, .19, HONEY);
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(-.07, -.1);
        arrow.lineTo(.085, 0);
        arrow.lineTo(-.07, .1);
        stroke(g, arrow, WOOD, .08);
        dot(g, length, 0, .135, WOOD);
        dot(g, length, 0, .085, Color.WHITE);
    }

    private static void snake(Graphics2D g, double length, double offset) {
        Path2D body = snakePath(length, offset);
        double wave = offset == 0 ? .16 : .075;
        int bends = Math.max(4, (int) Math.round(length * 1.65));
        double step = (length - .8) / bends;
        stroke(g, body, PINE, .216);
        stroke(g, body, LEAF, .144);
        for (int i = 0; i < bends; i++) {
            dot(g, .4 + (i + .5) * step, offset + (i % 2 == 0 ? .75 : -.75) * wave,
                    .039, PINE);
        }
        Path2D tongue = new Path2D.Double();
        tongue.moveTo(-.22, 0);
        tongue.lineTo(-.34, 0);
        tongue.lineTo(-.41, .06);
        tongue.moveTo(-.34, 0);
        tongue.lineTo(-.41, -.06);
        stroke(g, tongue, new Color(197, 30, 66), .047);
        dot(g, 0, 0, .265, PINE);
        dot(g, 0, 0, .218, LEAF);
        for (double eye : new double[] { -.115, .115 }) {
            dot(g, -.08, eye, .089, Color.WHITE);
            dot(g, -.11, eye, .047, PINE);
        }
    }

    private static double offset(Position a, int dx, int dy, int size) {
        if (dx != 0 && dy != 0) return 0;
        double mid = (size - 1) / 2.0;
        double inward = dx * (mid - a.row()) - dy * (mid - a.col());
        return Math.copySign(0.49, inward);
    }

    private static Path2D rail(double length, double offset, double y) {
        double inset = offset == 0 ? 0.16 : 0.34;
        Path2D rails = new Path2D.Double();
        rails.moveTo(0, y);
        rails.curveTo(inset, y, 0, y + offset, inset, y + offset);
        rails.lineTo(length - inset, y + offset);
        rails.curveTo(length, y + offset, length - inset, y, length, y);
        return rails;
    }

    private static Path2D snakePath(double length, double offset) {
        double wave = offset == 0 ? .16 : .075;
        int bends = Math.max(4, (int) Math.round(length * 1.65));
        double step = (length - .8) / bends;
        Path2D body = new Path2D.Double();
        body.moveTo(0, 0);
        body.curveTo(.25, 0, .13, offset, .4, offset);
        for (int i = 0; i < bends; i++) {
            double x = .4 + i * step;
            double y = offset + ((i % 2 == 0) ? wave : -wave);
            body.curveTo(x + step / 3, y, x + 2 * step / 3, y, x + step, offset);
        }
        body.curveTo(length - .11, offset, length - .25, 0, length, 0);
        return body;
    }

    /** Interpolate along the same curve that is used for rendering. */
    static Point pointAt(Jump jump, int size, int ox, int oy, int cell, double progress) {
        Position a = jump.entry();
        int dx = jump.target().col() - a.col();
        int dy = jump.target().row() - a.row();
        double length = Math.hypot(dx, dy);
        double shift = offset(a, dx, dy, size);
        Path2D path = jump.kind() == Jump.Kind.SNAKE ? snakePath(length, shift) : rail(length, shift, 0);
        AffineTransform transform = new AffineTransform();
        transform.translate(ox + cell * (a.col() + .5), oy + cell * (a.row() + .5));
        transform.rotate(Math.atan2(dy, dx));
        transform.scale(cell, cell);
        PathIterator it = path.getPathIterator(transform, .35);
        double[] p = new double[6];
        double distance = 0;
        double x = 0, y = 0;
        while (!it.isDone()) {
            if (it.currentSegment(p) == PathIterator.SEG_LINETO) {
                distance += Point2D.distance(x, y, p[0], p[1]);
            }
            x = p[0];
            y = p[1];
            it.next();
        }
        double left = distance * progress;
        it = path.getPathIterator(transform, .35);
        while (!it.isDone()) {
            if (it.currentSegment(p) == PathIterator.SEG_LINETO) {
                double part = Point2D.distance(x, y, p[0], p[1]);
                if (part > 0 && left <= part) {
                    x += (p[0] - x) * left / part;
                    y += (p[1] - y) * left / part;
                    break;
                }
                left -= part;
            }
            x = p[0];
            y = p[1];
            it.next();
        }
        return new Point((int) Math.round(x), (int) Math.round(y));
    }
}
