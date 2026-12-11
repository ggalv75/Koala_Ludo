package Model;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Administrator-only question operations, independent of Swing. */
public final class QuestionManagementService {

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

            return repository.add(
                    Objects.requireNonNull(draft, "draft"));
        }
    }

    public void updateQuestion(int id, QuestionDraft draft)
            throws SQLException {

        synchronized (authentication) {
            authentication.requireAdministrator();
            Objects.requireNonNull(draft, "draft");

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
            throw new IllegalStateException(
                    "יש להשאיר לפחות שאלה אחת בכל רמת קושי.");
        }
    }
}