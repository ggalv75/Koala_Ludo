package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuestionSeedCipherTest {
    @TempDir Path directory;

    private static Question question() {
        return new Question(1, "בדיקות", "שאלת בדיקה", List.of("א", "ב", "ג", "ד"), QuestionLevel.EASY);
    }

    private static byte[] key() {
        byte[] bytes = new byte[32];
        new Random(5).nextBytes(bytes);
        return bytes;
    }

    @Test void roundTripsAllFourAnswerIndexes() throws Exception {
        for (int i = 0; i < 4; i++) {
            String encrypted = QuestionSeedCipher.encryptAnswer(question(), i, key());
            assertEquals(i, QuestionSeedCipher.decryptAnswer(question(), encrypted, key()));
        }
    }

    @Test void encryptingTheSameAnswerUsesDifferentNonces() throws Exception {
        assertNotEquals(QuestionSeedCipher.encryptAnswer(question(), 2, key()),
                QuestionSeedCipher.encryptAnswer(question(), 2, key()));
    }

    @Test void rejectsAnIncorrectKey() throws Exception {
        String encrypted = QuestionSeedCipher.encryptAnswer(question(), 2, key());
        byte[] other = key();
        other[0] ^= 1;
        assertThrows(IOException.class, () -> QuestionSeedCipher.decryptAnswer(question(), encrypted, other));
    }

    @Test void detectsModifiedCiphertext() throws Exception {
        byte[] packed = Base64.getDecoder().decode(QuestionSeedCipher.encryptAnswer(question(), 2, key()));
        packed[15] ^= 1;
        String changed = Base64.getEncoder().encodeToString(packed);
        assertThrows(IOException.class, () -> QuestionSeedCipher.decryptAnswer(question(), changed, key()));
    }

    @Test void bindsAnswerToEveryQuestionField() throws Exception {
        Question q = question();
        String encrypted = QuestionSeedCipher.encryptAnswer(q, 2, key());
        List<Question> changed = List.of(
                new Question(2, q.topic(), q.text(), q.options(), q.level()),
                new Question(1, "other", q.text(), q.options(), q.level()),
                new Question(1, q.topic(), "other", q.options(), q.level()),
                new Question(1, q.topic(), q.text(), q.options(), QuestionLevel.HARD),
                new Question(1, q.topic(), q.text(), List.of("other", "ב", "ג", "ד"), q.level()));
        for (Question modified : changed) {
            assertThrows(IOException.class, () -> QuestionSeedCipher.decryptAnswer(modified, encrypted, key()));
        }
    }

    @Test void rejectsOutOfRangeIndexesBeforeEncryption() {
        assertThrows(IllegalArgumentException.class, () -> QuestionSeedCipher.encryptAnswer(question(), -1, key()));
        assertThrows(IllegalArgumentException.class, () -> QuestionSeedCipher.encryptAnswer(question(), 4, key()));
    }

    @Test void requiresA256BitKey() {
        assertThrows(IllegalArgumentException.class,
                () -> QuestionSeedCipher.encryptAnswer(question(), 0, new byte[16]));
        assertThrows(IllegalArgumentException.class,
                () -> QuestionSeedCipher.decryptAnswer(question(), "invalid", new byte[16]));
    }

    @Test void rejectsMalformedCiphertext() {
        for (String value : List.of("", "invalid", "!".repeat(40), Base64.getEncoder().encodeToString(new byte[28]))) {
            assertThrows(IOException.class, () -> QuestionSeedCipher.decryptAnswer(question(), value, key()));
        }
    }

    @Test void aMissingSeedKeyIsNeverCreatedAtRuntime() {
        Path missing = directory.resolve("missing.key");
        assertThrows(QuestionSeedCipher.MissingSeedKeyException.class, () -> QuestionSeedCipher.readKey(missing));
        assertFalse(Files.exists(missing));
    }

    @Test void jarLaunchLooksBesideTheJarNotInTheWorkingDirectory() throws Exception {
        Path jar = Files.createFile(directory.resolve("KoalaLudo.jar"));
        assertEquals(directory.toAbsolutePath().normalize().resolve("koala-seed.key"),
                QuestionSeedCipher.keyPathFor(jar, directory.resolve("different")));
    }

    @Test void ideLaunchUsesIgnoredLocalConfigurationDirectory() {
        assertEquals(directory.toAbsolutePath().normalize().resolve("local-config/koala-seed.key"),
                QuestionSeedCipher.keyPathFor(directory.resolve("bin"), directory));
    }

    @Test void strictResourceReaderRejectsPlaintextAnswers() {
        byte[] plain = "{\"questions\":[]}".getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> QuestionRepository.fromEncryptedBytes(plain, new Random(1)));
    }

    @Test void encryptedBankRejectsAnAdditionalPlaintextAnswerField() throws Exception {
        String json = Files.readString(Path.of("src/questions.json"));
        assertTrue(json.contains("\"encryptedAnswer\""));
        String mixed = json.replaceFirst("\"encryptedAnswer\":", "\"correctOptionIndex\": 0, \"encryptedAnswer\":");
        IOException error = assertThrows(IOException.class, () -> QuestionRepository.fromEncryptedBytes(
                mixed.getBytes(StandardCharsets.UTF_8), new Random(1)));
        assertTrue(error.getMessage().contains("Plaintext answer"));
    }

    @Test void encryptedBankRejectsMetadataTampering() throws Exception {
        String json = Files.readString(Path.of("src/questions.json"));
        String changed = json.replaceFirst("\"id\": 1,", "\"id\": 9999,");
        assertNotEquals(json, changed);
        IOException error = assertThrows(IOException.class, () -> QuestionRepository.fromEncryptedBytes(
                changed.getBytes(StandardCharsets.UTF_8), new Random(1)));
        assertTrue(error.getMessage().contains("authentication failed"));
    }
}
