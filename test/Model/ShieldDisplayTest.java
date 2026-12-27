package Model;

import static org.junit.jupiter.api.Assertions.*;

import View.BoardCanvas;
import View.ExtremeCardShopDialog;
import View.GameBoardView;
import View.GameSounds;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.*;
import org.junit.jupiter.api.Test;

/** Swing integration with real purchase, Observer refresh and a headless board rendering. */
class ShieldDisplayTest {
    @Test
    void chooseOnePiecePayAndRemoveTheIndicatorOnExpiry() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameEngine engine = ExtremeTestSupport.engine(ExtremeTestSupport.plainBoard(), 4);
            GameState state = engine.state();
            state.piece(0).moveTo(20);
            state.piece(2).moveTo(24);
            GameBoardView view = new GameBoardView(() -> 0L, () -> {}, id -> {}, () -> {},
                    GameSounds.silent(), () -> {}, engine::coinsOf, engine::cardsOn);
            engine.addListener(view);
            try {
                view.onStateChanged(state);
                int[] before = render(state);
                JPanel shop = ExtremeCardShopDialog.createContent(engine::cardShop, engine::buyCard, () -> {});
                JComboBox<?> choice = (JComboBox<?>) find(shop, "target-SHIELD");
                JButton buy = (JButton) find(shop, "buy-SHIELD");
                assertEquals(2, choice.getItemCount());
                assertFalse(buy.isEnabled());
                choice.setSelectedIndex(1);
                assertTrue(buy.isEnabled());
                buy.doClick(0);
                assertFalse(((JButton) find(shop, "buy-SHIELD")).isEnabled());
                assertFalse(state.isShielded(state.piece(0)));
                assertTrue(state.isShielded(state.piece(2)));
                assertFalse(java.util.Arrays.equals(before, render(state)));
                JLabel status = (JLabel) find(view, "active-cards-0");
                assertTrue(status.getText().contains(ExtremeCard.SHIELD.displayName()));
                assertTrue(status.getText().contains("כלי 3"));
                assertNull(status.getToolTipText());
                assertEquals("40 מטבעות", ((JLabel) find(view, "coin-balance-0")).getText());
                for (int i = 0; i < 4; i++) TurnManager.passTurn(state);
                view.onStateChanged(state);
                assertNull(find(view, "active-cards-0"));
                assertArrayEquals(before, render(state));
            } finally {
                engine.removeListener(view);
                view.stopClock();
            }
        });
    }

    private static int[] render(GameState state) {
        BoardCanvas canvas = new BoardCanvas(id -> {});
        canvas.setSize(640, 640);
        canvas.setState(state);
        BufferedImage image = new BufferedImage(640, 640, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            canvas.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image.getRGB(0, 0, 640, 640, null, 0, 640);
    }

    private static Component find(Component root, String name) {
        if (name.equals(root.getName())) return root;
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                Component found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }
}
