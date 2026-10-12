package mchorse.bbs_mod.audio.wav;

import mchorse.bbs_mod.audio.Wave;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

/** Bounded-memory PCM writer; patches the RIFF sizes after the final frame. */
public final class StreamingWaveWriter implements AutoCloseable
{
    private final RandomAccessFile file;
    private long bytes;
    private boolean closed;

    public StreamingWaveWriter(File output, int sampleRate) throws IOException
    {
        WaveWriter.write(output, new Wave(1, 2, sampleRate, 16, new byte[0]));
        this.file = new RandomAccessFile(output, "rw");
        this.file.seek(44L);
    }

    public void write(ByteBuffer buffer) throws IOException
    {
        if (this.closed || this.bytes + buffer.remaining() > 0xffffffffL - 36L)
        {
            throw new IOException("PCM output exceeds RIFF size limit or is closed");
        }

        while (buffer.hasRemaining())
        {
            this.bytes += this.file.getChannel().write(buffer);
        }
    }

    @Override
    public void close() throws IOException
    {
        if (!this.closed)
        {
            this.closed = true;

            try
            {
                this.file.seek(4L);
                this.file.writeInt(Integer.reverseBytes((int) (36L + this.bytes)));
                this.file.seek(40L);
                this.file.writeInt(Integer.reverseBytes((int) this.bytes));
            }
            finally
            {
                this.file.close();
            }
        }
    }
}
