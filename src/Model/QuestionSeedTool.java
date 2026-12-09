package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

/** Developer utility for preparing a release bank; never used by normal application startup. */
public final class QuestionSeedTool {
    private QuestionSeedTool() { }

    /** Usage: encrypt|decrypt input.json output.json external-key-file. */
    public static void main(String[] args) throws Exception {
        if (args.length != 4 || !(args[0].equals("encrypt") || args[0].equals("decrypt"))) {
            throw new IllegalArgumentException("Usage: encrypt|decrypt input.json output.json key-file");
        }
        boolean encrypt = args[0].equals("encrypt");
        Path input = Path.of(args[1]).toAbsolutePath().normalize();
        Path output = Path.of(args[2]).toAbsolutePath().normalize();
        Path keyFile = Path.of(args[3]).toAbsolutePath().normalize();
        if (input.equals(output) || output.equals(keyFile) || input.equals(keyFile)) {
            throw new IllegalArgumentException("Input, output and key must use different files");
        }
        Path privateDirectory = Path.of("local-config").toAbsolutePath().normalize();
        if (!encrypt && !output.startsWith(privateDirectory)) {
            throw new IllegalArgumentException("Decrypted development banks must be saved under local-config");
        }
        byte[] key;
        if (encrypt) {
            char[] encoded = DatabaseKeyStore.loadOrCreateSeedKey(keyFile);
            Arrays.fill(encoded, '\0');
        }
        key = QuestionSeedCipher.readKey(keyFile);
        String previous = System.getProperty(QuestionSeedCipher.KEY_FILE_PROPERTY);
        try {
            System.setProperty(QuestionSeedCipher.KEY_FILE_PROPERTY, keyFile.toString());
            QuestionRepository bank = QuestionRepository.fromFile(input, new Random(0));
            StringBuilder json = new StringBuilder("{\n");
            if (encrypt) json.append("  \"answerFormat\": ").append(quote(QuestionSeedCipher.FORMAT)).append(",\n");
            json.append("  \"questions\": [\n");
            int count = 0;
            for (Question question : bank.findAll()) {
                if (count++ > 0) json.append(",\n");
                json.append("    {\n      \"id\": ").append(question.id())
                        .append(",\n      \"topic\": ").append(quote(question.topic()))
                        .append(",\n      \"text\": ").append(quote(question.text()))
                        .append(",\n      \"options\": [");
                for (int i = 0; i < 4; i++) {
                    if (i > 0) json.append(", ");
                    json.append(quote(question.options().get(i)));
                }
                json.append("],\n      \"level\": ").append(quote(question.level().name()));
                int correct = correctIndex(bank, question.id());
                if (encrypt) {
                    json.append(",\n      \"encryptedAnswer\": ")
                            .append(quote(QuestionSeedCipher.encryptAnswer(question, correct, key)));
                } else {
                    json.append(",\n      \"correctOptionIndex\": ").append(correct);
                }
                json.append("\n    }");
            }
            json.append("\n  ]\n}\n");
            Files.createDirectories(output.getParent());
            Files.writeString(output, json, StandardCharsets.UTF_8);
            System.out.println((encrypt ? "Encrypted " : "Decrypted ") + bank.size() + " questions");
        } finally {
            Arrays.fill(key, (byte) 0);
            if (previous == null) System.clearProperty(QuestionSeedCipher.KEY_FILE_PROPERTY);
            else System.setProperty(QuestionSeedCipher.KEY_FILE_PROPERTY, previous);
        }
    }

    private static int correctIndex(QuestionRepository bank, int id) throws IOException {
        for (int i = 0; i < 4; i++) if (bank.isCorrect(id, i)) return i;
        throw new IOException("Question has no correct answer: " + id);
    }

    private static String quote(String text) {
        StringBuilder result = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (c < 32) result.append(String.format("\\u%04x", (int) c));
                    else result.append(c);
                }
            }
        }
        return result.append('"').toString();
    }
}
