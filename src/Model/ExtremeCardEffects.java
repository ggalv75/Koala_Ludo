package Model;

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
        shop.registerEffect(ExtremeCard.SHIELD, new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return CardTurnRules.shieldTargets(state).stream()
                        .map(piece -> new ExtremeCardShop.Target("piece:" + piece.id(), "כלי " + piece.number()))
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
        shop.registerEffect(ExtremeCard.SNAKE_IMMUNITY, withoutTarget(
                state -> !state.snakeImmunityActive(), CardTurnRules::activateSnakeImmunity));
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
    private static ExtremeCardShop.CardEffect withoutTarget(Predicate<GameState> available,
                                                            Predicate<GameState> activate) {
        return new ExtremeCardShop.CardEffect() {
            @Override
            public List<ExtremeCardShop.Target> targets(GameState state) {
                return available.test(state) ? List.of(ExtremeCardShop.NO_TARGET) : List.of();
            }

            @Override
            public boolean activate(GameState state, ExtremeCardShop.Target target) {
                return activate.test(state);
            }
        };
    }
}
