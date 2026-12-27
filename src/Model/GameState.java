package Model;

import java.util.*;

/**
 * Everything the screens need to show the current game. Public methods are read-only;
 * only classes of the Model package change the state.
 */
public final class GameState {
    public enum Phase {
        WAITING_FOR_ROLL, WAITING_FOR_MOVE,
        RESOLVING_EFFECTS, WAITING_FOR_SURPRISE_CHOICE,
        WAITING_FOR_QUESTION_ANSWER, WAITING_FOR_QUESTION_EFFECT, GAME_OVER
    }

    private static final int LOG_SIZE = 40;
    private final Board board;
    private final List<Player> players;
    private final List<Piece> pieces;
    private int currentPlayerIndex;
    private final TurnState turnState = new TurnState();
    private final CardTurnState cardTurn = new CardTurnState();
    private final EventIds eventIds = new EventIds();
    private DiceRoll lastRoll;
    private DiceRoll latestRoll;
    private Phase phase = Phase.WAITING_FOR_ROLL;
    private List<Move> legalMoves = List.of();
    private final Deque<String> log = new ArrayDeque<>();
    private GameResult result;
    private String feedbackMessage;
    private Integer displayedTrackStepsOverride;
    private Question activeQuestion;
    private Integer questionPieceId;
    private QuestionService.AnswerResult pendingQuestionResult;

    /** FR-04: four pieces per player, all starting in the owner's castle. */
    GameState(Board board, List<Player> players) {
        this.board = Objects.requireNonNull(board);
        this.players = List.copyOf(players);
        List<Piece> created = new ArrayList<>();
        for (Player player : this.players) {
            for (int n = 1; n <= GameRules.PIECES_PER_PLAYER; n++) {
                created.add(new Piece(created.size(), player.index(), n, player.color()));
            }
        }
        this.pieces = List.copyOf(created);
    }

    /** Return the board used by the current game. */
    public Board board() { return board; }
    /** FR-06: the level is fixed for the whole game (there is no setter). */
    public Difficulty difficulty() { return board.difficulty(); }
    /** Return the immutable list of participating players. */
    public List<Player> players() { return players; }
    /** Return every piece in the current game. */
    public List<Piece> pieces() { return pieces; }
    /** Return the player whose turn is active. */
    public Player currentPlayer() { return players.get(currentPlayerIndex); }
    /** Return the index of the active player. */
    public int currentPlayerIndex() { return currentPlayerIndex; }
    /** Return the current streak of successive sixes. */
    public int consecutiveSixes() { return turnState.consecutiveSixes(); }
    /** Gal's pending special roll for surprises. */
    public boolean specialRollPending() { return turnState.specialRollPending(); }
    /** Boost/UltraBoost multiplier to be used by the next roll. */
    public MultiplierDie nextThrowMultiplier() {
        if (diceLocked()) return MultiplierDie.NONE;
        return specialRollPending() ? MultiplierDie.ULTRA_BOOST : difficulty().multiplierDie();
    }
    /** Gal's skip-turn state. */
    public boolean losesNextTurn(Player player) { return turnState.losesNextTurn(player.index()); }
    /** Extreme: whether the current player rolls the step die only in this turn. */
    public boolean diceLocked() { return cardTurn.diceLocked(); }
    /** Extreme: snake immunity belongs to the current player for this full turn only. */
    public boolean snakeImmunityActive() {
        return phase != Phase.GAME_OVER && cardTurn.snakeImmunityActive();
    }
    /** Extreme: whether a shop card can be bought now, and which kind. */
    public CardWindow cardWindow() { return CardTurnRules.windowOf(this); }
    /** Extreme: whether the piece wears a shield and cannot be captured. */
    public boolean isShielded(Piece piece) {
        return difficulty().hasCards() && phase != Phase.GAME_OVER
                && piece != null && cardTurn.isShielded(piece.id())
                && pieces.contains(piece) && !players.get(piece.ownerIndex()).isFinished();
    }
    /** Return the roll awaiting a piece move, or null when no roll is active. */
    public DiceRoll lastRoll() { return lastRoll; }
    /** Return the last actual die result, including between turns. */
    public DiceRoll latestRoll() { return latestRoll; }
    /** Return the current phase of the game turn. */
    /** Whether Exact Move currently overrides the displayed track distance. */
    public boolean hasDisplayedTrackStepsOverride() {
        return displayedTrackStepsOverride != null;
    }

    /** Track distance for the UI, including an active Exact Move selection. */
    public int displayedTrackSteps() {
        if (displayedTrackStepsOverride != null) {
            return displayedTrackStepsOverride;
        }
        return latestRoll == null ? 0 : latestRoll.trackSteps();
    }
    public Phase phase() { return phase; }
    /** Return the immutable set of currently available moves. */
    public List<Move> legalMoves() { return legalMoves; }
    /** Return the finished game result when available. */
    public GameResult result() { return result; }

    /** Return the public data of the question awaiting an answer, if any. */
    public Optional<Question> activeQuestion() { return Optional.ofNullable(activeQuestion); }
    /** Return the piece involved in the question, until its effect has been applied. */
    public OptionalInt questionPieceId() {
        return questionPieceId == null ? OptionalInt.empty() : OptionalInt.of(questionPieceId);
    }
    /** Return a submitted answer that still needs its movement effect (FR-37). */
    public Optional<QuestionService.AnswerResult> pendingQuestionResult() {
        return Optional.ofNullable(pendingQuestionResult);
    }

    /** Return one piece by its stable identifier. */
    public Piece piece(int id) { return pieces.get(id); }

    /** Return all pieces belonging to the requested player. */
    public List<Piece> piecesOf(Player player) {
        List<Piece> own = new ArrayList<>();
        for (Piece piece : pieces) if (piece.ownerIndex() == player.index()) own.add(piece);
        return own;
    }

    /** Check whether a piece has reached the final finish position. */
    public boolean isFinished(Piece piece) { return piece.step() >= board.finishStep(); }

    /** The square the piece stands on, or null when it is in the castle or the finish area. */
    public Position positionOf(Piece piece) { return board.positionOf(piece.color(), piece.step()); }

    /** Count a player's pieces already inside the finish. */
    public int finishedPieceCount(Player player) {
        int count = 0;
        for (Piece piece : piecesOf(player)) if (isFinished(piece)) count++;
        return count;
    }

    /** Check whether a piece has a legal move in this phase. */
    public boolean canMove(Piece piece) {
        return legalMoves.stream().anyMatch(move -> move.pieceId() == piece.id());
    }

    /** Return the most recent game-log entry. */
    public String lastMessage() { return log.isEmpty() ? "" : log.peekFirst(); }

    /** Most recent messages first. */
    public List<String> recentLog() { return List.copyOf(log); }

    /** Return the current feedback message, or null if none exists. */
    public String feedbackMessage() { return feedbackMessage; }

    /** Update the feedback displayed outside the game log. */
    void setFeedbackMessage(String message) { feedbackMessage = message; }

    /** FR-33: hold the question and its moving piece while waiting for an answer. */
    void beginQuestion(Question question, int pieceId) {
        if (activeQuestion != null || questionPieceId != null || pendingQuestionResult != null) {
            throw new IllegalStateException("Another question is already active");
        }
        Piece piece = piece(pieceId);
        if (players.get(piece.ownerIndex()).isFinished() || piece.isInCastle() || isFinished(piece)) {
            throw new IllegalArgumentException("Question requires an active piece, including one moved by a surprise");
        }
        activeQuestion = Objects.requireNonNull(question, "question");
        questionPieceId = pieceId;
        pendingQuestionResult = null;
        legalMoves = List.of();
        phase = Phase.WAITING_FOR_QUESTION_ANSWER;
    }

    /** FR-36: retain the result until FR-37 movement is implemented and applied. */
    void recordQuestionAnswer(QuestionService.AnswerResult answer) {
        if (phase != Phase.WAITING_FOR_QUESTION_ANSWER || activeQuestion == null ||
                questionPieceId == null || !activeQuestion.level().equals(answer.level()) ||
                activeQuestion.id() != answer.questionId()) {
            throw new IllegalStateException("Answer does not match the pending question");
        }
        activeQuestion = null;
        pendingQuestionResult = answer;
        phase = Phase.WAITING_FOR_QUESTION_EFFECT;
    }

    /** Release question metadata after FR-37 movement and turn resolution in a later stage. */
    void clearQuestion() {
        activeQuestion = null;
        questionPieceId = null;
        pendingQuestionResult = null;
    }

    /** Update the active player as part of turn management. */
    void setCurrentPlayerIndex(int index) { this.currentPlayerIndex = index; }
    /** Update the current six-roll streak. */
    void setConsecutiveSixes(int count) { turnState.setConsecutiveSixes(count); }
    /** Preserve the turn bookkeeping from the main branch. */
    TurnState turnState() { return turnState; }
    /** Extreme: turn bookkeeping of the shop cards. */
    CardTurnState cardTurn() { return cardTurn; }
    /** Extreme: ids of the monetary events, so none is charged or credited twice. */
    EventIds eventIds() { return eventIds; }
    /** Update the active roll and retain non-null results for the persistent die display. */
    void setLastRoll(DiceRoll roll) {
        this.lastRoll = roll;
        if (roll != null) this.latestRoll = roll;
    }
    /** Show the selected extended distance without changing the dice result. */
    void setDisplayedTrackStepsOverride(int steps) {
        if (steps < 0) {
            throw new IllegalArgumentException("Displayed track steps cannot be negative");
        }
        displayedTrackStepsOverride = steps;
    }

    /** Clear the Exact Move display after the move or before another roll. */
    void clearDisplayedTrackStepsOverride() {
        displayedTrackStepsOverride = null;
    }
    /** Change the active phase of the game. */
    void setPhase(Phase phase) { this.phase = phase; }
    /** Store an immutable copy of the current legal moves. */
    void setLegalMoves(List<Move> moves) { this.legalMoves = List.copyOf(moves); }
    /** Store the final outcome after the game ends. */
    void setResult(GameResult result) { this.result = result; }

    /** Append a recent message while enforcing the history limit. */
    void log(String message) {
        log.addFirst(message);
        while (log.size() > LOG_SIZE) log.removeLast();
    }
}
