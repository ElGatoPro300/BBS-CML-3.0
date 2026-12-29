package mchorse.bbs_mod.storage;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Local filesystem transactions. Lock files persist so their inode is never replaced. */
public final class AtomicFiles
{
    @FunctionalInterface
    public interface Operation<T>
    {
        T run() throws IOException;
    }

    public static synchronized <T> T locked(Path target, Operation<T> operation) throws IOException
    {
        Path path = target.toFile().getCanonicalFile().toPath();
        Files.createDirectories(path.getParent());
        Path lock = path.resolveSibling("." + path.getFileName() + ".bbs-lock");

        try (FileChannel channel = FileChannel.open(lock, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock held = channel.lock())
        {
            return operation.run();
        }
    }

    /** Caller holds the target lock when performing a read/modify/write operation. */
    public static void replace(Path target, byte[] data) throws IOException
    {
        Path path = target.toAbsolutePath();
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), ".bbs-write-", ".tmp");

        try
        {
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE))
            {
                ByteBuffer buffer = ByteBuffer.wrap(data);

                while (buffer.hasRemaining())
                {
                    channel.write(buffer);
                }

                channel.force(true);
            }

            if (Files.isRegularFile(path))
            {
                Files.copy(path, path.resolveSibling(path.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            }

            try
            {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException exception)
            {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        finally
        {
            Files.deleteIfExists(temp);
        }
    }

    /** Waits until what was written to a file is on the disk itself, so a power cut after it is swapped in cannot leave it empty. */
    public static void sync(Path file) throws IOException
    {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE))
        {
            channel.force(true);
        }
    }

    private AtomicFiles()
    {}
}
