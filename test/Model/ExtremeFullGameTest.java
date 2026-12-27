package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Whole Extreme games from the first throw to the history file (Koala-Extreme-Final, p. 6): the
 * boards of the real game, random moves, answers and cards. The seeds are fixed, so a failure can be
 * repeated. Owner: Gal (Extreme).
 */
class ExtremeFullGameTest {

    private static final int GAMES_EACH = 15;
    private static final int MAX_ACTIONS = 100_000;

    @TempDir
    Path folder;

    @ParameterizedTest(name = "{0} players")
    @DisplayName("Every game ends with a full ranking and one history row at the Extreme level")
    @ValueSource(ints = {2, 3, 4})
    void gamesEndAndAreSaved(int playerCount) throws IOException {
        QuestionRepository questions = QuestionRepository.fromResources();
        GameHistoryRepository history = new GameHistoryRepository(folder.resolve("history.csv"));
        int jumps = 0;
        CardCounter cards = new CardCounter();

        for (int seed = 1; seed <= GAMES_EACH; seed++) {
            Random random = new Random(1000L * playerCount + seed);
            GameEngine engine = ExtremeTestSupport.engine(
                    BoardFactory.create(Difficulty.EXTREME, random),
                    playerCount,
                    new Dice(random),
                    new SurpriseSelector(random));

            engine.configureQuestions(new QuestionService(questions));
            JumpCounter counter = new JumpCounter(engine.state());
            engine.addListener(counter);

            play(engine, random, cards);

            jumps += counter.jumps;
            GameState state = engine.state();
            assertEquals(GameState.Phase.GAME_OVER, state.phase(), "seed " + seed);
            assertEquals(
                    IntStream.rangeClosed(1, playerCount).boxed().toList(),
                    state.result().standings().stream().map(GameResult.Standing::rank).toList());

            history.save(state.result());
        }

        List<GameHistoryEntry> saved = history.loadAll().entries();
        assertEquals(GAMES_EACH, saved.size());
        assertTrue(saved.stream().allMatch(entry -> entry.difficulty() == Difficulty.EXTREME));
        assertTrue(jumps > 0, "The games really used snakes and ladders");
        assertTrue(cards.lockedThrows > 0, "The games really used the dice lock");
        assertTrue(cards.exactMoves > 0, "The games really used the exact move");

        assertEquals(
                EnumSet.of(
                        ExtremeCard.DICE_LOCK,
                        ExtremeCard.DOUBLE_REWARD,
                        ExtremeCard.BASE_EXIT,
                        ExtremeCard.CONDITIONAL_REROLL,
                        ExtremeCard.SNAKE_IMMUNITY,
                        ExtremeCard.SHIELD,
                        ExtremeCard.EXACT_MOVE,
                        ExtremeCard.MANDATORY_QUESTION),
                cards.bought);
    }

    /** Plays random legal actions until the game ends. */
    private static void play(GameEngine engine, Random random, CardCounter cards) {
        GameState state = engine.state();

        for (int action = 0;
                action < MAX_ACTIONS && state.phase() != GameState.Phase.GAME_OVER;
                action++) {
            switch (state.phase()) {
                case WAITING_FOR_ROLL -> {
                    if (state.cardWindow() == CardWindow.BEFORE_FIRST_THROW) {
                        buyRandomCard(engine, random, cards);
                    }

                    boolean locked = state.diceLocked();
                    engine.rollDice();

                    if (locked) {
                        cards.lockedThrows++;
                        assertFalse(state.latestRoll().hasMultiplier(), "Locked dice roll no multiplier");
                    }
                }

                case WAITING_FOR_MOVE, WAITING_FOR_SURPRISE_CHOICE -> {
                    if (state.cardWindow() == CardWindow.CHOOSING_PIECE) {
                        buyExactMove(engine, random, cards);
                    }

                    List<Move> moves = state.legalMoves();
                    assertTrue(engine.movePiece(moves.get(random.nextInt(moves.size())).pieceId()));
                }

                case WAITING_FOR_QUESTION_ANSWER -> engine.submitQuestionAnswer(random.nextInt(4));
                default -> fail("The engine stopped in " + state.phase());
            }

            for (Piece piece : state.pieces()) {
                assertTrue(piece.step() >= Piece.IN_CASTLE && piece.step() <= state.board().finishStep());
            }
            for (Player player : state.players()) {
                assertTrue(engine.coinsOf(player) >= 0);
            }
        }
    }

    /** Buys an available card through the shop, prioritizing card types not yet covered. */
    private static void buyRandomCard(GameEngine engine, Random random, CardCounter cards) {
        ExtremeCardShop.Snapshot shop = engine.cardShop();
        List<ExtremeCardShop.Offer> available = shop.offers().stream()
                .filter(ExtremeCardShop.Offer::available)
                .toList();

        if (available.isEmpty()) {
            return;
        }

        List<ExtremeCardShop.Offer> notYetCovered = available.stream()
                .filter(offer -> !cards.bought.contains(offer.card()))
                .toList();

        ExtremeCardShop.Offer offer;
        if (!notYetCovered.isEmpty()) {
            offer = notYetCovered.get(random.nextInt(notYetCovered.size()));
        } else {
            if (random.nextInt(8) >= 3) {
                return;
            }
            offer = available.get(random.nextInt(available.size()));
        }

        ExtremeCardShop.Target target =
                offer.targets().get(random.nextInt(offer.targets().size()));

        ExtremeCardShop.PurchaseResult result = engine.buyCard(
                new ExtremeCardShop.PurchaseRequest(
                        shop.turnId(), shop.playerIndex(), offer.card(), target.id()));

        if (result.successful()) {
            assertEquals(shop.balance() - offer.card().price(), engine.cardShop().balance());
            cards.bought.add(offer.card());
        }
    }

    /** Buys Exact Move through the shop after the throw and before choosing a piece. */
    private static boolean buyExactMove(GameEngine engine, Random random, CardCounter cards) {
        ExtremeCardShop.Snapshot shop = engine.cardShop();

        ExtremeCardShop.Offer offer = shop.offers().stream()
                .filter(item -> item.card() == ExtremeCard.EXACT_MOVE)
                .findFirst()
                .orElseThrow();

        if (!offer.available()) {
            return false;
        }

        if (cards.bought.contains(ExtremeCard.EXACT_MOVE) && random.nextInt(4) != 0) {
            return false;
        }

        ExtremeCardShop.Target target =
                offer.targets().get(random.nextInt(offer.targets().size()));

        ExtremeCardShop.PurchaseResult result = engine.buyCard(
                new ExtremeCardShop.PurchaseRequest(
                        shop.turnId(), shop.playerIndex(), offer.card(), target.id()));

        if (!result.successful()) {
            return false;
        }

        assertEquals(shop.balance() - offer.card().price(), engine.cardShop().balance());
        cards.bought.add(ExtremeCard.EXACT_MOVE);
        cards.exactMoves++;
        return true;
    }

    /** How often the cards really changed a throw or a move. */
    private static final class CardCounter {
        private int lockedThrows;
        private int exactMoves;
        private final Set<ExtremeCard> bought = EnumSet.noneOf(ExtremeCard.class);
    }

    /** Counts the movements that started on a jump's entry and ended on its target. */
    private static final class JumpCounter implements GameListener {
        private final GameState state;
        private int jumps;

        JumpCounter(GameState state) {
            this.state = state;
        }

        @Override
        public void onPieceMoved(Move move) {
            PlayerColor color = state.piece(move.pieceId()).color();
            Jump jump = state.board().jumpFrom(state.board().positionOf(color, move.fromStep()));

            if (jump != null
                    && jump.signedSteps() == move.steps()
                    && jump.target().equals(state.board().positionOf(color, move.toStep()))) {
                jumps++;
            }
        }
    }
}