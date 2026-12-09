package Model;

import java.util.List;
import java.util.Objects;

/**
 * Administrative question input.
 * Never pass its answer key to the player View.
 */
public record QuestionDraft(
        String topic,
        String text,
        List<String> options,
        QuestionLevel level,
        int correctIndex) {

    public QuestionDraft {
        Objects.requireNonNull(options, "options");

        List<String> normalized = options.stream()
                .map(option ->
                        Objects.requireNonNull(option, "option").strip())
                .toList();

        // Reuse the existing question validation.
        // This temporary id is not persisted.
        Question validated = new Question(
                1, topic, text, normalized, level);

        topic = validated.topic();
        text = validated.text();
        options = validated.options();
        level = validated.level();

        if (topic.length() > 255) {
            throw new IllegalArgumentException(
                    "Question topic must not exceed 255 characters");
        }

        if (correctIndex < 0 || correctIndex > 3) {
            throw new IllegalArgumentException(
                    "Correct answer index must be between 0 and 3");
        }
    }
}