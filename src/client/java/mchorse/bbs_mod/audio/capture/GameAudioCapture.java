package mchorse.bbs_mod.audio.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.AudioSampleClock;
import mchorse.bbs_mod.audio.wav.StreamingWaveWriter;
import mchorse.bbs_mod.mixin.client.SoundManagerAccessor;

import net.minecraft.client.MinecraftClient;

import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Owns a loopback session and restores normal audio on every exit path. */
public final class GameAudioCapture implements AutoCloseable
{
    public static final int SAMPLE_RATE = 48000;

    private final AudioSampleClock clock;
    private final StreamingWaveWriter writer;
    private final GameAudioSystem system;
    private ByteBuffer buffer;
    private boolean closed;

    public GameAudioCapture(File file, double frameRate) throws IOException
    {
        this.clock = new AudioSampleClock(SAMPLE_RATE, frameRate);
        this.system = (GameAudioSystem) ((SoundManagerAccessor) MinecraftClient.getInstance().getSoundManager()).bbs$getSoundSystem();

        if (this.system.bbs$isCapturing())
        {
            throw new IllegalStateException("Audio capture is already active");
        }

        this.writer = new StreamingWaveWriter(file, SAMPLE_RATE);
        this.buffer = MemoryUtil.memAlloc((int) Math.ceil(SAMPLE_RATE / frameRate) * 4);

        try
        {
            BBSModClient.getSounds().deleteSounds();
            this.system.bbs$beginCapture();
        }
        catch (RuntimeException error)
        {
            try
            {
                this.close();
            }
            catch (IOException | RuntimeException cleanupError)
            {
                error.addSuppressed(cleanupError);
            }

            throw error;
        }
    }

    public void recordFrame() throws IOException
    {
        int samples = this.clock.nextSamples();

        if (samples > 0)
        {
            this.buffer.clear().limit(samples * 4);
            this.system.bbs$renderSamples(this.buffer, samples);
            this.writer.write(this.buffer);
        }
    }

    @Override
    public void close() throws IOException
    {
        if (this.closed)
        {
            return;
        }

        this.closed = true;

        try
        {
            BBSModClient.getSounds().deleteSounds();
            this.system.bbs$endCapture();
        }
        finally
        {
            MemoryUtil.memFree(this.buffer);
            this.buffer = null;
            this.writer.close();
        }
    }
}
