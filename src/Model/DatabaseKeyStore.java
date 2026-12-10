package Model;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Persists a random database key separately from application source
 * and JAR files.
 */
public final class DatabaseKeyStore {

    private static final String HEADER = "KOALA-DB-KEY-1\n";
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private DatabaseKeyStore() {
    }

    /**
     * Creates a key only for a new database.
     * Missing or damaged keys are never silently replaced.
     * The caller must clear the returned array after use.
     */
    public static synchronized char[] loadOrCreate(
            Path databaseBase, Path keyFile) throws IOException {

        Path base = Objects.requireNonNull(
                databaseBase, "databaseBase")
                .toAbsolutePath().normalize();

        Path key = Objects.requireNonNull(
                keyFile, "keyFile")
                .toAbsolutePath().normalize();

        Path databaseFile = Path.of(base + ".mv.db");

        if (key.equals(base) || key.equals(databaseFile)) {
            throw new IllegalArgumentException(
                    "The key and database must use different files");
        }

        if (exists(key)) {
            return readKey(key);
        }

        if (exists(databaseFile)) {
            throw new IOException(
                    "Database exists but its encryption key is missing");
        }

        return createKeyIfMissing(key);
    }

    /** Read a key without ever creating or replacing it. */
    public static synchronized char[] loadExisting(Path keyFile) throws IOException {
        return readKey(Objects.requireNonNull(keyFile, "keyFile").toAbsolutePath().normalize());
    }

    /** Build-time seed preparation only; application startup uses loadExisting. */
    public static synchronized char[] loadOrCreateSeedKey(Path keyFile) throws IOException {
        Path key = Objects.requireNonNull(keyFile, "keyFile").toAbsolutePath().normalize();
        return exists(key) ? readKey(key) : createKeyIfMissing(key);
    }

    /**
     * One-time code for creating the first administrator. Written to the
     * private keys folder with owner-only permissions, so only someone who
     * can read the installing user's files can finish the setup.
     */
    public static synchronized char[] loadOrCreateSetupCode(Path codeFile) throws IOException {
        return loadOrCreateSeedKey(codeFile);
    }

    private static char[] createKeyIfMissing(Path key) throws IOException {

        Files.createDirectories(key.getParent());

        byte[] randomBytes = new byte[KEY_BYTES];
        RANDOM.nextBytes(randomBytes);

        byte[] serialized = (
                HEADER
                + Base64.getEncoder().encodeToString(randomBytes)
                + "\n"
        ).getBytes(StandardCharsets.US_ASCII);

        try {
            writeNewKey(key, serialized);
        } catch (FileAlreadyExistsException anotherCreator) {
            // Read the existing key rather than replacing
            // another process's key.
        } finally {
            Arrays.fill(randomBytes, (byte) 0);
            Arrays.fill(serialized, (byte) 0);
        }

        return readKey(key);
    }

    private static boolean exists(Path file) throws IOException {
        try {
            Files.readAttributes(
                    file,
                    BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);

            return true;
        } catch (NoSuchFileException missing) {
            return false;
        }
    }

    private static char[] readKey(Path file) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(
                file,
                BasicFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);

        if (!attributes.isRegularFile() || attributes.size() > 128) {
            throw new IOException("Invalid database key file");
        }

        byte[] bytes = Files.readAllBytes(file);

        try {
            String text = new String(
                    bytes, StandardCharsets.US_ASCII);

            if (!text.startsWith(HEADER)) {
                throw new IOException("Unknown database key format");
            }

            String encoded = text.substring(HEADER.length()).strip();
            byte[] decoded;

            try {
                decoded = Base64.getDecoder().decode(encoded);
            } catch (IllegalArgumentException malformed) {
                throw new IOException(
                        "Invalid database key encoding", malformed);
            }

            try {
                if (decoded.length != KEY_BYTES
                        || !Base64.getEncoder()
                                .encodeToString(decoded)
                                .equals(encoded)) {

                    throw new IOException(
                            "Invalid database key length or encoding");
                }

                return encoded.toCharArray();
            } finally {
                Arrays.fill(decoded, (byte) 0);
            }
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    private static void writeNewKey(
            Path file, byte[] bytes) throws IOException {

        FileAttribute<?> permissions =
                privatePermissions(file.getParent());

        try (FileChannel channel = FileChannel.open(
                file,
                Set.of(
                        StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE),
                permissions)) {

            ByteBuffer buffer = ByteBuffer.wrap(bytes);

            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }

            channel.force(true);
        }

        // If writing fails, the exception propagates and the file is
        // left for diagnosis. It is never automatically replaced.
    }

    /** Restrict access at creation, before writing the secret. */
    private static FileAttribute<?> privatePermissions(
            Path folder) throws IOException {

        var store = Files.getFileStore(folder);

        if (store.supportsFileAttributeView("posix")) {
            return PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rw-------"));
        }

        if (store.supportsFileAttributeView("acl")) {
            var owner = Files.getOwner(folder);

            List<AclEntry> entries = List.of(
                    AclEntry.newBuilder()
                            .setType(AclEntryType.ALLOW)
                            .setPrincipal(owner)
                            .setPermissions(
                                    EnumSet.allOf(
                                            AclEntryPermission.class))
                            .build());

            return new FileAttribute<List<AclEntry>>() {
                @Override
                public String name() {
                    return "acl:acl";
                }

                @Override
                public List<AclEntry> value() {
                    return entries;
                }
            };
        }

        throw new IOException(
                "File system does not support private key file permissions");
    }
}
