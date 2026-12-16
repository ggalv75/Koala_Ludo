package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Verifies the bundled question bank without exposing answer keys in test sources. */
class QuestionRepositoryTest {

@Test void bundledBankMatchesSourceFile() throws IOException {
    QuestionRepository bundled = QuestionRepository.fromResources(new Random(42));
    QuestionRepository source = QuestionRepository.fromFile(java.nio.file.Path.of("authoring", "questions.json"), new Random(42));
    assertEquals(source.size(), bundled.size());
    for (Question question : source.findAll()) {
        assertTrue(bundled.findById(question.id()).isPresent());
        for (int option = 0; option < 4; option++) {
            assertEquals(source.isCorrect(question.id(), option),
                    bundled.isCorrect(question.id(), option));
        }
    }
}

/** Load the JSON question bank. */
private QuestionRepository repository() throws IOException {
    return QuestionRepository.fromResources(new Random(42));
}

/** FR-60: check minimum bank size and coverage of each level. */
@Test void loadsAtLeastThirtyQuestionsAtEveryLevel() throws IOException {
    QuestionRepository repo = repository();
    assertTrue(repo.size() >= 30, "FR-60: at least 30 questions");
    assertTrue(repo.count(QuestionLevel.EASY) >= 10);
    assertTrue(repo.count(QuestionLevel.MEDIUM) >= 10);
    assertTrue(repo.count(QuestionLevel.HARD) >= 10);
    for (Question q : repo.findAll()) {
        assertEquals(4, q.options().size());
        assertFalse(q.text().isBlank());
        assertFalse(q.topic().isBlank());
    }
}

/** FR-34: random selection is limited to the requested question level. */
@Test void randomQuestionAlwaysMatchesLevel() throws IOException {
    QuestionRepository repo = repository();
    for (QuestionLevel level : QuestionLevel.values()) {
        for (int i = 0; i < 100; i++) {
            assertEquals(level, repo.findRandom(level).orElseThrow().level());
        }
    }
}

/** FR-36: each question has one correct answer and three incorrect ones. */
@Test void exactlyOneCorrectAnswerPerQuestion() throws IOException {
    QuestionRepository repo = repository();
    for (Question q : repo.findAll()) {
        int correctCount = 0;
        for (int i = 0; i < 4; i++) {
            if (repo.isCorrect(q.id(), i)) correctCount++;
        }
        assertEquals(1, correctCount, "Question " + q.id());
    }
}

/** NFR-01: malformed answer selections must not be treated as valid. */
@Test void rejectsOutOfRangeAnswer() throws IOException {
    QuestionRepository repo = repository();
    assertThrows(IllegalArgumentException.class, () -> repo.isCorrect(1, -1));
    assertThrows(IllegalArgumentException.class, () -> repo.isCorrect(1, 4));
    assertThrows(IllegalArgumentException.class, () -> repo.isCorrect(999, 0));
}

/** The View cannot mutate options inside the repository. */
@Test void publicQuestionDataIsImmutable() throws IOException {
    Question q = repository().findById(1).orElseThrow();
    List<String> options = q.options();
    assertThrows(UnsupportedOperationException.class, () -> options.set(0, "changed"));
}

}