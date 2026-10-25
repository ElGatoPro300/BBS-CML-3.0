package mchorse.bbs_mod.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Session-scoped revisions for text documents accessed through the common IO boundary. */
public final class LibraryDocuments
{
    private final Path root;
    private final Map<Path, byte[]> revisions = new HashMap<>();
    private volatile Path conflict;

    public LibraryDocuments(Path root)
    {
        this.root = root;
    }

    public boolean manages(Path path) throws IOException
    {
        return path.toFile().getCanonicalFile().toPath().startsWith(this.root);
    }

    public synchronized byte[] read(Path path) throws IOException
    {
        Path target = path.toFile().getCanonicalFile().toPath();
        byte[] bytes = Files.readAllBytes(target);
        this.revisions.put(target, digest(bytes));

        return bytes;
    }

    public synchronized void write(Path path, byte[] bytes) throws IOException
    {
        Path target = path.toFile().getCanonicalFile().toPath();
        AtomicFiles.locked(target, () ->
        {
            byte[] actual = Files.exists(target) ? digest(Files.readAllBytes(target)) : null;

            if (this.revisions.containsKey(target) && !Arrays.equals(this.revisions.get(target), actual))
            {
                this.conflict = target;
                throw new IOException("bbs.storage.conflict: " + target);
            }

            AtomicFiles.replace(target, bytes);
            this.revisions.put(target, digest(bytes));
            if (target.equals(this.conflict))
            {
                this.conflict = null;
            }
            return null;
        });
    }

    public Path conflict()
    {
        return this.conflict;
    }

    private static byte[] digest(byte[] data)
    {
        try
        {
            return MessageDigest.getInstance("SHA-256").digest(data);
        }
        catch (NoSuchAlgorithmException exception)
        {
            throw new IllegalStateException(exception);
        }
    }
}
