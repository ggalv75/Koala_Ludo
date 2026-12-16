package Model;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class QuestionSeedCipherTest {
    @Test void bundledBankMatchesAuthoringSource() throws IOException {
        assertArrayEquals(Files.readString(Path.of("authoring", "questions.json")).replace("\r\n", "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                QuestionSeedCipher.load(), "Run Model.QuestionSeedTool, then refresh");
    }

    @Test void noPlaintextResource() {
        assertNull(QuestionRepository.class.getResource("/questions.json"));
    }

    @Test void newNonceKeepsOriginalFingerprint() throws Exception {
        byte[] json = QuestionSeedCipher.load();
        byte[] first = QuestionSeedCipher.encrypt(json);
        byte[] second = QuestionSeedCipher.encrypt(json);
        assertFalse(Arrays.equals(first, second));
        assertEquals(ApplicationData.seedFingerprint(json),
                ApplicationData.seedFingerprint(QuestionSeedCipher.decrypt(second)));
    }

    @Test void rejectsTamperingAndTruncation() throws Exception {
        byte[] raw = Base64.getDecoder().decode(QuestionSeedCipher.encrypt(QuestionSeedCipher.load()));
        raw[raw.length - 1] ^= 1;
        assertThrows(IOException.class, () -> QuestionSeedCipher.decrypt(Base64.getEncoder().encode(raw)));
        assertThrows(IOException.class, () -> QuestionSeedCipher.decrypt(new byte[0]));
    }
}
