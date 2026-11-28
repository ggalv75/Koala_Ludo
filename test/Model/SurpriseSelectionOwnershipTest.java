package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;

/** The next choice in a chain belongs to the owner of the newly landing pawn. */
class SurpriseSelectionOwnershipTest {
    @Test void chainedChoiceOffersTheOriginalPlayerAndExcludesTheLandingOwner() {
        GameEngine engine = prepared(1);
        engine.movePiece(0);
        assertTrue(engine.selectSurpriseOpponentPiece(4));
        GameState state = engine.state();
        assertEquals(GameState.Phase.WAITING_FOR_SURPRISE_CHOICE,state.phase());
        assertTrue(state.legalMoves().stream().anyMatch(m->m.pieceId()==0),
                "Red is an opponent of Green, who activated the second surprise");
        assertFalse(state.legalMoves().stream().anyMatch(m->state.piece(m.pieceId()).ownerIndex()==1),
                "Green cannot target Green's own pieces");
        assertFalse(engine.selectSurpriseOpponentPiece(4));
        assertEquals(9, redStepOf(state,state.piece(4)));
    }

    @Test void chainedDrawEventNamesTheLandingOwner() {
        GameEngine engine = prepared(1);
        List<Integer> owners = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onSurpriseDrawn(SurpriseEvent event) {
                owners.add(event.playerIndex());
            }
        });
        engine.movePiece(0);
        engine.selectSurpriseOpponentPiece(4);
        assertEquals(List.of(0,1),owners);
    }

    @Test void completingTheChainedChoiceUsesTheOriginalPlayersTurn() {
        GameEngine engine = prepared(1);
        assertTrue(engine.movePiece(0));
        assertTrue(engine.selectSurpriseOpponentPiece(4));
        assertTrue(engine.selectSurpriseOpponentPiece(0));
        assertEquals(5,engine.state().piece(0).step());
        assertEquals(1,engine.state().currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL,engine.state().phase());
    }

    @Test void chainedChoicePreservesTheOriginalPlayersExtraRollForSix() {
        GameEngine engine = prepared(6);
        assertTrue(engine.movePiece(0));
        assertTrue(engine.selectSurpriseOpponentPiece(4));
        assertTrue(engine.selectSurpriseOpponentPiece(0));
        assertEquals(0,engine.state().currentPlayerIndex());
        assertEquals(GameState.Phase.WAITING_FOR_ROLL,engine.state().phase());
    }

    private static int redStepOf(GameState state, Piece piece) {
        return state.board().route(PlayerColor.RED).indexOf(state.positionOf(piece));
    }

    private static GameEngine prepared(int originalRoll) {
        Board base=BoardFactory.create(Difficulty.EASY,new Random(1));
        Map<Position,Cell> cells=new LinkedHashMap<>(base.cells());
        for(int step=3;step<=10;step++) cells.put(base.positionOf(PlayerColor.RED,step),Cell.REGULAR);
        cells.put(base.positionOf(PlayerColor.RED,6),new Cell(CellType.SURPRISE,null));
        cells.put(base.positionOf(PlayerColor.RED,9),new Cell(CellType.SURPRISE,null));
        Map<PlayerColor,List<Position>> routes=new EnumMap<>(PlayerColor.class);
        Map<PlayerColor,Position> castles=new EnumMap<>(PlayerColor.class);
        for(PlayerColor color:PlayerColor.values()) {
            routes.put(color,base.route(color));castles.put(color,base.castleCorner(color));
        }
        Random draws=new Random() {
            private static final long serialVersionUID=1L;
            int index;
            @Override public int nextInt(int bound) {
                assertEquals(100,bound);assertTrue(index++<2,"Only two surprise draws are expected");
                return 10;
            }
        };
        Dice dice=new Dice() { @Override public DiceRoll roll() { return new DiceRoll(1); } };
        GameEngine engine=new GameEngine(new Board(base.difficulty(),cells,routes,castles,base.centerCorner()),
                List.of("Dor","Gal"),List.of(PlayerColor.RED,PlayerColor.GREEN),
                dice,Clock.systemUTC(),new SurpriseSelector(draws));
        GameState state=engine.state();
        int from=6-originalRoll;
        state.piece(0).moveTo(from);
        int greenStep=base.route(PlayerColor.GREEN).indexOf(base.positionOf(PlayerColor.RED,10));
        assertTrue(greenStep>0);state.piece(4).moveTo(greenStep);
        state.setLastRoll(new DiceRoll(originalRoll));
        state.setLegalMoves(List.of(new Move(0,from,6,false,false)));
        state.setPhase(GameState.Phase.WAITING_FOR_MOVE);
        return engine;
    }
}
