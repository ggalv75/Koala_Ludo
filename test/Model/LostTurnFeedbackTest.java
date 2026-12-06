package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import View.GameBoardView;

/** Verify the actual Observer message, even after the model advances the turn. */
class LostTurnFeedbackTest {

    @Test
    void sixBonusIsCancelledWithoutSkippingNextRegularTurn() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkOwnPenalty(6, false, true));
    }

    @Test
    void ordinaryRollSkipsNextTurn() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkOwnPenalty(1, false, false));
    }

    @Test
    void savedSixBonusIsCancelledAfterSpecialThrow() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkOwnPenalty(1, true, true));
    }

    @Test
    void opponentPenaltyDoesNotCancelActivePlayersSix() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameEngine engine = create(true, 6);
            GameBoardView view = attachView(engine);
            List<SurpriseEvent> events = observe(engine);
            try {
                assertTrue(engine.movePiece(0));
                assertTrue(engine.selectSurpriseOpponentPiece(4));
                assertEquals(2, events.size());
                SurpriseEvent penalty = events.get(1);
                assertEquals(1, penalty.playerIndex());
                assertFalse(penalty.extraRollCancelled());
                assertTrue(find(view, JLabel.class, "surprise-info").getToolTipText()
                        .contains("הפסד התור הבא"));
                assertTrue(engine.state().losesNextTurn(engine.state().players().get(1)));
                assertEquals(0, engine.state().currentPlayerIndex());
            } finally {
                view.stopClock();
            }
        });
    }

    private static void checkOwnPenalty(int roll, boolean owed, boolean bonusCancelled) {
        GameEngine engine = create(false, roll);
        if (owed) engine.state().turnState().oweExtraRoll();
        List<SurpriseEvent> events = observe(engine);
        GameBoardView view = attachView(engine);
        try {
            assertTrue(engine.movePiece(0));
            assertEquals(1, events.size());
            SurpriseEvent event = events.get(0);
            assertEquals(bonusCancelled, event.extraRollCancelled());
            assertEquals(bonusCancelled ? "ביטול ההטלה הנוספת (התור הבא כרגיל)"
                    : "הפסד התור הבא", event.displayName());
            String message = find(view, JLabel.class, "surprise-info").getToolTipText();
            assertTrue(message.contains(event.displayName()));
            assertEquals(!bonusCancelled, engine.state().losesNextTurn(engine.state().players().get(0)));
            assertEquals(1, engine.state().currentPlayerIndex());
            TurnManager.passTurn(engine.state());
            assertEquals(2, engine.state().currentPlayerIndex());
            TurnManager.passTurn(engine.state());
            assertEquals(bonusCancelled ? 0 : 1, engine.state().currentPlayerIndex());
        } finally {
            view.stopClock();
        }
    }

    private static List<SurpriseEvent> observe(GameEngine engine) {
        List<SurpriseEvent> events = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onSurpriseDrawn(SurpriseEvent event) { events.add(event); }
        });
        return events;
    }

    private static GameBoardView attachView(GameEngine engine) {
        GameBoardView view = new GameBoardView(engine::elapsedSeconds, engine::rollDice,
                engine::movePiece, () -> {});
        view.onStateChanged(engine.state());
        engine.addListener(view);
        find(view, JCheckBox.class, "animations-toggle").doClick(0);
        return view;
    }

    private static GameEngine create(boolean chain, int roll) {
        Board base = BoardFactory.create(Difficulty.EASY, new Random(1));
        Map<Position, Cell> cells = new LinkedHashMap<>(base.cells());
        cells.put(base.positionOf(PlayerColor.RED, 6), new Cell(CellType.SURPRISE, null));
        cells.put(base.positionOf(PlayerColor.RED, 9), new Cell(CellType.SURPRISE, null));
        cells.put(base.positionOf(PlayerColor.RED, 10), Cell.REGULAR);
        Map<PlayerColor, List<Position>> routes = new EnumMap<>(PlayerColor.class);
        Map<PlayerColor, Position> castles = new EnumMap<>(PlayerColor.class);
        for (PlayerColor color : PlayerColor.values()) {
            routes.put(color, base.route(color));
            castles.put(color, base.castleCorner(color));
        }
        Board board = new Board(base.difficulty(), cells, routes, castles, base.centerCorner());
        Random draws = new Random() {
            private int index;
            @Override public int nextInt(int bound) {
                assertEquals(100, bound);
                return chain && index++ == 0 ? 10 : 60;
            }
        };
        Dice dice = new Dice() {
            @Override public DiceRoll roll() { return new DiceRoll(1); }
        };
        GameEngine engine = new GameEngine(board, List.of("דיאנה", "גל", "דור"),
                List.of(PlayerColor.RED, PlayerColor.GREEN, PlayerColor.BLUE),
                dice, Clock.systemUTC(), new SurpriseSelector(draws));
        GameState state = engine.state();
        state.piece(0).moveTo(6 - roll);
        if (chain) {
            int opponentStep = base.route(PlayerColor.GREEN).indexOf(base.positionOf(PlayerColor.RED, 10));
            assertTrue(opponentStep > 0);
            state.piece(4).moveTo(opponentStep);
        }
        state.setLastRoll(new DiceRoll(roll));
        state.setLegalMoves(List.of(new Move(0, 6 - roll, 6, false, false)));
        state.setPhase(GameState.Phase.WAITING_FOR_MOVE);
        return engine;
    }

    private static <T extends Component> T find(Container root, Class<T> type, String name) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && name.equals(child.getName())) return type.cast(child);
            if (child instanceof Container container) {
                T result = find(container, type, name);
                if (result != null) return result;
            }
        }
        return null;
    }
}
