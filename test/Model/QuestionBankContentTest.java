package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Content regression tests for the bundled Iteration 2 question bank (FR-34–FR-36). */
class QuestionBankContentTest {
    private static final List<String> COPY_ARTIFACTS = List.of(
            "חלק ב׳", "חלק ג׳", "התרשים המקורי", "שאלות 11–20 |", "שאלות 21–30 |", "\\n", "\\t");

    /** Reject imported section headings and literal formatting escapes in displayed content. */
    @Test void questionTextAndOptionsContainNoCopyArtifacts() throws IOException {
        QuestionRepository repository = QuestionRepository.fromResources(new Random(1));
        for (Question question : repository.findAll()) {
            assertClean(question.text(), question.id());
            for (String option : question.options()) assertClean(option, question.id());
        }
    }

    /** Every question has four distinct, nonblank choices and unique wording. */
    @Test void questionsAndChoicesAreDistinct() throws IOException {
        QuestionRepository repository = QuestionRepository.fromResources(new Random(1));
        HashSet<String> prompts = new HashSet<>();
        for (Question question : repository.findAll()) {
            assertTrue(prompts.add(question.text().strip()), "Duplicate question: " + question.id());
            assertEquals(4, question.options().size());
            assertEquals(4, new HashSet<>(question.options()).size(), "Duplicate choice: " + question.id());
            for (String option : question.options()) assertFalse(option.isBlank());
        }
    }

    /** Verify the two corrected distractor/answer texts and the preserved answer keys. */
    @Test void factoryAndTemplateMethodQuestionsHaveCleanAnswers() throws IOException {
        QuestionRepository repository = QuestionRepository.fromResources(new Random(1));
        Question factory = repository.findById(10).orElseThrow();
        Question template = repository.findById(20).orElseThrow();
        assertEquals("להגדיר אלגוריתם קבוע שבו תתי־מחלקות מממשות חלק מהשלבים.", factory.options().get(3));
        assertEquals("מחלקת האב מגדירה את שלד האלגוריתם, ותתי־המחלקות מממשות או משנות שלבים מסוימים בו.", template.options().get(3));
        assertTrue(repository.isCorrect(10, 0));
        assertFalse(repository.isCorrect(10, 3));
        assertTrue(repository.isCorrect(20, 3));
    }

    /** Report a copy artifact with the question ID so it can be located immediately. */
    private static void assertClean(String text, int id) {
        for (String artifact : COPY_ARTIFACTS)
            assertFalse(text.contains(artifact), "Question " + id + " contains: " + artifact);
    }
}
