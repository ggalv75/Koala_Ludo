package Model;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Administrator-only question operations, independent of Swing. */
public final class QuestionManagementService {

    /** Expected business-rule failures that can be reported safely by the UI. */
    public static final class RuleViolation extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        public enum Reason { DUPLICATE_ANSWERS, LAST_QUESTION_AT_LEVEL }

        private final Reason reason;

        public RuleViolation(Reason reason) {
            super(switch (Objects.requireNonNull(reason, "reason")) {
                case DUPLICATE_ANSWERS -> "כל ארבע התשובות חייבות להיות שונות זו מזו.";
                case LAST_QUESTION_AT_LEVEL -> "יש להשאיר לפחות שאלה אחת בכל רמת קושי.";
            });
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }

    private final AuthenticationService authentication;
    private final DatabaseQuestionRepository repository;

    public QuestionManagementService(
            AuthenticationService authentication,
            DatabaseQuestionRepository repository) {

        this.authentication = Objects.requireNonNull(
                authentication, "authentication");

        this.repository = Objects.requireNonNull(
                repository, "repository");
    }

    /**
     * Correct-answer information is returned only
     * to an authenticated administrator.
     */
    public List<DatabaseQuestionRepository.Entry> getAllQuestions()
            throws SQLException {

        synchronized (authentication) {
            authentication.requireAdministrator();
            return repository.findAll();
        }
    }

    public Optional<DatabaseQuestionRepository.Entry> findById(int id)
            throws SQLException {

        synchronized (authentication) {
            authentication.requireAdministrator();
            return repository.findById(id);
        }
    }

    public DatabaseQuestionRepository.Entry addQuestion(
            QuestionDraft draft) throws SQLException {

        synchronized (authentication) {
            authentication.requireAdministrator();

            Objects.requireNonNull(draft, "draft");
            requireDistinctAnswers(draft);
            return repository.add(draft);
        }
    }

    public void updateQuestion(int id, QuestionDraft draft)
            throws SQLException {

        synchronized (authentication) {
            authentication.requireAdministrator();
            Objects.requireNonNull(draft, "draft");
            requireDistinctAnswers(draft);

            var existing = repository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Unknown question: " + id));

            if (existing.draft().level() != draft.level()) {
                requireAnotherQuestionAtLevel(
                        existing.draft().level());
            }

            repository.update(id, draft);
        }
    }

    public void deleteQuestion(int id) throws SQLException {
        synchronized (authentication) {
            authentication.requireAdministrator();

            var existing = repository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Unknown question: " + id));

            requireAnotherQuestionAtLevel(
                    existing.draft().level());

            repository.delete(id);
        }
    }

    /** Reject duplicate options on write only; existing records remain readable for correction. */
    private static void requireDistinctAnswers(QuestionDraft draft) {
        // QuestionDraft already strips surrounding whitespace from each option.
        if (new HashSet<>(draft.options()).size() != draft.options().size()) {
            throw new RuleViolation(RuleViolation.Reason.DUPLICATE_ANSWERS);
        }
    }

    /**
     * Prevent a management operation from making
     * a question difficulty unavailable.
     */
    private void requireAnotherQuestionAtLevel(
            QuestionLevel level) throws SQLException {

        long count = repository.findAll().stream()
                .filter(entry -> entry.draft().level() == level)
                .count();

        if (count <= 1) {
            throw new RuleViolation(RuleViolation.Reason.LAST_QUESTION_AT_LEVEL);
        }
    }
}