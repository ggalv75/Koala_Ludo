package Model;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Connects the cards that live outside the shop to it. Every card tells the shop its legal targets
 * and how to activate it; {@link ExtremeCardShop} does the rest (time, balance, payment and quota).
 */
final class ExtremeCardEffects {
    private ExtremeCardEffects() { }

    /** Called once for every new game. */
    static void registerAll(ExtremeCardShop shop) {
        shop.registerEffect(ExtremeCard.EXACT_MOVE, new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return exactMoveTargets(state);
            }

            @Override
            public boolean activate(GameState state, ExtremeCardShop.Target target) {
                return activateExactMove(state, target);
            }
        });

        shop.registerEffect(ExtremeCard.SHIELD, new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return CardTurnRules.shieldTargets(state).stream()
                        .map(piece -> new ExtremeCardShop.Target(
                                "piece:" + piece.id(),
                                "כלי " + piece.number()))
                        .toList();
            }

            @Override
            public boolean activate(GameState state, ExtremeCardShop.Target target) {
                for (Piece piece : state.piecesOf(state.currentPlayer())) {
                    if (target.id().equals("piece:" + piece.id())) {
                        return CardTurnRules.activateShield(state, piece.id());
                    }
                }
                return false;
            }
        });

        shop.registerEffect(ExtremeCard.MANDATORY_QUESTION, new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return CardTurnRules.mandatoryQuestionTargets(state).stream()
                        .map(player -> new ExtremeCardShop.Target(
                                mandatoryQuestionTargetId(player.index()),
                                player.name()))
                        .toList();
            }

            @Override
            public boolean activate(GameState state, ExtremeCardShop.Target target) {
                for (Player player : CardTurnRules.mandatoryQuestionTargets(state)) {
                    if (target.id().equals(mandatoryQuestionTargetId(player.index()))) {
                        return CardTurnRules.assignMandatoryQuestion(state, player.index());
                    }
                }
                return false;
            }
        });

        shop.registerEffect(ExtremeCard.SNAKE_IMMUNITY, withoutTarget(
                state -> !state.snakeImmunityActive(),
                CardTurnRules::activateSnakeImmunity));
    }

    /** Return only exact-move choices that are legal for the current roll and board. */
    private static List<ExtremeCardShop.Target> exactMoveTargets(GameState state) {
        if (CardTurnRules.windowOf(state) != CardWindow.CHOOSING_PIECE) {
            return List.of();
        }

        List<ExtremeCardShop.Target> targets = new ArrayList<>();

        for (Move move : state.legalMoves()) {
            Piece piece = state.piece(move.pieceId());

            for (int extraSteps = 1; extraSteps <= GameRules.MAX_EXTRA_STEPS; extraSteps++) {
                if (MoveValidator.extendedMove(state, move, extraSteps).isPresent()) {
                    targets.add(new ExtremeCardShop.Target(
                            exactMoveTargetId(move.pieceId(), extraSteps),
                            "כלי " + piece.number() + " (+" + extraSteps + ")"));
                }
            }
        }

        return List.copyOf(targets);
    }

    /** Recheck the selected exact-move choice before applying it. */
    private static boolean activateExactMove(
            GameState state, ExtremeCardShop.Target target) {
        for (Move move : state.legalMoves()) {
            for (int extraSteps = 1; extraSteps <= GameRules.MAX_EXTRA_STEPS; extraSteps++) {
                if (exactMoveTargetId(move.pieceId(), extraSteps).equals(target.id())) {
                    return CardTurnRules.extendMove(state, move.pieceId(), extraSteps);
                }
            }
        }
        return false;
    }

    private static String exactMoveTargetId(int pieceId, int extraSteps) {
        return "exact:" + pieceId + ":" + extraSteps;
    }

    private static String mandatoryQuestionTargetId(int playerIndex) {
        return "player:" + playerIndex;
    }

    /** The cards that affect the player now, or that wait for the player's next turn. */
    static Set<ExtremeCard> activeOn(GameState state, ExtremeCardShop shop, Player player) {
        CardTurnState cards = state.cardTurn();
        int index = player.index();
        boolean hasTurn = index == state.currentPlayerIndex();
        Set<ExtremeCard> active = EnumSet.noneOf(ExtremeCard.class);
        if (state.piecesOf(player).stream().anyMatch(state::isShielded)) active.add(ExtremeCard.SHIELD);
        if (cards.lockWaitsFor(index) || hasTurn && cards.diceLocked()) active.add(ExtremeCard.DICE_LOCK);
        if (cards.owesQuestion(index)) active.add(ExtremeCard.MANDATORY_QUESTION);
        if (shop.doubleRewardActive(state, index)) active.add(ExtremeCard.DOUBLE_REWARD);
        if (hasTurn && cards.rerollArmed()) active.add(ExtremeCard.CONDITIONAL_REROLL);
        if (hasTurn && cards.snakeImmunityActive()) active.add(ExtremeCard.SNAKE_IMMUNITY);
        return active;
    }

    /** A card that works for the current player and needs no choice. */
    private static ExtremeCardShop.CardEffect withoutTarget(
            Predicate<GameState> available,
            Predicate<GameState> activate) {
        return new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return available.test(state)
                        ? List.of(ExtremeCardShop.NO_TARGET)
                        : List.of();
            }

            @Override
            public boolean activate(GameState state, ExtremeCardShop.Target target) {
                return activate.test(state);
            }
        };
    }
}