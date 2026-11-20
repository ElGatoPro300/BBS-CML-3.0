package mchorse.bbs_mod.ui.film.audio;

import mchorse.bbs_mod.audio.Wave;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

public class OpenALRecorder implements Runnable
{
    public static final int SAMPLE_RATE = 44100;
    public static final int WAVEFORM_BARS = 56;

    private static final int FORMAT = AL10.AL_FORMAT_MONO16;
    private static final int BUFFER_SAMPLES = 1024;
    private static final String OPENAL_PREFIX = "OpenAL Soft on ";

    private final Object lock = new Object();
    private final float[] waveform = new float[WAVEFORM_BARS];
    private final Consumer<Wave> consumer;

    private long captureDevice;
    private ByteBuffer buffer;
    private volatile boolean running = true;
    private volatile boolean paused;
    private volatile boolean discarded;

    private long startTime;
    private long pauseStartedAt;
    private long pausedDuration;
    private float volume;
    private float rms;
    private int waveformIndex;
    private String deviceName = "";
    private String error;

    public OpenALRecorder(Consumer<Wave> consumer)
    {
        this.consumer = consumer;
    }

    public void stop()
    {
        this.running = false;
    }

    public void cancel()
    {
        this.discarded = true;
        this.running = false;
    }

    public void togglePause()
    {
        synchronized (this.lock)
        {
            if (this.paused)
            {
                this.pausedDuration += System.currentTimeMillis() - this.pauseStartedAt;
                this.paused = false;
            }
            else
            {
                this.pauseStartedAt = System.currentTimeMillis();
                this.paused = true;
                this.volume = 0F;
                this.rms = 0F;
            }
        }
    }

    public boolean isPaused()
    {
        return this.paused;
    }

    public boolean isDiscarded()
    {
        return this.discarded;
    }

    public long getTime()
    {
        synchronized (this.lock)
        {
            if (this.startTime == 0L)
            {
                return 0L;
            }

            long now = this.paused ? this.pauseStartedAt : System.currentTimeMillis();

            return Math.max(0L, now - this.startTime - this.pausedDuration);
        }
    }

    public float getVolume()
    {
        synchronized (this.lock)
        {
            return this.volume;
        }
    }

    public float getRms()
    {
        synchronized (this.lock)
        {
            return this.rms;
        }
    }

    public String getDeviceName()
    {
        synchronized (this.lock)
        {
            return this.deviceName;
        }
    }

    public String getError()
    {
        synchronized (this.lock)
        {
            return this.error;
        }
    }

    public float[] copyWaveform()
    {
        float[] copy = new float[WAVEFORM_BARS];

        synchronized (this.lock)
        {
            for (int i = 0; i < WAVEFORM_BARS; i++)
            {
                copy[i] = this.waveform[(this.waveformIndex + i) % WAVEFORM_BARS];
            }
        }

        return copy;
    }

    public void init()
    {
        String defaultDeviceName = ALC11.alcGetString(0, ALC11.ALC_CAPTURE_DEFAULT_DEVICE_SPECIFIER);

        if (defaultDeviceName == null || defaultDeviceName.isBlank())
        {
            throw new IllegalStateException("No capture devices available.");
        }

        long device = ALC11.alcCaptureOpenDevice(defaultDeviceName, SAMPLE_RATE, FORMAT, BUFFER_SAMPLES);

        if (device == 0L)
        {
            throw new RuntimeException("Failed to open capture device.");
        }

        String displayName = defaultDeviceName.startsWith(OPENAL_PREFIX)
            ? defaultDeviceName.substring(OPENAL_PREFIX.length()).trim()
            : defaultDeviceName.trim();

        synchronized (this.lock)
        {
            this.captureDevice = device;
            this.deviceName = displayName;
            this.startTime = System.currentTimeMillis();
        }

        ALC11.alcCaptureStart(this.captureDevice);
        this.buffer = MemoryUtil.memAlloc(SAMPLE_RATE * 2);
    }

    public void pollAndProcess()
    {
        if (this.captureDevice == 0L)
        {
            return;
        }

        int available = ALC10.alcGetInteger(this.captureDevice, ALC11.ALC_CAPTURE_SAMPLES);

        if (available <= 0)
        {
            if (!this.paused)
            {
                synchronized (this.lock)
                {
                    this.volume *= 0.65F;
                    this.rms *= 0.65F;
                }
            }

            return;
        }

        ByteBuffer chunk = BufferUtils.createByteBuffer(available * 2);

        ALC11.alcCaptureSamples(this.captureDevice, chunk, available);

        if (this.paused)
        {
            synchronized (this.lock)
            {
                this.volume = 0F;
                this.rms = 0F;
            }

            return;
        }

        if (this.buffer.position() + available * 2 > this.buffer.capacity())
        {
            int nextCapacity = Math.max(this.buffer.capacity() * 2, this.buffer.position() + available * 2);
            ByteBuffer newBuffer = MemoryUtil.memAlloc(nextCapacity);

            this.buffer.flip();
            newBuffer.put(this.buffer);
            MemoryUtil.memFree(this.buffer);

            this.buffer = newBuffer;
        }

        this.buffer.put(chunk);

        float chunkPeak = 0F;
        double sumSquares = 0D;

        for (int i = 0; i < available; i++)
        {
            float sample = Math.abs(chunk.getShort(i * 2) / 32768F);

            chunkPeak = Math.max(chunkPeak, sample);
            sumSquares += (double) sample * sample;
        }

        float chunkRms = (float) Math.sqrt(sumSquares / available);
        float visual = Math.min(1F, (float) Math.pow(Math.max(chunkPeak, chunkRms * 1.4F), 0.72D));

        synchronized (this.lock)
        {
            this.volume = Math.min(1F, chunkPeak);
            this.rms = Math.min(1F, chunkRms);
            this.waveform[this.waveformIndex] = visual;
            this.waveformIndex = (this.waveformIndex + 1) % WAVEFORM_BARS;
        }
    }

    public void cleanup()
    {
        if (this.captureDevice != 0L)
        {
            ALC11.alcCaptureStop(this.captureDevice);
            ALC11.alcCaptureCloseDevice(this.captureDevice);
            this.captureDevice = 0L;
        }

        byte[] pcm = null;

        if (this.buffer != null)
        {
            try
            {
                this.buffer.flip();
                pcm = new byte[this.buffer.limit()];
                this.buffer.get(pcm);
            }
            finally
            {
                MemoryUtil.memFree(this.buffer);
                this.buffer = null;
            }
        }

        if (!this.discarded && this.error == null && pcm != null && pcm.length > 0 && this.consumer != null)
        {
            this.consumer.accept(new Wave(1, 1, SAMPLE_RATE, 16, pcm));
        }
    }

    @Override
    public void run()
    {
        try
        {
            this.init();

            while (this.running)
            {
                this.pollAndProcess();

                try
                {
                    Thread.sleep(50L);
                }
                catch (InterruptedException exception)
                {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        catch (Throwable throwable)
        {
            synchronized (this.lock)
            {
                String message = throwable.getMessage();

                this.error = message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
            }
        }
        finally
        {
            this.cleanup();
        }
    }
}
