package Model;

/**
 * Numbers the turns, moves and landings of one game and builds from them the ids of the monetary
 * events of the Extreme level. {@link ExtremeEconomy} accepts every id once, so an event that is
 * reported twice (for example a double click) must get the same id, and a new event a new one.
 *
 * <ul>
 *   <li>A turn is everything until control passes to another player.</li>
 *   <li>A move is one throw and all the landings that follow from it.</li>
 *   <li>A landing is one movement of a piece. Coming back to the same square is a new landing.</li>
 * </ul>
 */
final class EventIds {
    private int turn = 1;
    private int move;
    private int landing;

    /** Control passed to another player, see {@link TurnManager#passTurn}. */
    void startTurn() { turn++; }
    /** The current player throws the dice. */
    void startMove() { move++; }
    /** A piece is about to change its place. */
    void startLanding() { landing++; }

    /** Buying a card: one in a full turn. */
    String purchase() { return "turn-" + turn + "-purchase"; }

    /**
     * Capture reward: one for a player in a move, also when a chain of landings captures twice.
     * It stays the same until the next throw, so listeners may use it although they are notified
     * only after the whole chain.
     */
    String capture(int playerIndex) { return "move-" + move + "-capture-player-" + playerIndex; }

    /** Reward for the question of the current landing. Ask before the answer moves the piece. */
    String answer() { return "landing-" + landing + "-answer"; }

    /** Coins won or lost in the surprise of the current landing. Ask before its effect moves the piece. */
    String surprise() { return "landing-" + landing + "-surprise"; }

    /** Finish reward: a piece reaches the finish once in a game. */
    String finish(int pieceId) { return "piece-" + pieceId + "-finish"; }
}
