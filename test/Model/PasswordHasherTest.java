package Model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Tests password hashing independently of the UI and database. */
class PasswordHasherTest {

    private static String storedHash;

    @BeforeAll
    static void prepareStoredHash() {
        storedHash = PasswordHasher.hash(
                "Koala-Test-Password-27!".toCharArray());
    }

    @Test
    void acceptsMatchingPassword() {
        assertTrue(PasswordHasher.verify(
                "Koala-Test-Password-27!".toCharArray(),
                storedHash));
    }

    @Test
    void rejectsWrongPassword() {
        assertFalse(PasswordHasher.verify(
                "Wrong-Password".toCharArray(),
                storedHash));
    }

    @Test
    void passwordComparisonIsCaseSensitive() {
        assertFalse(PasswordHasher.verify(
                "koala-Test-Password-27!".toCharArray(),
                storedHash));
    }

    @Test
    void createsDifferentHashesForTheSamePassword() {
        String anotherHash = PasswordHasher.hash(
                "Koala-Test-Password-27!".toCharArray());

        assertNotEquals(storedHash, anotherHash);
        assertTrue(PasswordHasher.verify(
                "Koala-Test-Password-27!".toCharArray(),
                anotherHash));
    }

    @Test
    void supportsHebrewPasswords() {
        char[] password = "סיסמת-בדיקה-לקואלה-27!".toCharArray();

        String hash = PasswordHasher.hash(password);

        assertTrue(PasswordHasher.verify(password, hash));
        assertFalse(PasswordHasher.verify(
                "סיסמה-אחרת".toCharArray(), hash));
    }

    @Test
    void rejectsEmptyAndNullCandidates() {
        assertAll(
                () -> assertFalse(
                        PasswordHasher.verify(null, storedHash)),
                () -> assertFalse(
                        PasswordHasher.verify(new char[0], storedHash)));
    }

    @Test
    void rejectsMissingOrMalformedStoredHashes() {
        char[] password = "test".toCharArray();

        assertAll(
                () -> assertFalse(
                        PasswordHasher.verify(password, null)),
                () -> assertFalse(
                        PasswordHasher.verify(password, "")),
                () -> assertFalse(
                        PasswordHasher.verify(password, "not-a-hash")),
                () -> assertFalse(
                        PasswordHasher.verify(password,
                                "pbkdf2-sha256$600000$%%%$%%%")),
                () -> assertFalse(
                        PasswordHasher.verify(password,
                                "pbkdf2-sha256$600000$AA==$AA==")));
    }

    @Test
    void rejectsUnsupportedAlgorithmOrIterationCount() {
        char[] password = "Koala-Test-Password-27!".toCharArray();

        String wrongAlgorithm = storedHash.replace(
                "pbkdf2-sha256", "unsupported");

        String wrongIterations = storedHash.replace(
                "$600000$", "$1$");

        assertAll(
                () -> assertFalse(
                        PasswordHasher.verify(password, wrongAlgorithm)),
                () -> assertFalse(
                        PasswordHasher.verify(password, wrongIterations)));
    }

    @Test
    void doesNotModifyTheCallersPasswordArray() {
        char[] password = "Preserve-Input-27!".toCharArray();
        char[] original = password.clone();

        String hash = PasswordHasher.hash(password);
        assertArrayEquals(original, password);

        assertTrue(PasswordHasher.verify(password, hash));
        assertArrayEquals(original, password);
    }

    @Test
    void rejectsInvalidPasswordLengthsWhenCreatingHash() {
        assertAll(
                () -> assertThrows(
                        NullPointerException.class,
                        () -> PasswordHasher.hash(null)),
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> PasswordHasher.hash(new char[0])),
                () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> PasswordHasher.hash(new char[1025])),
                () -> assertFalse(
                        PasswordHasher.verify(
                                new char[1025], storedHash)));
    }
}