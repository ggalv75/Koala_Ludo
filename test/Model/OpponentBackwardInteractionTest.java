package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;

/** FR-40 interactions are relative to the moved pawn's owner, not the active player. */
class OpponentBackwardInteractionTest {
    @Test void movedOpponentCapturesTheActivePlayersPawnOnRegularSquare() {
        GameEngine engine = prepared(CellType.REGULAR, 10);
        GameState state = engine.state();
        putRedAtGreenStep(state, 1, 7);
        List<PieceInteractionEvent.Capture> captures = captureEvents(engine);

        activateAndChooseGreen(engine);

        assertEquals(7, state.piece(4).step());
        assertTrue(state.piece(1).isInCastle());
        assertEquals(6, state.piece(0).step());
        assertEquals(1, captures.size());
        assertEquals(1, captures.get(0).pieceId());
        assertEquals(1, state.currentPlayerIndex());
    }

    @Test void protectedLandingDoesNotCaptureAndActivatesSurpriseForGreen() {
        GameEngine engine = prepared(CellType.SURPRISE, 10, 20);
        GameState state = engine.state();
        putRedAtGreenStep(state, 1, 7);
        int redStep = state.piece(1).step();
        List<PieceInteractionEvent.Capture> captures = captureEvents(engine);
        List<SurpriseEvent> draws = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onSurpriseDrawn(SurpriseEvent event) { draws.add(event); }
        });

        activateAndChooseGreen(engine);

        assertTrue(captures.isEmpty());
        assertEquals(redStep, state.piece(1).step());
        assertTrue(state.piece(4).isInCastle(), "The second surprise returns Green, not Red, to its castle");
        assertEquals(6, state.piece(0).step());
        assertEquals(2, draws.size());
        assertEquals(1, draws.get(1).playerIndex());
        assertEquals(4, draws.get(1).pieceId());
        assertEquals(SurpriseType.RETURN_TO_CASTLE, draws.get(1).type());
    }

    @Test void questionLandingCapturesBeforeAskingTheMovedPiecesOwner() throws Exception {
        GameEngine engine = prepared(CellType.QUESTION_EASY, 10);
        QuestionRepository repository = QuestionRepository.fromResources(new Random(3));
        engine.configureQuestions(new QuestionService(repository));
        GameState state = engine.state();
        putRedAtGreenStep(state, 1, 7);
        List<String> events = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onPieceInteraction(PieceInteractionEvent event) {
                if (event.capture() != null) events.add("capture:" + event.capture().pieceId());
            }
            @Override public void onQuestionRequested(Question question, int pieceId) {
                assertTrue(state.piece(1).isInCastle(), "Capture must be committed before the question event");
                events.add("question:" + pieceId);
            }
        });

        activateAndChooseGreen(engine);

        assertEquals(List.of("capture:1", "question:4"), events);
        assertEquals(GameState.Phase.WAITING_FOR_QUESTION_ANSWER, state.phase());
        assertEquals(4, state.questionPieceId().orElseThrow());
        assertEquals(1, state.piece(state.questionPieceId().orElseThrow()).ownerIndex());
        assertTrue(state.recentLog().contains("שאלה ברמה EASY עבור Gal"));
        assertEquals(0, state.currentPlayerIndex(), "The original turn waits for the answer");

        int questionId = state.activeQuestion().orElseThrow().id();
        int correct = java.util.stream.IntStream.range(0, 4)
                .filter(choice -> repository.isCorrect(questionId, choice)).findFirst().orElseThrow();
        assertTrue(engine.submitQuestionAnswer(correct).orElseThrow().correct());
        assertEquals(8, state.piece(4).step());
        assertTrue(state.piece(1).isInCastle());
        assertEquals(1, state.currentPlayerIndex());
    }

    @Test void activePlayersDoubleBlockStopsTheMovedOpponentBeforeTheBlock() {
        GameEngine engine = prepared(CellType.REGULAR, 10);
        GameState state = engine.state();
        putRedAtGreenStep(state, 1, 8);
        putRedAtGreenStep(state, 2, 8);
        Position block = state.board().positionOf(PlayerColor.GREEN, 8);
        List<Move> moves = new ArrayList<>();
        List<PieceInteractionEvent> interactions = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onPieceMoved(Move move) { moves.add(move); }
            @Override public void onPieceInteraction(PieceInteractionEvent event) { interactions.add(event); }
        });

        activateAndChooseGreen(engine);

        assertEquals(9, state.piece(4).step(), "Green must stop before Red's Double Block at step 8");
        Move actual = moves.stream().filter(m -> m.pieceId() == 4).findFirst().orElseThrow();
        assertEquals(10, actual.fromStep());
        assertEquals(9, actual.toStep());
        assertTrue(actual.partial());
        assertTrue(interactions.stream().anyMatch(event -> block.equals(event.blockedBy())));
        assertEquals(block, state.positionOf(state.piece(1)));
        assertEquals(block, state.positionOf(state.piece(2)));
    }

    private static List<PieceInteractionEvent.Capture> captureEvents(GameEngine engine) {
        List<PieceInteractionEvent.Capture> captures = new ArrayList<>();
        engine.addListener(new GameListener() {
            @Override public void onPieceInteraction(PieceInteractionEvent event) {
                if (event.capture() != null) captures.add(event.capture());
            }
        });
        return captures;
    }

    private static void activateAndChooseGreen(GameEngine engine) {
        // The legal setup/roll is real: Red moves five steps to its first surprise.
        engine.rollDice();
        assertTrue(engine.movePiece(0));
        assertEquals(GameState.Phase.WAITING_FOR_SURPRISE_CHOICE, engine.state().phase());
        assertTrue(engine.selectSurpriseOpponentPiece(4));
    }

    private static void putRedAtGreenStep(GameState state, int pieceId, int greenStep) {
        Position square = state.board().positionOf(PlayerColor.GREEN, greenStep);
        int redStep = state.board().route(PlayerColor.RED).indexOf(square);
        assertTrue(redStep >= 0, "The test square must be shared by Red and Green");
        state.piece(pieceId).moveTo(redStep);
    }

    private static GameEngine prepared(CellType destinationType, int... tickets) {
        Board base = BoardFactory.create(Difficulty.EASY, new Random(1));
        Map<Position, Cell> cells = new LinkedHashMap<>(base.cells());
        cells.put(base.positionOf(PlayerColor.RED, 6), new Cell(CellType.SURPRISE, null));
        for (int step = 7; step <= 10; step++)
            cells.put(base.positionOf(PlayerColor.GREEN, step), Cell.REGULAR);
        cells.put(base.positionOf(PlayerColor.GREEN, 7), new Cell(destinationType, null));
        Map<PlayerColor, List<Position>> routes = new EnumMap<>(PlayerColor.class);
        Map<PlayerColor, Position> castles = new EnumMap<>(PlayerColor.class);
        for (PlayerColor color : PlayerColor.values()) {
            routes.put(color, base.route(color));
            castles.put(color, base.castleCorner(color));
        }
        Random draws = new Random() {
            private static final long serialVersionUID = 1L;
            int index;
            @Override public int nextInt(int bound) {
                assertEquals(100, bound);
                assertTrue(index < tickets.length, "An unexpected extra surprise was activated");
                return tickets[index++];
            }
        };
        Dice dice = new Dice() {
            @Override public DiceRoll roll() { return new DiceRoll(5); }
        };
        GameEngine engine = new GameEngine(
                new Board(base.difficulty(), cells, routes, castles, base.centerCorner()),
                List.of("Dor", "Gal"), List.of(PlayerColor.RED, PlayerColor.GREEN),
                dice, Clock.systemUTC(), new SurpriseSelector(draws));
        engine.state().piece(0).moveTo(1);
        engine.state().piece(4).moveTo(10);
        return engine;
    }
}
