package Model;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

/** Authenticated encryption of seed answer indexes; the key is never bundled in the JAR. */
public final class QuestionSeedCipher {
    public static final String FORMAT = "AES-256-GCM-v1";
    public static final String KEY_FILE_NAME = "koala-seed.key";
    public static final String KEY_FILE_PROPERTY = "koala.seedKeyFile";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private QuestionSeedCipher() { }

    public static final class MissingSeedKeyException extends IOException {
        private static final long serialVersionUID = 1L;
        MissingSeedKeyException() { super("Missing question seed key: " + KEY_FILE_NAME); }
    }

    static String encryptAnswer(Question question, int correctIndex, byte[] key) throws IOException {
        if (correctIndex < 0 || correctIndex > 3) throw new IllegalArgumentException("Answer index must be 0..3");
        validateKey(key);
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        byte[] plain = {(byte) correctIndex};
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce, question);
            byte[] encrypted = cipher.doFinal(plain);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array());
        } catch (GeneralSecurityException error) {
            throw new IOException("Cannot encrypt a question seed answer", error);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    static int decryptAnswer(Question question, String encoded, byte[] key) throws IOException {
        validateKey(key);
        if (encoded == null || encoded.length() != 40) throw new IOException("Invalid encrypted answer format");
        final byte[] packed;
        try {
            packed = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Invalid encrypted answer encoding", malformed);
        }
        if (packed.length != 29 || !Base64.getEncoder().encodeToString(packed).equals(encoded)) {
            throw new IOException("Invalid encrypted answer length or encoding");
        }
        byte[] nonce = Arrays.copyOf(packed, NONCE_BYTES);
        try {
            byte[] plain = cipher(Cipher.DECRYPT_MODE, key, nonce, question)
                    .doFinal(packed, NONCE_BYTES, packed.length - NONCE_BYTES);
            try {
                if (plain.length != 1 || plain[0] < 0 || plain[0] > 3) {
                    throw new IOException("Invalid decrypted answer index");
                }
                return plain[0];
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
        } catch (GeneralSecurityException error) {
            throw new IOException("Question seed answer authentication failed for id " + question.id(), error);
        }
    }

    private static Cipher cipher(int mode, byte[] key, byte[] nonce, Question question)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(questionMetadata(Objects.requireNonNull(question, "question")));
        return cipher;
    }

    private static byte[] questionMetadata(Question question) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(bytes)) {
            writeString(data, FORMAT);
            data.writeInt(question.id());
            writeString(data, question.topic());
            writeString(data, question.text());
            writeString(data, question.level().name());
            for (String option : question.options()) writeString(data, option);
        }
        return bytes.toByteArray();
    }

    private static void writeString(DataOutputStream data, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        data.writeInt(bytes.length);
        data.write(bytes);
    }

    private static void validateKey(byte[] key) {
        if (key == null || key.length != 32) throw new IllegalArgumentException("Seed key must contain 32 bytes");
    }

    static byte[] loadConfiguredKey() throws IOException {
        return readKey(configuredKeyPath());
    }

    static byte[] readKey(Path file) throws IOException {
        char[] encoded;
        try {
            encoded = DatabaseKeyStore.loadExisting(file);
        } catch (NoSuchFileException missing) {
            throw new MissingSeedKeyException();
        }
        try {
            byte[] key = Base64.getDecoder().decode(new String(encoded));
            validateKey(key);
            return key;
        } finally {
            Arrays.fill(encoded, '\0');
        }
    }

    static Path configuredKeyPath() throws IOException {
        String configured = System.getProperty(KEY_FILE_PROPERTY);
        if (configured != null && !configured.isBlank()) return Path.of(configured).toAbsolutePath().normalize();
        try {
            var source = QuestionSeedCipher.class.getProtectionDomain().getCodeSource();
            if (source != null && "file".equals(source.getLocation().getProtocol())) {
                return keyPathFor(Path.of(source.getLocation().toURI()), Path.of(""));
            }
        } catch (java.net.URISyntaxException error) {
            throw new IOException("Cannot locate the question seed key", error);
        }
        // Supports executable JAR launchers whose application CodeSource uses a custom URL.
        String classPath = System.getProperty("java.class.path", "");
        if (!classPath.contains(java.io.File.pathSeparator)) {
            Path executable = Path.of(classPath).toAbsolutePath().normalize();
            if (Files.isRegularFile(executable) && executable.toString().endsWith(".jar")) {
                return executable.getParent().resolve(KEY_FILE_NAME);
            }
        }
        return Path.of("local-config", KEY_FILE_NAME).toAbsolutePath().normalize();
    }

    static Path keyPathFor(Path codeLocation, Path workingDirectory) {
        Path code = codeLocation.toAbsolutePath().normalize();
        if (Files.isRegularFile(code) && code.toString().endsWith(".jar")) {
            return code.getParent().resolve(KEY_FILE_NAME);
        }
        return workingDirectory.toAbsolutePath().normalize().resolve("local-config").resolve(KEY_FILE_NAME);
    }
}
