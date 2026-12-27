package Model;

import java.time.Clock;
import java.util.*;
import java.util.function.Function;

/**
 * Entry point to the game rules and subject of the Observer pattern.
 * Surprise effects are delegated to interchangeable Strategy implementations.
 * The Controller calls game actions; registered listeners receive events.
 */
public final class GameEngine {

    private final GameState state;
    private QuestionService questionService;
    private Function<Position, Optional<QuestionLevel>> questionLevelResolver;
    private QuestionMovementRules questionMovementRules;

    /** Template Method: the level's regular throw. */
    private final DiceThrow regularThrow;

    /** Template Method: the special UltraBoost surprise throw. */
    private final DiceThrow surpriseThrow;

    private final GameClock gameClock;

    /** FR-48: set once the board is on the screen and the game time has started from that moment. */
    private boolean boardShown;

    private final Dice dice;
    private final SurpriseSelector surpriseSelector;

    /** Strategy: effect policies are separate from movement and turn sequencing. */
    private final SurpriseStrategies surpriseStrategies;

    /** Extreme: coins, cards and rewards. At the other levels it offers and pays nothing. */
    private final ExtremeCardShop shop;

    private final List<Runnable> pendingNotifications =
            new ArrayList<>();

    private final List<GameListener> listeners =
            new ArrayList<>();

    /** Initialize a game with validated players and deterministic dependencies. */
    public GameEngine(
            Difficulty difficulty,
            List<String> names,
            List<PlayerColor> colors) {

        this(
                difficulty,
                names,
                colors,
                new Random(),
                new Dice(),
                Clock.systemDefaultZone());
    }

    /** Inject random sources and the clock for repeatable tests. */
    GameEngine(
            Difficulty difficulty,
            List<String> names,
            List<PlayerColor> colors,
            Random boardRandom,
            Dice dice,
            Clock clock) {

        this(
                BoardFactory.create(difficulty, boardRandom),
                names,
                colors,
                dice,
                clock,
                new SurpriseSelector());
    }

    /** Inject a configured board and random sources for integration tests. */
    GameEngine(
            Board board,
            List<String> names,
            List<PlayerColor> colors,
            Dice dice,
            Clock clock,
            SurpriseSelector surpriseSelector) {

        this(
                board,
                names,
                colors,
                dice,
                clock,
                surpriseSelector,
                new SurpriseStrategies());
    }

    /** Replace surprise policies without changing the engine's control flow. */
    GameEngine(
            Board board,
            List<String> names,
            List<PlayerColor> colors,
            Dice dice,
            Clock clock,
            SurpriseSelector surpriseSelector,
            SurpriseStrategies surpriseStrategies) {

        Objects.requireNonNull(board, "board");

        SetupValidator.validate(
                board.difficulty(), names, colors)
                .ifPresent(message -> {
                    throw new IllegalArgumentException(message);
                });

        List<Player> players = new ArrayList<>();

        for (int i = 0; i < names.size(); i++) {
            players.add(new Player(
                    i,
                    names.get(i).trim(),
                    colors.get(i)));
        }

        this.state = new GameState(board, players);

        this.dice = Objects.requireNonNull(
                dice, "dice");

        this.surpriseSelector = Objects.requireNonNull(
                surpriseSelector, "surpriseSelector");

        this.surpriseStrategies = Objects.requireNonNull(
                surpriseStrategies, "surpriseStrategies");

        this.regularThrow = DiceThrow.regularFor(
                board.difficulty().multiplierDie(), dice);

        this.surpriseThrow =
                new SurpriseUltraBoostThrow(dice);

        this.shop = new ExtremeCardShop(
                new ExtremeEconomy(players.size()), this::commitBaseExit);
        ExtremeCardEffects.registerAll(shop);

        this.gameClock = new GameClock(
                Objects.requireNonNull(clock, "clock"));

        state.log("המשחק התחיל!");
    }

    /** Return the current authoritative game state. */
    public GameState state() {
        return state;
    }

    /** Game time for the clock on the board (FR-48). */
    public long elapsedSeconds() {
        // Extreme: keep the displayed game time at zero during onboarding.
        if (state.difficulty().hasCards() && !boardShown) {
            return 0;
        }
        return gameClock.elapsedSeconds();
    }

    /**
     * FR-48: the game is timed "from showing the board". The Controller calls this right after the
     * board is put on the screen, so the time it took to load the question bank and build the board
     * is not counted. Only the first call before the first throw restarts the clock; later calls,
     * and calls after a throw, change nothing, so the time of a game in progress is never lost.
     */
    public void boardShown() {
        if (boardShown || state.latestRoll() != null || state.phase() != GameState.Phase.WAITING_FOR_ROLL) return;
        boardShown = true;
        gameClock.restart();
    }

    /** Register an observer for game events. */
    public void addListener(GameListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    /** Unregister a previously added observer. */
    public void removeListener(GameListener listener) {
        listeners.remove(listener);
    }

    /** Configure questions using the exact answer movement specified in Ludo Project-V2, p. 4. */
    public void configureQuestions(QuestionService service) {
        configureQuestions(service, this::questionLevelFromBoard, QuestionMovementRules.projectRules());
    }

    /** Configure question logic with explicitly approved forward movement rules. */
    public void configureQuestions(QuestionService service, QuestionMovementRules movementRules) {
        configureQuestions(service, this::questionLevelFromBoard, movementRules);
    }

    /** Inject square detection for deterministic tests and future board configurations. */
    void configureQuestions(QuestionService service,
                            Function<Position, Optional<QuestionLevel>> resolver) {
        configureQuestions(service, resolver, QuestionMovementRules.projectRules());
    }

    /** Configure a question resolver and movement rules before the first die roll. */
    void configureQuestions(QuestionService service, Function<Position, Optional<QuestionLevel>> resolver,
                            QuestionMovementRules movementRules) {
        if (questionService != null) throw new IllegalStateException("Questions already configured");
        if (state.phase() != GameState.Phase.WAITING_FOR_ROLL || state.latestRoll() != null) {
            throw new IllegalStateException("Configure questions before the first roll");
        }
        questionService = Objects.requireNonNull(service, "service");
        questionLevelResolver = Objects.requireNonNull(resolver, "resolver");
        questionMovementRules = Objects.requireNonNull(movementRules, "movementRules");
    }

    /** FR-33: resolve Medium-board question squares to their matching difficulty. */
    private Optional<QuestionLevel> questionLevelFromBoard(Position position) {
        if (position == null) return Optional.empty();
        Cell cell = state.board().cellAt(position);
        if (cell == null) return Optional.empty();
        return switch (cell.type()) {
            case QUESTION_EASY -> Optional.of(QuestionLevel.EASY);
            case QUESTION_MEDIUM -> Optional.of(QuestionLevel.MEDIUM);
            case QUESTION_HARD -> Optional.of(QuestionLevel.HARD);
            default -> Optional.empty();
        };
    }

    /**
     * FR-15 to FR-21: choose the regular or special throw and handle its result.
     * {@link DiceThrow#perform(GameState)} defines the Template Method sequence.
     */
    public void rollDice() {
        if (state.phase() != GameState.Phase.WAITING_FOR_ROLL) {
            rejectAction(isWaitingForQuestion() ? "יש להשלים את השאלה לפני ההטלה הבאה." : "בחר כלי לפני הטלה נוספת.");
            return;
        }

        state.clearDisplayedTrackStepsOverride();
        state.setFeedbackMessage(null);

        Player player = state.currentPlayer();

        DiceThrow diceThrow =
                state.turnState().takeSpecialRoll()
                        ? surpriseThrow
                        : regularThrow;

        state.eventIds().startMove();
        ThrowResult result = diceThrow.perform(state);

        state.setLastRoll(result.roll());

        state.log(
                player.name() + ": "
                        + diceThrow.describe(result.roll()));

        switch (result.outcome()) {
            case CHOOSE_PIECE -> {
                state.setLegalMoves(result.legalMoves());
                state.setPhase(
                        GameState.Phase.WAITING_FOR_MOVE);
            }

            case ROLL_AGAIN -> {
                state.log(
                        player.name() + ": אין מהלך חוקי");

                state.log(
                        "תור נוסף ל" + player.name() + "!");

                state.setLastRoll(null);
            }

            case PASS_TURN -> {
                state.log(
                        player.name() + ": אין מהלך חוקי");

                passTurn();
            }

            case THIRD_SIX_CANCELLED -> {
                state.log(
                        player.name()
                                + ": שלוש שישיות ברצף - התור בוטל!");

                passTurn();
            }
        }

        notifyChanged();
    }

    private boolean isWaitingForQuestion() {
        return state.phase() == GameState.Phase.WAITING_FOR_QUESTION_ANSWER
                || state.phase() == GameState.Phase.WAITING_FOR_QUESTION_EFFECT;
    }

    /** Report an invalid action without terminating the game. */
    private void rejectAction(String hint) {
        state.setFeedbackMessage(
                state.phase() == GameState.Phase.GAME_OVER
                        ? "המשחק הסתיים."
                        : hint);

        notifyChanged();
    }

    /** Reject illegal selections or commit one approved move. */
    public boolean movePiece(int pieceId) {
        if (state.phase()
                == GameState.Phase.WAITING_FOR_SURPRISE_CHOICE) {

            return selectSurpriseOpponentPiece(pieceId);
        }

        if (state.phase()
                != GameState.Phase.WAITING_FOR_MOVE) {

            rejectAction(isWaitingForQuestion() ? "יש להשלים את השאלה לפני בחירת כלי נוסף." : "הטל קובייה לפני בחירת כלי.");
            return false;
        }

        Optional<Move> move = state.legalMoves()
                .stream()
                .filter(candidate ->
                        candidate.pieceId() == pieceId)
                .findFirst();

        if (move.isEmpty()) {
            rejectAction("בחר כלי מסומן אחר.");
            return false;
        }

        state.setFeedbackMessage(null);
        apply(move.get());

        return true;
    }

    /** Extreme: the coins of the current player and the cards that can be bought now. */
    public ExtremeCardShop.Snapshot cardShop() {
        return shop.snapshot(state);
    }

    /** Extreme: the coins of any player, for the players list on the board. */
    public int coinsOf(Player player) {
        return shop.balanceOf(player.index());
    }

    /** Extreme: the cards that affect the player now or wait for the player's turn, for the board marks. */
    public Set<ExtremeCard> cardsOn(Player player) {
        return ExtremeCardEffects.activeOn(state, shop, player);
    }

    /** Extreme: buy a card and publish what changed. A rejected purchase changes nothing. */
    public ExtremeCardShop.PurchaseResult buyCard(ExtremeCardShop.PurchaseRequest request) {
        ExtremeCardShop.PurchaseResult result = shop.purchase(state, request);
        if (result.successful()) flushNotifications();
        return result;
    }

    /**
     * Extreme, the base exit card: put the piece on its start square. It is not a landing, so no event
     * follows it. The movement is published by {@link #buyCard}, after the card was paid for.
     */
    private boolean commitBaseExit(GameState game, Move release) {
        if (!ExtremeBaseExit.prepare(game, release.pieceId()).equals(Optional.of(release))) return false;
        MovementOutcome outcome = commitMovement(release);
        pendingNotifications.add(() -> publishMovement(release, outcome));
        state.log(state.currentPlayer().name() + ": כלי יצא מהטירה בעזרת קלף");
        return true;
    }

    /** Accept only an opponent move offered by the pending surprise. */
    public boolean selectSurpriseOpponentPiece(int pieceId) {
        if (state.phase() != GameState.Phase.WAITING_FOR_SURPRISE_CHOICE) {
            rejectAction("אין כרגע בחירת כלי יריב.");
            return false;
        }
        Optional<Move> move = state.legalMoves().stream()
                .filter(candidate -> candidate.pieceId() == pieceId)
                .findFirst();
        if (move.isEmpty()) {
            rejectAction("בחר כלי יריב מסומן.");
            return false;
        }
        int roll = dice.roll().value();
        int steps = (roll + 1) / 2;
        // Extreme: forced backward movement is shortened when its destination is shielded.
        Optional<Move> actualMove = SurpriseMovement.backward(state, pieceId, steps);
        if (actualMove.isEmpty()) {
            // Preserve the original behavior in Easy, Medium and Hard.
            if (!state.difficulty().hasCards()) {
                rejectAction("לא ניתן להזיז את הכלי שנבחר.");
                return false;
            }
            // Extreme: consume the surprise roll even when no legal landing exists.
            // Prevent repeated rolls or selecting another piece after seeing the result.
            state.log("קוביית ההפתעה: " + roll + " - תנועה לאחור: " + steps);
            state.log("תנועת ההפתעה בוטלה: אין יעד חוקי.");
            state.setFeedbackMessage(null);
            state.setLegalMoves(List.of());
            state.setPhase(GameState.Phase.RESOLVING_EFFECTS);
            // Extreme: resolve any pending mandatory question before completing the turn.
            if (askMandatoryQuestion()) {
                return true;
            }
            Player activePlayer = state.currentPlayer();
            endTurnAfterMove(activePlayer, activePlayer.isFinished());
            flushNotifications();
            return true;
        }
        // The log shows the distance after shortening, not only the rolled one.
        state.log("קוביית ההפתעה: " + roll + " - "
                + SurpriseMovement.describeBackward(actualMove.get(), steps));
        state.setFeedbackMessage(null);
        // Extreme: a shortened move triggers all effects of its actual landing square.
        apply(actualMove.get());
        return true;
    }

    /** Resolve movements and chained surprises before completing the turn. */
    private void apply(Move firstMove) {
        Player activePlayer = state.currentPlayer();

        state.setPhase(
                GameState.Phase.RESOLVING_EFFECTS);

        Move nextMove = firstMove;

        // Iteration avoids growing the call stack for chained surprises.
        while (nextMove != null) {
            Move move = nextMove;

            MovementOutcome outcome =
                    commitMovement(move);

            pendingNotifications.add(
                    () -> publishMovement(move, outcome));

            Piece piece = state.piece(move.pieceId());

            if (RankingManager.isGameOver(state)) {
                endGame();
                flushNotifications();
                return;
            }

            Cell landing = state.board().cellAt(
                    piece.color(), piece.step());

            CardTurnRules.pieceLanded(state, piece);
            Optional<QuestionLevel> questionLevel = questionLevelAt(piece);
            if (questionLevel.isPresent()) {
                askQuestion(piece, questionLevel.get());
                return;
            }

            // Extreme: the usual capture on the entry is done, then the snake or ladder moves the piece.
            Jump jump = state.board().jumpFrom(state.positionOf(piece));
            if (jump != null) {
                nextMove = JumpRules.follow(state, piece, jump).orElse(null);
                continue;
            }

            if (landing == null
                    || landing.type() != CellType.SURPRISE) {

                break;
            }

            SurpriseType type = surpriseSelector.draw(state.difficulty());

            Player landingOwner = state.players().get(piece.ownerIndex());

            // Capture the penalty while the original roll and turn still exist.
            // A chained surprise on an opponent's piece cannot consume the active player's bonus.
            DiceRoll activeRoll = state.lastRoll();
            boolean cancelsExtraRoll = type == SurpriseType.LOSE_NEXT_TURN
                    && state.turnState().cancelsExtraRoll(
                            landingOwner == state.currentPlayer(),
                            activeRoll != null && activeRoll.isSix());
            SurpriseEvent event = new SurpriseEvent(
                    landingOwner.index(),
                    piece.id(),
                    type,
                    cancelsExtraRoll);

            state.log(
                    "הפתעה: " + event.displayName());

            pendingNotifications.add(() -> {
                for (GameListener listener
                        : List.copyOf(listeners)) {

                    listener.onSurpriseDrawn(event);
                }
            });

            // Strategy: select the effect through the common interface.
            SurpriseStrategy strategy =
                    surpriseStrategies.forType(type);

            SurpriseResolution resolution =
                    Objects.requireNonNull(
                            strategy.apply(state, piece.id()),
                            "strategy result");

            nextMove = resolution.movement()
                    .orElse(null);

            if (resolution.coins() != 0) {
                shop.applySurpriseCoins(state, landingOwner.index(), resolution.coins());
            }

            if (resolution.requiresOpponentSelection()) {
                offerOpponentMoves(landingOwner);
            }

            if (state.phase()
                    == GameState.Phase.WAITING_FOR_SURPRISE_CHOICE) {

                flushNotifications();
                return;
            }
        }

        if (askMandatoryQuestion()) return;

        endTurnAfterMove(
                activePlayer,
                activePlayer.isFinished());

        flushNotifications();
    }

    /** FR-33: the level of the question on the square where the piece landed, if there is one. */
    private Optional<QuestionLevel> questionLevelAt(Piece piece) {
        Position destination = state.positionOf(piece);
        if (questionService == null || destination == null || state.isFinished(piece)) return Optional.empty();
        return Objects.requireNonNull(questionLevelResolver.apply(destination), "question resolver result");
    }

    /**
     * FR-33–FR-35: open one question, remember its piece, pause the current turn and announce it.
     * Extreme: any question in the chain settles a mandatory question, before the answer moves the piece.
     */
    private void askQuestion(Piece piece, QuestionLevel level) {
        state.cardTurn().takePieceDueQuestion();
        Question question = questionService.startQuestion(level);
        state.beginQuestion(question, piece.id());
        state.log("שאלה ברמה " + question.level() + " עבור " + state.players().get(piece.ownerIndex()).name());
        pendingNotifications.add(() -> {
            for (GameListener listener : List.copyOf(listeners)) {
                listener.onQuestionRequested(question, piece.id());
            }
        });
        flushNotifications();
    }

    /**
     * Extreme, the mandatory question card: the chain of landings ended without a question, so a medium
     * one is asked on the last square. It is dropped if the piece went back to the castle or finished.
     * Returns true if the turn waits for the answer.
     */
    private boolean askMandatoryQuestion() {
        OptionalInt due = state.cardTurn().takePieceDueQuestion();
        if (due.isEmpty() || questionService == null) return false;
        Piece piece = state.piece(due.getAsInt());
        if (piece.isInCastle() || state.isFinished(piece)) {
            state.log(state.currentPlayer().name() + ": שאלת החובה בוטלה");
            return false;
        }
        askQuestion(piece, QuestionLevel.MEDIUM);
        return true;
    }

    /** FR-36/FR-37: validate an answer, publish the result and immediately apply its movement. */
    public Optional<QuestionService.AnswerResult> submitQuestionAnswer(int selectedIndex) {
        return submitQuestionAnswerWithMovement(selectedIndex).map(QuestionEffect::answer);
    }

    /** Result of one answer and its own movement, before any chained effects. */
    public record QuestionEffect(QuestionService.AnswerResult answer, int signedSteps) { }

    /** FR-36/FR-37: submit an answer and report the actual movement for the View. */
    public Optional<QuestionEffect> submitQuestionAnswerWithMovement(int selectedIndex) {
        if (state.phase() != GameState.Phase.WAITING_FOR_QUESTION_ANSWER || questionService == null) {
            rejectAction("אין שאלה שממתינה לתשובה.");
            return Optional.empty();
        }
        final QuestionService.AnswerResult answer;
        try {
            answer = questionService.submitAnswer(selectedIndex);
        } catch (IllegalArgumentException error) {
            rejectAction("בחר אחת מארבע אפשרויות התשובה.");
            return Optional.empty();
        }
        int pieceId = state.questionPieceId().orElseThrow();
        state.recordQuestionAnswer(answer);
        shop.resolveAnswer(state, state.piece(pieceId).ownerIndex(), answer.level(), answer.correct());
        state.setFeedbackMessage(answer.correct() ? "תשובה נכונה!" : "תשובה שגויה.");
        state.log(answer.correct() ? "תשובה נכונה!" : "תשובה שגויה.");
        for (GameListener listener : List.copyOf(listeners)) listener.onQuestionAnswered(answer, pieceId);
        int signedSteps = applyQuestionEffect();
        return Optional.of(new QuestionEffect(answer, signedSteps));
    }

    /** FR-37: apply forward or backward movement with the usual blocking and capture rules. */
    private int applyQuestionEffect() {
        QuestionService.AnswerResult answer = state.pendingQuestionResult().orElseThrow();
        Piece piece = state.piece(state.questionPieceId().orElseThrow());
        Player player = state.currentPlayer();
        int currentStep = piece.step();
        int requestedStep = currentStep + questionMovementRules.signedSteps(answer);
        int finish = state.board().finishStep();
        // A question does not bypass the exact-finish rule or move backwards into the castle.
        int targetStep = requestedStep > finish ? currentStep : Math.max(0, requestedStep);
        int reachableStep;
        if (targetStep < currentStep) {
            // Extreme: shorten forced backward movement if the destination is shielded.
            // Original difficulty levels retain their existing movement rules.
            reachableStep = MoveValidator.furthestLegalBackwardLanding(state, piece, targetStep);
        } else {
            reachableStep = MoveValidator.furthestReachable(state, piece, targetStep);
        }
        state.clearQuestion(); // Unblock a subsequent question triggered by the destination.
        // Extreme: a shield prevents any landing that would capture a protected opponent.
        // If no legal movement remains, finish the event without triggering another landing.
        if (reachableStep == currentStep
                || InteractionRules.shieldForbidsLanding(state, piece, reachableStep)) {
            state.log("השאלה הסתיימה ללא שינוי במיקום הכלי.");
            endTurnAfterMove(player, player.isFinished());
            flushNotifications();
            return 0;
        }
        Move effectMove = new Move(piece.id(), currentStep, reachableStep,
                false, reachableStep != targetStep);
        state.log((reachableStep > currentStep ? "התקדמות " : "חזרה ")
                + Math.abs(reachableStep - currentStep) + " צעדים בעקבות השאלה.");
        // Extreme: a shortened move triggers all effects of its actual landing square.
        apply(effectMove);
        return reachableStep - currentStep;
    }

    /** Offer movable opponent pawns; roll only after a valid selection. */
    private void offerOpponentMoves(Player landingOwner) {
        List<Move> options = new ArrayList<>();
        for (Piece candidate : state.pieces()) {
            if (candidate.ownerIndex() == landingOwner.index()) {
                continue;
            }
            if (state.players().get(candidate.ownerIndex()).isFinished()) {
                continue;
            }
            // Extreme: check all possible backward distances because a shield
            // prevents landing on its square but does not block passage.
            // Original difficulty levels retain the existing one-step eligibility check.
            int maxSteps = state.difficulty().hasCards() ? 3 : 1;
            for (int steps = 1; steps <= maxSteps; steps++) {
                Optional<Move> possibleMove = SurpriseMovement.backward(state, candidate.id(), steps);
                if (possibleMove.isPresent()) {
                    // Offer each eligible opponent piece only once.
                    options.add(possibleMove.get());
                    break;
                }
            }
        }
        if (options.isEmpty()) {
            state.log("ההפתעה בוטלה: אין כלי יריב שניתן להזיז.");
            return;
        }
        state.setLegalMoves(options);
        state.setPhase(GameState.Phase.WAITING_FOR_SURPRISE_CHOICE);
        state.setFeedbackMessage(landingOwner.name() + ": בחר כלי יריב מסומן להזזה לאחור.");
    }

    /** Publish movement events before the following surprise notification. */
    private void publishMovement(
            Move move, MovementOutcome outcome) {

        for (GameListener listener
                : List.copyOf(listeners)) {

            listener.onPieceMoved(move);
        }

        if (outcome.interaction().hasVisualEffect()) {
            for (GameListener listener
                    : List.copyOf(listeners)) {

                listener.onPieceInteraction(
                        outcome.interaction());
            }
        }

        if (outcome.playerFinish() != null) {
            for (GameListener listener
                    : List.copyOf(listeners)) {

                listener.onPlayerFinished(
                        outcome.playerFinish());
            }
        }
    }

    /** Refresh observers after reaching a stable state or awaiting a choice. */
    private void flushNotifications() {
        List<Runnable> notifications =
                List.copyOf(pendingNotifications);

        pendingNotifications.clear();

        for (Runnable notification : notifications) {
            notification.run();
        }

        notifyChanged();

        if (state.phase()
                == GameState.Phase.GAME_OVER) {

            for (GameListener listener
                    : List.copyOf(listeners)) {

                listener.onGameOver(state.result());
            }
        }
    }

    /**
     * Commit an already validated movement.
     * Turn completion and event publication are handled separately.
     */
    private MovementOutcome commitMovement(Move move) {
        Piece piece = state.piece(move.pieceId());

        Player owner = state.players()
                .get(piece.ownerIndex());

        Position from = state.positionOf(piece);

        Position to = state.board().positionOf(
                piece.color(), move.toStep());

        Map<Position, Set<Integer>> before =
                snapshotBlocks(from, to);

        state.eventIds().startLanding();
        piece.moveTo(move.toStep());
        state.setLegalMoves(List.of());

        PieceInteractionEvent.Capture capture = null;

        Optional<Piece> captured =
                InteractionRules.capturableOpponent(
                        state, piece);

        if (captured.isPresent()) {
            Piece victim = captured.get();

            capture = new PieceInteractionEvent.Capture(
                    victim.id(), to);

            victim.returnToCastle();
            shop.rewardCapture(state, owner.index());

            state.log(
                    owner.name() + " אכל כלי של "
                            + state.players()
                                    .get(victim.ownerIndex())
                                    .name()
                            + "!");

        }

        Position protection =
                InteractionRules
                        .sharesProtectedSquareWithOpponent(
                                state, piece)
                        ? to
                        : null;

        Position blockedBy = null;

        if (move.partial()) {
            int direction = Integer.compare(
                    move.toStep(), move.fromStep());

            blockedBy = state.board().positionOf(
                    piece.color(),
                    move.toStep() + direction);
        }

        PieceInteractionEvent interaction =
                new PieceInteractionEvent(
                        capture,
                        protection,
                        blockedBy,
                        changesToBlocks(before));

        if (state.isFinished(piece)) {
            shop.rewardFinish(state, piece.id());
            state.log(
                    owner.name() + " הכניס כלי לבית הסיום!");
        }

        PlayerFinishEvent playerFinish =
                rankIfAllPiecesHome(owner);

        return new MovementOutcome(
                interaction, playerFinish);
    }

    /** Events retained until the engine is ready to publish them. */
    private record MovementOutcome(
            PieceInteractionEvent interaction,
            PlayerFinishEvent playerFinish) {
    }

    /** FR-45: rank a player after all four pieces reach the finish. */
    private PlayerFinishEvent rankIfAllPiecesHome(
            Player player) {

        if (!RankingManager.rankIfAllPiecesHome(
                state, player)) {

            return null;
        }

        state.log(
                "מקום " + player.rank()
                        + ": " + player.name());

        return new PlayerFinishEvent(
                player.index(),
                player.name(),
                player.color(),
                player.rank());
    }

    /** Complete the turn only after all landing effects have been resolved. */
    private boolean endTurnAfterMove(
            Player player, boolean justFinished) {

        if (justFinished
                && RankingManager.isGameOver(state)) {

            endGame();
            return true;
        }

        switch (TurnManager.afterMove(
                state, player, state.lastRoll())) {

            case SPECIAL_ROLL -> {
                state.setLastRoll(null);

                state.setPhase(
                        GameState.Phase.WAITING_FOR_ROLL);

                state.log(
                        "הטלה מיוחדת ל" + player.name()
                                + (state.diceLocked() ? ": קוביית צעדים בלבד, הקוביות נעולות"
                                        : ": קובייה רגילה + UltraBoost!"));
            }

            case ROLL_AGAIN -> {
                state.setLastRoll(null);

                state.setPhase(
                        GameState.Phase.WAITING_FOR_ROLL);

                state.log(
                        "תור נוסף ל" + player.name() + "!");
            }

            case PASS_TURN -> passTurn();
        }

        return false;
    }

    /** Snapshot Double Block owners at the affected squares. */
    private Map<Position, Set<Integer>> snapshotBlocks(
            Position from, Position to) {

        Map<Position, Set<Integer>> snapshot =
                new LinkedHashMap<>();

        if (from != null) {
            snapshot.put(
                    from,
                    InteractionRules.blockOwners(
                            state, from));
        }

        if (to != null) {
            snapshot.put(
                    to,
                    InteractionRules.blockOwners(
                            state, to));
        }

        return snapshot;
    }

    /** Compare block owners before and after a movement. */
    private List<PieceInteractionEvent.BlockChange>
            changesToBlocks(
                    Map<Position, Set<Integer>> before) {

        List<PieceInteractionEvent.BlockChange> changes =
                new ArrayList<>();

        for (Map.Entry<Position, Set<Integer>> entry
                : before.entrySet()) {

            Position square = entry.getKey();

            Set<Integer> oldOwners =
                    entry.getValue();

            Set<Integer> newOwners =
                    InteractionRules.blockOwners(
                            state, square);

            for (Integer owner : oldOwners) {
                if (!newOwners.contains(owner)) {
                    changes.add(
                            new PieceInteractionEvent.BlockChange(
                                    owner,
                                    square,
                                    false));
                }
            }

            for (Integer owner : newOwners) {
                if (!oldOwners.contains(owner)) {
                    changes.add(
                            new PieceInteractionEvent.BlockChange(
                                    owner,
                                    square,
                                    true));
                }
            }
        }

        return List.copyOf(changes);
    }

    /** FR-47 and FR-48: stop the clock, rank remaining players and lock the game. */
    private void endGame() {
        gameClock.stop();

        RankingManager.rankRemainingPlayers(state);

        GameResult result = new GameResult(
                state.difficulty(),
                RankingManager.standings(state),
                gameClock.elapsedSeconds(),
                gameClock.endedAt());

        state.setResult(result);
        state.setLegalMoves(List.of());
        state.setLastRoll(null);
        state.setPhase(GameState.Phase.GAME_OVER);
        state.log("המשחק הסתיים!");
    }

    /** Advance to the next eligible player. */
    private void passTurn() {
        TurnManager.passTurn(state);
    }

    /** Notify observers of the current authoritative state. */
    private void notifyChanged() {
        for (GameListener listener
                : List.copyOf(listeners)) {

            listener.onStateChanged(state);
        }
    }
}