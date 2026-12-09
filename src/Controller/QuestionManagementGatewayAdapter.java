package Controller;

import Model.QuestionManagementService;
import View.QuestionDialog.QuestionManagementView;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Converts View form records to Model data without putting business rules in the View. */
public final class QuestionManagementGatewayAdapter implements QuestionManagementView.Gateway {
    private final QuestionManagementService service;

    public QuestionManagementGatewayAdapter(QuestionManagementService service) {
        this.service = Objects.requireNonNull(service, "service");
    }

    @Override
    public List<QuestionManagementView.AdminQuestion> getAllQuestions() throws SQLException {
        return service.getAllQuestions().stream().map(entry -> {
            Model.QuestionDraft draft = entry.draft();
            return new QuestionManagementView.AdminQuestion(entry.id(),
                    new QuestionManagementView.QuestionDraft(draft.topic(), draft.text(),
                            draft.options(), draft.level(), draft.correctIndex()));
        }).toList();
    }

    @Override
    public void addQuestion(QuestionManagementView.QuestionDraft draft) throws SQLException {
        service.addQuestion(toModel(draft));
    }

    @Override
    public void updateQuestion(int id, QuestionManagementView.QuestionDraft draft) throws SQLException {
        service.updateQuestion(id, toModel(draft));
    }

    @Override
    public void deleteQuestion(int id) throws SQLException {
        service.deleteQuestion(id);
    }

    private static Model.QuestionDraft toModel(QuestionManagementView.QuestionDraft draft) {
        Objects.requireNonNull(draft, "draft");
        return new Model.QuestionDraft(draft.topic(), draft.text(), draft.options(),
                draft.level(), draft.correctIndex());
    }
}
