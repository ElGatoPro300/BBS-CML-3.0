package mchorse.bbs_mod.film;

import net.minecraft.client.sound.AudioStream;

import java.io.IOException;
import java.nio.ByteBuffer;

import javax.sound.sampled.AudioFormat;

/** An audio stream that throws away the first seconds of the one it wraps, so a long sound (a music disc) starts in the middle of its file. */
public final class SkippingAudioStream implements AudioStream
{
    private static final int CHUNK = 1 << 16;

    private final AudioStream stream;
    private long skip;

    public SkippingAudioStream(AudioStream stream, double seconds)
    {
        AudioFormat format = stream.getFormat();

        this.stream = stream;
        this.skip = Math.max(0L, Math.round(seconds * format.getSampleRate())) * Math.max(1, format.getFrameSize());
    }

    @Override
    public AudioFormat getFormat()
    {
        return this.stream.getFormat();
    }

    @Override
    public ByteBuffer getBuffer(int size) throws IOException
    {
        while (this.skip > 0L)
        {
            ByteBuffer thrown = this.stream.getBuffer((int) Math.min(this.skip, CHUNK));

            if (thrown == null || !thrown.hasRemaining())
            {
                this.skip = 0L;

                break;
            }

            this.skip -= thrown.remaining();
        }

        return this.stream.getBuffer(size);
    }

    @Override
    public void close() throws IOException
    {
        this.stream.close();
    }
}
