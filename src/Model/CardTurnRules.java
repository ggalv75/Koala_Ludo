package Model;

import java.util.List;
import java.util.Optional;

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

    /**
     * Extreme shield (team rules, pp. 3 and 5). A piece on the shared track can carry
     * the shield even if its current square is safe: the piece may move this turn.
     * The castle, private home path and finish are never purchase targets.
     */
    static List<Piece> shieldTargets(GameState state) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW || state.currentPlayer().isFinished()) {
            return List.of();
        }
        return state.piecesOf(state.currentPlayer()).stream()
                .filter(piece -> !piece.isInCastle() && piece.step() < state.board().homePathStart())
                .filter(piece -> !state.isShielded(piece))
                .toList();
    }

    /** Recheck ownership, location, timing and uniqueness before attaching protection to the piece. */
    static boolean activateShield(GameState state, int pieceId) {
        Optional<Piece> target = shieldTargets(state).stream()
                .filter(piece -> piece.id() == pieceId).findFirst();
        if (target.isEmpty()) return false;
        state.cardTurn().addShield(pieceId);
        state.log(state.currentPlayer().name() + ": אפוד הגנה לכלי " + target.get().number()
                + " עד תחילת התור הבא");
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
    /** Active rivals who can receive a mandatory question before the first throw. */
    static List<Player> mandatoryQuestionTargets(GameState state) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW) {
            return List.of();
        }

        return state.players().stream()
                .filter(player -> player.index() != state.currentPlayerIndex())
                .filter(player -> !player.isFinished())
                .filter(player -> !state.cardTurn().owesQuestion(player.index()))
                .toList();
    }

    /** Revalidate and assign the mandatory question to one eligible rival. */
    static boolean assignMandatoryQuestion(GameState state, int playerIndex) {
        if (windowOf(state) != CardWindow.BEFORE_FIRST_THROW
                || playerIndex < 0
                || playerIndex >= state.players().size()) {
            return false;
        }

        Player target = state.players().get(playerIndex);
        if (target.index() == state.currentPlayerIndex()
                || target.isFinished()
                || state.cardTurn().owesQuestion(playerIndex)) {
            return false;
        }

        state.cardTurn().addOwedQuestion(playerIndex);
        state.log("שאלת חובה הוטלה על " + target.name() + " בתור הבא");
        return true;
    }
    /**
     * Exact move: adds one or two steps to a legal move of the chosen piece. Buying the card is also
     * the choice of the piece, so the longer move becomes the only legal one and the player cannot lose
     * the card by moving another piece. The piece moves when {@link GameEngine#movePiece} is called,
     * after the card was paid for. The dice do not change, so a six still earns another throw.
     */
    static boolean extendMove(GameState state, int pieceId, int extraSteps) {
        if (windowOf(state) != CardWindow.CHOOSING_PIECE) return false;
        Optional<Move> longer = state.legalMoves().stream()
                .filter(move -> move.pieceId() == pieceId)
                .findFirst()
                .flatMap(move -> MoveValidator.extendedMove(state, move, extraSteps));
        if (longer.isEmpty()) return false;
        state.setLegalMoves(List.of(longer.get()));
        state.log(state.currentPlayer().name() + ": תנועה מדויקת, הכלי יתקדם " + longer.get().steps() + " צעדים");
        return true;
    }

    /**
     * Mandatory question: the first landing of the player on the shared track, in the player's own turn,
     * uses the card. The engine asks the question when the chain of landings ends.
     */
    static void pieceLanded(GameState state, Piece piece) {
        boolean onSharedTrack = !piece.isInCastle() && piece.step() < state.board().homePathStart();
        if (!onSharedTrack || piece.ownerIndex() != state.currentPlayerIndex()) return;
        if (state.cardTurn().removeOwedQuestion(piece.ownerIndex())) {
            state.cardTurn().setPieceDueQuestion(piece.id());
        }
    }

    /**
     * Called by {@link TurnManager#passTurn} when the turn of a player comes, before it is checked
     * whether the player loses it: a shield ends also when the turn is lost.
     */
    static void turnReached(GameState state, Player player) {
        if (!state.difficulty().hasCards()) return;
        for (Piece piece : state.piecesOf(player)) {
            if (state.cardTurn().removeShield(piece.id())) state.log(player.name() + ": אפוד ההגנה פג");
        }
    }

    /** Called by {@link TurnManager#passTurn} for a turn that was played or lost: an unused question ends. */
    static void turnEnded(GameState state, Player player) {
        if (state.cardTurn().removeOwedQuestion(player.index())) state.log(player.name() + ": שאלת החובה פקעה");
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
