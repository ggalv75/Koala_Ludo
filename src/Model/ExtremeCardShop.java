package Model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;

/** Central purchase coordinator for a single Extreme game; the View receives only immutable data. */
public final class ExtremeCardShop {

    /** Stable selection ID and human-readable label. */
    public record Target(String id, String label) {
        public Target {
            requireId(id, "target");
            Objects.requireNonNull(label, "label");
        }
        @Override public String toString() { return label; }
    }

    /** Current card availability and legal selections for the shop window. */
    public record Offer(ExtremeCard card, boolean available, String reason, List<Target> targets) {
        public Offer {
            Objects.requireNonNull(card, "card");
            Objects.requireNonNull(reason, "reason");
            targets = List.copyOf(targets);
        }
    }

    /** A fresh view of the active player's shop, not a writable game state. */
    public record Snapshot(String playerName, int playerIndex, int balance, String turnId,
                           CardWindow window, List<Offer> offers) {
        public Snapshot {
            Objects.requireNonNull(playerName, "playerName");
            requireId(turnId, "turn");
            Objects.requireNonNull(window, "window");
            offers = List.copyOf(offers);
        }
    }

    /** A selection made against a particular player's full turn. */
    public record PurchaseRequest(String turnId, int playerIndex, ExtremeCard card,
                                  String targetId) {
        public PurchaseRequest {
            requireId(turnId, "turn");
            Objects.requireNonNull(card, "card");
            requireId(targetId, "target");
        }
    }

    /** The outcome shown to the player after revalidation and execution. */
    public record PurchaseResult(boolean successful, String message) {
        public PurchaseResult { Objects.requireNonNull(message, "message"); }
    }

    /** An effect owned by the engine or another card component. */
    interface CardEffect {
        /** Pure query: return legal targets without changing game state. */
        List<Target> targets(GameState state);

        /**
         * Revalidate and activate. False must leave state unchanged; true must preserve the
         * purchase window and current player. The effect must not charge coins, record a
         * purchase, change phase, or publish intermediate notifications.
         */
        boolean activate(GameState state, Target target);
    }

    /** Engine-approved release, without a normal landing, capture or turn completion. */
    @FunctionalInterface
    interface BaseExitCommitter {
        boolean commit(GameState state, Move approvedMove);
    }

    public static final Target NO_TARGET = new Target("none", "ללא בחירת מטרה");

    private final ExtremeEconomy economy;
    private final ExtremeRewardRules rewards;
    private final ExtremeDoubleReward doubleReward;
    private final EnumMap<ExtremeCard, CardEffect> effects = new EnumMap<>(ExtremeCard.class);
    private final Set<String> purchasedTurns = new HashSet<>();
    private final Set<String> closedTurns = new HashSet<>();
    private boolean purchasing;
    private String observedTurnId;

    /** Connect the built-in effects; a null base committer keeps that card safely unavailable. */
    ExtremeCardShop(ExtremeEconomy economy, BaseExitCommitter baseExit) {
        this.economy = Objects.requireNonNull(economy, "economy");
        this.rewards = new ExtremeRewardRules(economy);
        this.doubleReward = new ExtremeDoubleReward(economy);

        effects.put(ExtremeCard.CONDITIONAL_REROLL, effect(
                state -> state.cardTurn().rerollArmed() ? List.of() : List.of(NO_TARGET),
                (state, target) -> CardTurnRules.armConditionalReroll(state)));

        effects.put(ExtremeCard.DICE_LOCK, effect(
                state -> state.players().stream()
                        .filter(player -> player != state.currentPlayer() && !player.isFinished()
                                && !state.cardTurn().lockWaitsFor(player.index()))
                        .map(player -> new Target("player:" + player.index(), player.name()))
                        .toList(),
                (state, target) -> CardTurnRules.lockDice(state,
                        state.players().get(numberAfterPrefix(target.id(), "player:")))));

        if (baseExit != null) {
            effects.put(ExtremeCard.BASE_EXIT, effect(
                    state -> ExtremeBaseExit.eligibleMoves(state).stream()
                            .map(move -> new Target("piece:" + move.pieceId(),
                                    "כלי " + state.piece(move.pieceId()).number()))
                            .toList(),
                    (state, target) -> ExtremeBaseExit.activate(state,
                            numberAfterPrefix(target.id(), "piece:"),
                            move -> baseExit.commit(state, move))));
        }
    }

    /** Register an external card effect once, without replacing the built-in effects. */
    synchronized void registerEffect(ExtremeCard card, CardEffect effect) {
        Objects.requireNonNull(card, "card");
        Objects.requireNonNull(effect, "effect");
        switch (card) {
            case EXACT_MOVE, SHIELD, MANDATORY_QUESTION, SNAKE_IMMUNITY -> {
                if (effects.putIfAbsent(card, effect) != null) {
                    throw new IllegalStateException("Card effect already registered: " + card);
                }
            }
            default -> throw new IllegalArgumentException("Built-in card: " + card);
        }
    }

    /** Return the current balance for the board sidebar. */
    public int balanceOf(int playerIndex) { return economy.balanceOf(playerIndex); }

    /** Build a fresh offer list using the authoritative state and full-turn ID. */
    synchronized Snapshot snapshot(GameState state) {
        String turnId = observeTurn(state);
        int player = state.currentPlayerIndex();
        CardWindow window = state.cardWindow();
        int balance = state.difficulty().hasCards() ? economy.balanceOf(player) : 0;
        List<Offer> offers = new ArrayList<>();
        for (ExtremeCard card : ExtremeCard.values()) {
            offers.add(offer(state, turnId, window, balance, card));
        }
        return new Snapshot(state.currentPlayer().name(), player, balance, turnId, window, offers);
    }

    /** Process one purchase from a current snapshot; every rejection preserves money and quota. */
    synchronized PurchaseResult purchase(GameState state, PurchaseRequest request) {
        Objects.requireNonNull(request, "request");
        String currentTurnId = observeTurn(state);
        if (purchasing) return rejected("רכישה כבר מתבצעת.");
        if (!currentTurnId.equals(request.turnId()) || request.playerIndex() != state.currentPlayerIndex()) {
            return rejected("התור השתנה. יש לפתוח את החנות מחדש.");
        }

        purchasing = true;
        try {
            synchronized (economy) {
                Snapshot now = snapshot(state);
                Offer offered = now.offers().stream()
                        .filter(item -> item.card() == request.card()).findFirst().orElseThrow();
                if (!offered.available()) return rejected(offered.reason());
                Target target = offered.targets().stream()
                        .filter(item -> item.id().equals(request.targetId())).findFirst().orElse(null);
                if (target == null) return rejected("המטרה שנבחרה כבר אינה חוקית.");

                int player = now.playerIndex();
                String eventId = state.eventIds().purchase();
                if (!economy.canPurchase(player, request.card(), eventId)) {
                    return rejected("אין מספיק מטבעות או שהרכישה כבר בוצעה.");
                }

                boolean accepted;
                if (request.card() == ExtremeCard.DOUBLE_REWARD) {
                    // This existing component already charges the balance once.
                    accepted = doubleReward.tryPurchase(player, currentTurnId, now.window());
                } else {
                    CardEffect effect = effects.get(request.card());
                    accepted = effect != null && effect.activate(state, target);
                    if (accepted) {
                        // A successful adapter must preserve the window and not mutate the economy.
                        if (state.currentPlayerIndex() != player || state.cardWindow() != now.window()) {
                            throw new IllegalStateException("Card effect changed the purchase window");
                        }
                        if (!economy.tryPurchase(player, request.card(), eventId)) {
                            throw new IllegalStateException("Approved card charge failed");
                        }
                    }
                }
                if (!accepted) return rejected("לא ניתן להפעיל את הקלף במצב הנוכחי.");

                // Gal's engine-side quota is consumed only after activation and payment succeed.
                CardTurnRules.recordCardBought(state);
                purchasedTurns.add(currentTurnId);
                return new PurchaseResult(true, "הקלף " + request.card().displayName() + " נרכש בהצלחה!");
            }
        } finally {
            purchasing = false;
        }
    }

    /** Route a validated question answer through the double-reward lifecycle. */
    synchronized ExtremeDoubleReward.AnswerOutcome resolveAnswer(GameState state, int playerIndex,
                                                     QuestionLevel level, boolean correct) {
        if (!state.difficulty().hasCards()) return new ExtremeDoubleReward.AnswerOutcome(false, false, 0);
        return doubleReward.resolveAnswer(playerIndex, observeTurn(state), level, correct,
                state.eventIds().answer());
    }

    /** Capture coins are credited once per player and move using Gal's authoritative ID. */
    boolean rewardCapture(GameState state, int playerIndex) {
        return state.difficulty().hasCards()
                && rewards.rewardCapture(playerIndex, state.eventIds().capture(playerIndex));
    }

    /** Credit the piece's owner once when the engine confirms that the piece has finished. */
    boolean rewardFinish(GameState state, int pieceId) {
        if (!state.difficulty().hasCards() || pieceId < 0 || pieceId >= state.pieces().size()) return false;
        Piece piece = state.piece(pieceId);
        return state.isFinished(piece)
                && rewards.rewardFinish(piece.ownerIndex(), state.eventIds().finish(pieceId));
    }

    /** Use the current landing's surprise ID before resolving any movement caused by it. */
    boolean applySurpriseCoins(GameState state, int playerIndex, int coinChange) {
        return state.difficulty().hasCards()
                && rewards.applySurpriseCoins(playerIndex, coinChange, state.eventIds().surprise());
    }

    /** Expose the double-reward effect for the board's status indicators. */
    synchronized boolean doubleRewardActive(GameState state, int playerIndex) {
        return state.difficulty().hasCards() && doubleReward.isActive(playerIndex, observeTurn(state));
    }

    /** Clear this full turn's unused effect and reject stale shop requests from it. */
    synchronized void endTurn(GameState state) {
        String turnId = state.eventIds().purchase();
        closedTurns.add(turnId);
        doubleReward.endTurn(turnId);
    }

    /** Track the engine's turn identity and automatically expire the old effect when it changes. */
    private String observeTurn(GameState state) {
        String current = state.eventIds().purchase();
        if (observedTurnId != null && !observedTurnId.equals(current)) {
            closedTurns.add(observedTurnId);
            doubleReward.endTurn(observedTurnId);
        }
        observedTurnId = current;
        return current;
    }

    /** Compute availability in the same order for the UI and transaction validation. */
    private Offer offer(GameState state, String turnId, CardWindow window, int balance, ExtremeCard card) {
        String reason = "";
        if (!state.difficulty().hasCards()) reason = "החנות זמינה רק ברמת אקסטרים.";
        else if (closedTurns.contains(turnId) || purchasedTurns.contains(turnId)
                || state.cardTurn().cardBought()) reason = "כבר בוצעה רכישה בתור זה או שהתור הסתיים.";
        else if (window == CardWindow.CLOSED) reason = "לא ניתן לקנות קלפים בזמן הפעולה הנוכחית.";
        else if (card == ExtremeCard.EXACT_MOVE && window != CardWindow.CHOOSING_PIECE)
            reason = "זמין לאחר ההטלה ולפני בחירת כלי.";
        else if (card != ExtremeCard.EXACT_MOVE && window != CardWindow.BEFORE_FIRST_THROW)
            reason = "זמין לפני ההטלה הראשונה בלבד.";
        else if (balance < card.price()) reason = "אין מספיק מטבעות.";

        if (!reason.isEmpty()) return new Offer(card, false, reason, List.of());

        if (card == ExtremeCard.DOUBLE_REWARD) {
            return doubleReward.isActive(state.currentPlayerIndex(), turnId)
                    ? new Offer(card, false, "כפל תגמול כבר פעיל.", List.of())
                    : new Offer(card, true, "", List.of(NO_TARGET));
        }

        CardEffect effect = effects.get(card);
        if (effect == null) return new Offer(card, false, "הקלף טרם חובר למנוע.", List.of());
        List<Target> targets = List.copyOf(effect.targets(state));
        if (targets.isEmpty() && card == ExtremeCard.SHIELD) {
            return new Offer(card, false, "דרוש כלי שלך במסלול המשותף ללא אפוד.", List.of());
        }
        if (targets.isEmpty()) return new Offer(card, false, "אין מטרה חוקית לקלף.", List.of());
        return new Offer(card, true, "", targets);
    }

    /** Create a small adapter around a pure target query and guarded activation. */
    private static CardEffect effect(Function<GameState, List<Target>> targets,
                                     BiPredicate<GameState, Target> activate) {
        return new CardEffect() {
            @Override public List<Target> targets(GameState state) { return targets.apply(state); }
            @Override public boolean activate(GameState state, Target target) {
                return activate.test(state, target);
            }
        };
    }

    /** Extract an integer from a stable target identifier manufactured by this shop. */
    private static int numberAfterPrefix(String id, String prefix) {
        if (!id.startsWith(prefix)) throw new IllegalArgumentException("Invalid target: " + id);
        return Integer.parseInt(id.substring(prefix.length()));
    }

    /** Create a result for a rejected action without changing balance or quota. */
    private static PurchaseResult rejected(String message) { return new PurchaseResult(false, message); }

    /** Require engine IDs to be stable and non-blank. */
    private static void requireId(String value, String type) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + type + " ID");
    }
}
