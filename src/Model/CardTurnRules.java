package Model;

/**
 * Purchase windows and activation of turn-based card effects (Extreme level only).
 *
 * <p>The card shop is responsible for prices and coins. To sell a card it checks the balance, calls
 * the method of the card, and only if that returns true it charges the player and calls
 * {@link #recordCardBought}. A method that returns false changed nothing.
 */
final class CardTurnRules {
    /** Prevent instantiation of the card rules helper. */
    private CardTurnRules() { }

    /** The purchase window that is open now, see {@link CardWindow}. */
    static CardWindow windowOf(GameState state) {
        CardTurnState cards = state.cardTurn();
        if (!state.difficulty().hasCards() || cards.cardBought()) return CardWindow.CLOSED;
        return switch (state.phase()) {
            case WAITING_FOR_ROLL -> cards.throwMade() ? CardWindow.CLOSED : CardWindow.BEFORE_FIRST_THROW;
            case WAITING_FOR_MOVE -> CardWindow.CHOOSING_PIECE;
            default -> CardWindow.CLOSED;
        };
    }

    /** The current player bought a card, so no other card can be bought until the next turn. */
    static void recordCardBought(GameState state) {
        if (windowOf(state) == CardWindow.CLOSED) throw new IllegalStateException("No card can be bought now");
        state.cardTurn().setCardBought();
    }

    /**
     * Conditional reroll: if the step die of the first throw shows 1 or 2 it is rolled once more.
     * The throw itself is changed in {@link DiceThrow}.
     */
    static boolean armConditionalReroll(GameState state) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW || state.cardTurn().rerollArmed()) return false;
        state.cardTurn().armReroll();
        state.log(state.currentPlayer().name() + ": גלגול חוזר מותנה מוכן להטלה הראשונה");
        return true;
    }

    /** Protect the current player's pieces from snakes until the next full turn begins. */
    static boolean activateSnakeImmunity(GameState state) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW || state.snakeImmunityActive()) return false;
        state.cardTurn().activateSnakeImmunity();
        state.log(state.currentPlayer().name() + ": חסינות מנחשים עד סוף התור");
        return true;
    }

    /**
     * Dice lock: in the next turn in which the rival really rolls, all the rival's throws use the
     * step die only. Not possible against the current player, a player who has finished, or a
     * player who already has a lock waiting.
     */
    static boolean lockDice(GameState state, Player rival) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW) return false;
        if (rival == state.currentPlayer() || rival.isFinished()) return false;
        if (state.cardTurn().lockWaitsFor(rival.index())) return false;
        state.cardTurn().addWaitingLock(rival.index());
        state.log("הקוביות של " + rival.name() + " יינעלו בתור הבא");
        return true;
    }

    /**
     * Called by {@link TurnManager#passTurn} after the next player was chosen. A player who loses a
     * turn is never chosen, so a waiting lock is kept for the turn in which that player rolls.
     */
    static void startNewTurn(GameState state) {
        state.cardTurn().startNewTurn(state.currentPlayerIndex());
        if (state.diceLocked()) {
            state.log(state.currentPlayer().name() + ": הקוביות נעולות, מטילים קוביית צעדים בלבד");
        }
    }
}
