package Model;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

/** Developer-only entry point. Run from the Eclipse project root after editing the bank. */
public final class QuestionSeedTool {
    private QuestionSeedTool() {}

    public static void main(String[] args) throws Exception {
        byte[] source = Files.readString(Path.of("authoring", "questions.json")).replace("\r\n", "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        QuestionRepository.read(source, new Random(42));
        byte[] encoded = QuestionSeedCipher.encrypt(source);
        if (!Arrays.equals(source, QuestionSeedCipher.decrypt(encoded)))
            throw new IllegalStateException("Bank verification failed");
        Files.write(Path.of("src", "questions.enc"), encoded);
        System.out.println("Created src/questions.enc. Refresh the project in Eclipse.");
    }
}
