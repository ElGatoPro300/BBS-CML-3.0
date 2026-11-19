import mchorse.bbs_mod.collab.sync.AssetUploadTransfer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;

/** Real file isolation and rejection before writes, including malformed and interrupted transfers. */
public final class AssetUploadTransferCheck
{
    private interface Attempt
    {
        void run() throws Exception;
    }

    public static void main(String[] args) throws Exception
    {
        Path directory = Files.createTempDirectory("bbs-upload-check-");
        Path destination = directory.resolve("shared-model.bobj");
        Files.writeString(destination, "existing server asset");
        UUID owner = UUID.randomUUID();
        try
        {
            try (AssetUploadTransfer first = new AssetUploadTransfer(destination, owner, 2, 4L, 8L);
                AssetUploadTransfer second = new AssetUploadTransfer(destination, UUID.randomUUID(), 2, 4L, 8L);
                AssetUploadTransfer reconnect = new AssetUploadTransfer(destination, owner, 1, 0L, 8L))
            {
                require(!first.getTemporary().equals(second.getTemporary()) && !first.getTemporary().equals(reconnect.getTemporary()), "Upload temporary files collide");
                require(!first.append(0, 2, 4L, new byte[]{1, 2}), "First fragment completed early");
                require(!second.append(0, 2, 4L, new byte[]{3, 4}), "Second fragment completed early");
                require(first.append(1, 2, 4L, new byte[]{5, 6}), "First upload failed");
                require(second.append(1, 2, 4L, new byte[]{7, 8}), "Second upload failed");
                require(Arrays.equals(Files.readAllBytes(first.getTemporary()), new byte[]{1, 2, 5, 6}), "A peer corrupted the first upload");
                require(Arrays.equals(Files.readAllBytes(second.getTemporary()), new byte[]{3, 4, 7, 8}), "A peer corrupted the second upload");
                require(reconnect.append(0, 1, 0L, new byte[0]), "An empty asset failed to finish");
            }
            rejected(() -> new AssetUploadTransfer(destination, owner, 1, 9L, 8L));
            try (AssetUploadTransfer transfer = new AssetUploadTransfer(destination, owner, 2, 3L, 3L))
            {
                rejected(() -> transfer.append(0, 2, 3L, new byte[4]));
                require(Files.size(transfer.getTemporary()) == 0L, "Oversized fragment was written before validation");
                transfer.append(0, 2, 3L, new byte[]{1, 2});
                rejected(() -> transfer.append(0, 2, 3L, new byte[]{1}));
                rejected(() -> transfer.append(1, 3, 3L, new byte[]{1}));
                rejected(() -> transfer.append(1, 2, 4L, new byte[]{1}));
                require(Files.size(transfer.getTemporary()) == 2L, "Invalid metadata/order changed the partial file");
                rejected(() -> transfer.append(1, 2, 3L, new byte[0]));
            }
            require(Files.readString(destination).equals("existing server asset"), "A partial upload overwrote the server asset");
            try (Stream<Path> files = Files.list(directory))
            {
                require(files.count() == 1L, "An aborted or completed transfer leaked temporary files");
            }
        }
        finally
        {
            Files.deleteIfExists(destination);
            Files.deleteIfExists(directory);
        }
        System.out.println("PASS: simultaneous/reconnected upload isolation, ordered fragments, byte limits before writes, empty files and complete temporary cleanup");
    }

    private static void rejected(Attempt attempt) throws Exception
    {
        try
        {
            attempt.run();
            throw new AssertionError("Invalid transfer was accepted");
        }
        catch (IOException expected)
        {}
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
