package Controller;

import Model.*;
import View.*;
import View.GameSounds.SoundEffect;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javax.swing.SwingUtilities;
import java.awt.Window;
import java.util.function.Consumer;

/**
 * Routes player actions and question Observer events between the Model and
 * Swing View.
 */
public final class GameController {
	private final MainWindow window = new MainWindow();
	private final GameSounds sounds;
	private final GameHistoryRepository history;
	private final AdminAuthenticator authenticator;
	private final ApplicationData applicationData;
	private GameEngine engine;
	private GameBoardView boardView;
	private GameSetupView setupView;
	private final Consumer<Window> extremeWelcome;

	/** Controller without audio (used by tests). */
	public GameController() {
		this(GameSounds.silent());
	}

	/**
	 * Controller with the given sounds, used by tests: the history goes to a temporary file
	 * and no administrator can log in.
	 */
	public GameController(GameSounds sounds) {
		this(sounds, new GameHistoryRepository(temporaryHistoryFile()), AdminAuthenticator.denyAll());
	}

	/**
	 * Controller of the running application.
	 *
	 * @param history       where finished games are saved and read (FR-50 to FR-53)
	 * @param authenticator checks the administrator login before question management (FR-54)
	 */
	public GameController(GameSounds sounds, GameHistoryRepository history, AdminAuthenticator authenticator) {
		this(sounds, history, authenticator, null);
	}

	/** Production Controller: persistent accounts and questions share the same data context. */
	public GameController(GameSounds sounds, GameHistoryRepository history, ApplicationData applicationData) {
		this(sounds, history, Objects.requireNonNull(applicationData, "applicationData").authentication(),
				applicationData);
	}

	private GameController(GameSounds sounds, GameHistoryRepository history,
	        AdminAuthenticator authenticator, ApplicationData applicationData) {
	    this.sounds = Objects.requireNonNull(sounds);
	    this.history = Objects.requireNonNull(history);
	    this.authenticator = Objects.requireNonNull(authenticator);
	    this.applicationData = applicationData;
	    // Extreme: keep automated controller tests independent of modal dialogs.
	    this.extremeWelcome = applicationData != null
	            ? ExtremeWelcomeDialog::show
	            : owner -> {};
	}

	/** A history file in the temp folder that is deleted when the JVM exits. */
	private static Path temporaryHistoryFile() {
		Path file = Path.of(System.getProperty("java.io.tmpdir"),
				"koala-ludo-history-" + System.nanoTime() + ".csv");
		file.toFile().deleteOnExit();
		Path.of(file + ".lock").toFile().deleteOnExit(); // made by the first save (HistoryFileLock)
		return file;
	}

	/** Show the application main menu. */
	public void start() {
		showMainMenu();
	}

	/** Reset the current session and display the main menu. */
	private void showMainMenu() {
		if (applicationData != null) applicationData.authentication().logout();
		leaveCurrentGame();
		window.showScreen(new MainMenuView(this::showSetup, this::showRules, this::showHistory,
				this::openQuestionManagement, this::exitApplication, sounds));
	}

	/** FR-52, FR-53: load the saved games and show them; a read error is reported, not thrown. */
	private void showHistory() {
		List<GameHistoryEntry> entries = List.of();
		String notice;
		try {
			GameHistoryRepository.LoadResult loaded = history.loadAll();
			entries = loaded.entries();
			notice = loaded.isEmpty() ? "אין עדיין משחקים להצגה." : null;
			if (loaded.skippedRows() > 0) {
				String skipped = loaded.skippedRows() == 1 ? "שורה פגומה אחת בקובץ ההיסטוריה לא הוצגה."
						: loaded.skippedRows() + " שורות פגומות בקובץ ההיסטוריה לא הוצגו.";
				notice = notice == null ? skipped : notice + " " + skipped;
			}
		} catch (IOException | RuntimeException error) {
			notice = "לא ניתן לקרוא את קובץ ההיסטוריה.";
			Dialogs.error(window.component(), notice + "\n" + error.getMessage());
		}
		window.showScreen(new HistoryView(entries, notice, this::showMainMenu));
	}

	/**
	 * FR-54, NFR-03: the question management wizard opens only after an administrator logs in.
	 * After too many failed logins it stays blocked until the application is restarted.
	 */
	private void openQuestionManagement() {
		try {
			if (applicationData != null) {
				applicationData.authentication().logout();
				if (applicationData.administrators().needsInitialSetup()
						&& !AdminSetupDialog.show(window.component(),
								DatabaseAdminCredentialStore.MIN_PASSWORD_LENGTH,
								applicationData.setupCodeFile().toString(),
								applicationData::initializeFirstAdministrator)) {
					return;
				}
			}
			AdminLoginDialog.Outcome outcome = AdminLoginDialog.show(window.component(), authenticator);
			if (outcome == AdminLoginDialog.Outcome.LOCKED) {
				Dialogs.error(window.component(), "בוצעו " + AuthenticationService.MAX_FAILED_ATTEMPTS
						+ " ניסיונות כניסה שגויים.\nהגישה לניהול השאלות נחסמה עד להפעלה מחדש של המשחק.");
			} else if (outcome == AdminLoginDialog.Outcome.AUTHENTICATED) {
				showQuestionManagement();
			}
		} catch (SQLException | RuntimeException problem) {
			if (applicationData != null) applicationData.authentication().logout();
			Dialogs.error(window.component(), "לא ניתן לפתוח את ניהול השאלות. נסו שוב.");
		}
	}

	/** Entry point of the question management wizard, reached only after a successful login. */
	private void showQuestionManagement() {
		if (applicationData == null) {
			Dialogs.info(window.component(), "ניהול שאלות", "הכניסה אושרה. אשף ניהול השאלות ייפתח כאן.");
			return;
		}
		applicationData.authentication().requireAdministrator();
		window.showScreen(new QuestionManagementView(
				new QuestionManagementGatewayAdapter(applicationData.questionManagement()),
				this::showMainMenu));
	}

	/** Show player and difficulty configuration. */
	private void showSetup() {
		setupView = new GameSetupView(this::startGame, this::showMainMenu);
		window.showScreen(setupView);
	}

	/** Display the Easy-level rule dialog. */
	private void showRules() {
		Dialogs.rules(window.component());
	}

	/** Each Medium or Hard game receives its own immutable question bank snapshot. */
	private boolean configureQuestionBank(GameEngine newEngine, Difficulty difficulty) {
		if (difficulty == Difficulty.EASY)
			return true;
		try {
			QuestionRepository bank = applicationData == null
					? QuestionRepository.fromResources() : applicationData.loadQuestionBank();
			newEngine.configureQuestions(new QuestionService(bank));
			return true;
		} catch (IOException | SQLException | RuntimeException error) {
			Dialogs.error(window.component(), "לא ניתן לטעון את מאגר השאלות. יש לבדוק את קובצי הנתונים.");
			return false;
		}
	}

	/**
	 * FR-05: validate setup, start the engine and subscribe to game and question
	 * events.
	 */
	private void startGame(Difficulty difficulty, List<String> names, List<PlayerColor> colors) {
		if (engine != null) {
		    return;
		}
		
		Optional<String> problem = SetupValidator.validate(difficulty, names, colors);
		if (problem.isPresent()) {
			setupView.showError(problem.get());
			return;
		}
		GameEngine newEngine = new GameEngine(difficulty, names, colors);
		if (!configureQuestionBank(newEngine, difficulty))
			return;
		engine = newEngine;
		boardView = new GameBoardView(newEngine::elapsedSeconds, this::rollDice, this::selectPiece, this::confirmLeaveGame, sounds,
		        this::openCardShop, newEngine::coinsOf, newEngine::cardsOn);
		engine.addListener(boardView);
		engine.addListener(new GameListener() {
			/** Schedule the question after the movement animation has completed. */
			@Override
			public void onQuestionRequested(Question question, int pieceId) {
				scheduleQuestion(question, pieceId);
			}

			/** Save the finished game, then show the final result. */
			@Override
			public void onGameOver(GameResult result) {
				window.setCloseEnabled(false);
				saveToHistory(result);
				showResults(result);
			}
		});
		
		window.showScreen(boardView);
		boardView.onStateChanged(engine.state());
		// Extreme: display the introduction over the game board
		// before starting the game clock.
		if (difficulty.hasCards()) {
		    extremeWelcome.accept(SwingUtilities.getWindowAncestor(boardView));
		}
		// FR-48: start the game clock after the board is ready.
		engine.boardShown();
	}

	/** Wait for the move to render before opening the mandatory question dialog. */
	private void scheduleQuestion(Question question, int pieceId) {
		GameEngine expectedEngine = engine;
		GameBoardView expectedView = boardView;
		SwingUtilities.invokeLater(() -> {
			if (expectedEngine == null || expectedView == null || engine != expectedEngine || boardView != expectedView)
				return;
			expectedView.whenVisualEffectsFinish(() -> SwingUtilities.invokeLater(() -> {
				if (engine != expectedEngine || boardView != expectedView)
					return;
				GameState state = expectedEngine.state();
				if (state.phase() != GameState.Phase.WAITING_FOR_QUESTION_ANSWER || state.activeQuestion().isEmpty()
						|| state.activeQuestion().get().id() != question.id()
						|| state.questionPieceId().orElse(-1) != pieceId)
					return;
				Player owner = state.players().get(state.piece(pieceId).ownerIndex());
				int selectedIndex = QuestionDialog.showQuestion(window.component(), question, owner.name(),
						owner.color());

				runSafely(() -> expectedEngine.submitQuestionAnswerWithMovement(selectedIndex)
						.ifPresent(result -> QuestionDialog.showAnswerFeedback(window.component(),
								result.answer(), Math.abs(result.signedSteps()))));

			}));
		});
	}

	/** Ask the Model to roll while handling unexpected errors. */
	private void rollDice() {
		runSafely(() -> engine.rollDice());
	}

	/** Pass the chosen pawn to the Model for validation. */
	private void selectPiece(int pieceId) {
		runSafely(() -> engine.movePiece(pieceId));
	}
	
	/** Open the Extreme card shop for the current game. */
	private void openCardShop() {
	    GameEngine currentEngine = engine;
	    GameBoardView currentView = boardView;

	    if (currentEngine == null
	            || currentView == null
	            || !currentEngine.state().difficulty().hasCards()
	            || !currentView.canOpenShop()) {
	        return;
	    }

	    Window owner = SwingUtilities.getWindowAncestor(currentView);

	    currentView.setShopOpen(true);

	    try {
	        runSafely(() ->
	                ExtremeCardShopDialog.showDialog(
	                        owner,
	                        currentEngine::cardShop,
	                        request -> {
	                            if (engine != currentEngine
	                                    || boardView != currentView) {

	                                return new ExtremeCardShop.PurchaseResult(
	                                        false,
	                                        "המשחק הנוכחי אינו פעיל."
	                                );
	                            }

	                            return currentEngine.buyCard(request);
	                        }
	                )
	        );
	    } finally {
	        if (engine == currentEngine && boardView == currentView) {
	            currentView.setShopOpen(false);
	        }
	    }
	}

	/** Ask the player before discarding the current game. */
	private void confirmLeaveGame() {
		GameEngine current = engine;
		if (current == null || current.state().phase() == GameState.Phase.GAME_OVER)
			return;

		if (Dialogs.confirm(window.component(), "יציאה מהמשחק", "המשחק הנוכחי לא יישמר. לחזור למסך הפתיחה?",
				"כן, לצאת", "לא, להמשיך לשחק")
				&& engine == current && current.state().phase() != GameState.Phase.GAME_OVER) {
			showMainMenu();
		}
	}

	/**
	 * FR-50: append the finished game to the history file once. FR-53: if saving fails the
	 * player gets a message and the results screen still opens.
	 */
	private void saveToHistory(GameResult result) {
		try {
			history.save(result);
		} catch (IOException | RuntimeException error) {
			SwingUtilities.invokeLater(() -> Dialogs.error(window.component(),
					"לא ניתן לשמור את המשחק בהיסטוריה: " + error.getMessage()));
		}
	}

	/** FR-49: display rankings only after the final movement animation. */
	private void showResults(GameResult result) {
		if (boardView != null) {
			boardView.whenVisualEffectsFinish(() -> showResultsNow(result));
		} else {
			showResultsNow(result);
		}
	}

	/** Stop effects and open the final ranking screen. */
	private void showResultsNow(GameResult result) {
	    if (boardView != null)
	        boardView.stopClock();

	    sounds.play(SoundEffect.GAME_OVER);
	    leaveCurrentGame();
	    window.showScreen(new ResultsView(result, this::showMainMenu));
	    window.setCloseEnabled(true);
	}

	/** Dispose game views and remove their observers. */
	private void leaveCurrentGame() {
		if (boardView != null)
			boardView.stopClock();
		if (engine != null && boardView != null)
			engine.removeListener(boardView);
		engine = null;
		boardView = null;
	}

	/** Close the application window and terminate the process. */
	private void exitApplication() {
		leaveCurrentGame();
		if (applicationData != null) applicationData.close();
		sounds.shutdown();
		window.close();
		System.exit(0);
	}

	/** Report unexpected errors without crashing the application (NFR-01). */
	private void runSafely(Runnable action) {
		if (engine == null)
			return;
		try {
			action.run();
		} catch (RuntimeException error) {
			error.printStackTrace();
			Dialogs.error(window.component(), "אירעה שגיאה לא צפויה: " + error.getMessage());
		}
	}
}
