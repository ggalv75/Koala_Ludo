package Model;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Creates and verifies salted password hashes.
 * Passwords themselves are never included in the stored representation.
 */
public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String FORMAT = "pbkdf2-sha256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final int MAX_PASSWORD_LENGTH = 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    /**
     * Returns a versioned representation containing the algorithm, iteration
     * count, salt and derived hash. The caller remains responsible for clearing
     * the original password array.
     */
    public static String hash(char[] password) {
        Objects.requireNonNull(password, "password");

        if (!validLength(password)) {
            throw new IllegalArgumentException(
                    "Password length must be between 1 and "
                            + MAX_PASSWORD_LENGTH + " characters");
        }

        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);

        byte[] derived = derive(password, salt);

        try {
            Base64.Encoder encoder = Base64.getEncoder();

            return FORMAT + "$" + ITERATIONS + "$"
                    + encoder.encodeToString(salt) + "$"
                    + encoder.encodeToString(derived);
        } finally {
            Arrays.fill(derived, (byte) 0);
        }
    }

    /**
     * Verifies a candidate against a stored representation.
     * Missing, unsupported or malformed representations are rejected.
     */
    public static boolean verify(char[] password, String storedHash) {
        if (password == null || !validLength(password)
                || storedHash == null || storedHash.length() > 200) {
            return false;
        }

        String[] parts = storedHash.split("\\$", -1);

        if (parts.length != 4
                || !FORMAT.equals(parts[0])
                || !Integer.toString(ITERATIONS).equals(parts[1])) {
            return false;
        }

        byte[] salt;
        byte[] expected;

        try {
            Base64.Decoder decoder = Base64.getDecoder();
            salt = decoder.decode(parts[2]);
            expected = decoder.decode(parts[3]);
        } catch (IllegalArgumentException malformedEncoding) {
            return false;
        }

        try {
            if (salt.length != SALT_BYTES
                    || expected.length != HASH_BYTES) {
                return false;
            }

            byte[] actual = derive(password, salt);

            try {
                return MessageDigest.isEqual(expected, actual);
            } finally {
                Arrays.fill(actual, (byte) 0);
            }
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static boolean validLength(char[] password) {
        return password.length > 0
                && password.length <= MAX_PASSWORD_LENGTH;
    }

    private static byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec specification = new PBEKeySpec(
                password, salt, ITERATIONS, HASH_BYTES * 8);

        try {
            return SecretKeyFactory.getInstance(ALGORITHM)
                    .generateSecret(specification)
                    .getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException(
                    "Password hashing is unavailable", error);
        } finally {
            specification.clearPassword();
        }
    }
}