package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.collab.utils.AssetPaths;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** A bounded, ordered upload with an exclusively owned temporary file. No game dependencies. */
public final class AssetUploadTransfer implements AutoCloseable
{
    private final Path temporary;
    private final FileChannel channel;
    private final int slices;
    private final long expectedBytes;
    private final long byteLimit;
    private int nextSequence;
    private long received;
    private boolean finished;

    public AssetUploadTransfer(Path destination, UUID owner, int slices, long expectedBytes, long byteLimit) throws IOException
    {
        if (slices < 1 || expectedBytes < 0L || byteLimit > 0L && expectedBytes > byteLimit)
        {
            throw new IOException("Invalid upload size or slice count");
        }

        this.slices = slices;
        this.expectedBytes = expectedBytes;
        this.byteLimit = byteLimit;
        Files.createDirectories(destination.getParent());
        this.temporary = Files.createTempFile(destination.getParent(), "bbs-" + owner + "-", AssetPaths.UPLOAD_TEMP_SUFFIX);

        try
        {
            this.channel = FileChannel.open(this.temporary, StandardOpenOption.WRITE);
        }
        catch (IOException error)
        {
            Files.deleteIfExists(this.temporary);
            throw error;
        }
    }

    public synchronized boolean append(int sequence, int slices, long expectedBytes, byte[] data) throws IOException
    {
        if (this.finished || !this.channel.isOpen() || sequence != this.nextSequence || slices != this.slices
            || expectedBytes != this.expectedBytes || data == null || sequence >= this.slices)
        {
            throw new IOException("Unexpected upload slice");
        }

        if (data.length > this.expectedBytes - this.received || this.byteLimit > 0L && data.length > this.byteLimit - this.received)
        {
            throw new IOException("Upload exceeds the declared or configured size");
        }

        ByteBuffer bytes = ByteBuffer.wrap(data);

        while (bytes.hasRemaining())
        {
            this.channel.write(bytes);
        }

        this.received += data.length;
        this.nextSequence++;

        if (this.nextSequence == this.slices)
        {
            if (this.received != this.expectedBytes)
            {
                throw new IOException("Incomplete final upload slice");
            }

            this.channel.close();
            this.finished = true;
        }

        return this.finished;
    }

    public Path getTemporary()
    {
        return this.temporary;
    }

    @Override
    public synchronized void close() throws IOException
    {
        try
        {
            this.channel.close();
        }
        finally
        {
            Files.deleteIfExists(this.temporary);
        }
    }
}
