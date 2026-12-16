package Model;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Offline distribution barrier only. Anyone with the application can recover this key.
 * Never use this key for the database, credentials or administrator setup. */
final class QuestionSeedCipher {
    private static final int MAGIC = 0x4B514201; // KQB, format version 1
    private static final int IV_SIZE = 12;
    private static final int TAG_BITS = 128;
    private static final SecretKeySpec KEY = new SecretKeySpec(
            java.util.HexFormat.of().parseHex("4791a9d3aa21b526b2a66f8b79c774a389686f9d0e3c6e8b302606c888b3b5bd"), "AES");

    private QuestionSeedCipher() {}

    static byte[] load() throws IOException {
        try (var input = QuestionSeedCipher.class.getResourceAsStream("/questions.enc")) {
            if (input == null) throw new IOException("Missing /questions.enc");
            return decrypt(input.readAllBytes());
        }
    }

    static byte[] decrypt(byte[] encoded) throws IOException {
        try {
            ByteBuffer data = ByteBuffer.wrap(Base64.getDecoder().decode(new String(encoded, java.nio.charset.StandardCharsets.US_ASCII).strip()));
            if (data.remaining() <= 4 + IV_SIZE + TAG_BITS / 8 || data.getInt() != MAGIC)
                throw new IOException("Invalid question bank format");
            byte[] iv = new byte[IV_SIZE];
            data.get(iv);
            return transform(Cipher.DECRYPT_MODE, iv, data.array(), data.position());
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IOException("Invalid or damaged question bank", e);
        }
    }

    static byte[] encrypt(byte[] json) throws GeneralSecurityException {
        byte[] iv = new byte[IV_SIZE];
        new SecureRandom().nextBytes(iv);
        byte[] sealed = transform(Cipher.ENCRYPT_MODE, iv, json, 0);
        return Base64.getEncoder().encode(ByteBuffer.allocate(4 + IV_SIZE + sealed.length)
                .putInt(MAGIC).put(iv).put(sealed).array());
    }

    private static byte[] transform(int mode, byte[] iv, byte[] data, int offset)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, KEY, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(ByteBuffer.allocate(4).putInt(MAGIC).array());
        return cipher.doFinal(data, offset, data.length - offset);
    }
}
