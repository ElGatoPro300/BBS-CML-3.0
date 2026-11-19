package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.MathUtils;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Streams frames out of a video file through an ffmpeg process.
 *
 * Interactive playback runs decoding on a dedicated background worker with
 * double-buffered native memory so the render thread never stalls on ffmpeg or
 * pipe I/O. Recording stays synchronous for frame-exact export.
 */
public class VideoPlayer
{
    private static final Pattern SIZE_PATTERN = Pattern.compile("Video:.*?(\\d{2,5})x(\\d{2,5})");
    private static final Pattern FPS_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?) fps");
    private static final Pattern DURATION_PATTERN = Pattern.compile("Duration: (\\d+):(\\d+):(\\d+(?:\\.\\d+)?)");

    /* A forward step within this still counts as sequential playback and is decoded
     * straight off the pipe; anything else is a jump that needs a seek */
    private static final float SEQUENTIAL_AHEAD_SECONDS = 0.5F;

    /* Wait briefly before restarting ffmpeg on a jump so scrubbing doesn't spawn
     * a new process on every mouse move. */
    private static final long JUMP_SETTLE_MS = 70L;

    /* Reusable 128 KB transfer chunk for reading ffmpeg stdout into native buffers. */
    private static final int READ_CHUNK_SIZE = 131072;

    private static final int STATE_UNPROBED = 0;
    private static final int STATE_VALID = 1;
    private static final int STATE_INVALID = 2;

    private final File file;
    private final Object lock = new Object();

    private int width;
    private int height;
    private float fps;
    private float duration;

    private volatile int state = STATE_UNPROBED;

    private Process process;
    private InputStream stream;
    private byte[] readChunk;
    private ByteBuffer frontBuffer;
    private ByteBuffer backBuffer;
    private Texture texture;
    private boolean textureAllocated;

    /* Render-thread uploaded frame index and latest decoded frame ready in frontBuffer. */
    private int currentFrame = -1;
    private volatile int readyFrame = -1;

    /* Worker-owned stream cursor. */
    private int streamFrame;
    private boolean ended;

    /* Async worker coordination guarded by lock. */
    private Thread workerThread;
    private boolean workerActive;
    private int requestedFrame = -1;
    private float requestedSeconds;
    private int settlingTarget = -1;
    private long settlingSince;

    public VideoPlayer(File file)
    {
        this.file = file;
    }

    public boolean isValid()
    {
        return this.state == STATE_VALID;
    }

    public boolean isInvalid()
    {
        return this.state == STATE_INVALID;
    }

    public float getDuration()
    {
        return this.duration;
    }

    public int getWidth()
    {
        return this.width;
    }

    public int getHeight()
    {
        return this.height;
    }

    public float getFps()
    {
        return this.fps;
    }

    /**
     * Probe synchronously if it hasn't happened yet - for UI code that needs the
     * metadata (duration) right now and can afford the wait.
     */
    public void ensureProbed()
    {
        if (this.state == STATE_UNPROBED)
        {
            this.stopWorker();

            if (this.state == STATE_UNPROBED)
            {
                this.probe();
            }
        }
    }

    /**
     * Get the texture holding the frame at given time, advancing or restarting
     * the decode stream as needed. Returns null when the video can't be decoded.
     * Must be called on the render thread.
     */
    public Texture getFrame(float seconds)
    {
        if (this.state == STATE_INVALID)
        {
            return null;
        }

        if (BBSModClient.getVideoRecorder().isRecording())
        {
            return this.getFrameSynchronous(seconds);
        }

        if (this.state == STATE_UNPROBED)
        {
            this.requestAsyncProbeAndFrame(seconds);

            return null;
        }

        if (this.state != STATE_VALID)
        {
            return null;
        }

        float clamped = MathUtils.clamp(seconds, 0F, this.duration);
        int target = this.toFrameIndex(clamped);

        /* Upload any newly decoded frame prepared by the worker before returning. */
        if (this.readyFrame != this.currentFrame && this.readyFrame >= 0)
        {
            synchronized (this.lock)
            {
                if (this.readyFrame != this.currentFrame && this.readyFrame >= 0 && this.frontBuffer != null)
                {
                    this.upload(this.readyFrame, this.frontBuffer);
                }
            }
        }

        if (target != this.currentFrame || this.texture == null)
        {
            this.requestAsyncFrame(target, clamped);
        }

        return this.texture;
    }

    /**
     * Frame-exact synchronous path used only during video recording/export.
     */
    private Texture getFrameSynchronous(float seconds)
    {
        this.stopWorker();

        if (this.state == STATE_UNPROBED)
        {
            this.probe();
        }

        if (this.state != STATE_VALID)
        {
            return null;
        }

        float clamped = MathUtils.clamp(seconds, 0F, this.duration);
        int target = this.toFrameIndex(clamped);

        if (this.texture != null && target == this.currentFrame)
        {
            return this.texture;
        }

        this.ensureBuffers();

        boolean sequential = this.isSequential(target);

        if (!sequential)
        {
            if (this.ended && this.texture != null && target >= this.streamFrame)
            {
                return this.texture;
            }

            this.restart(target / this.fps, target);
        }

        while (this.streamFrame <= target)
        {
            if (!this.readFrameInto(this.frontBuffer))
            {
                this.ended = true;
                break;
            }

            this.streamFrame++;

            if (this.streamFrame - 1 == target)
            {
                this.upload(target, this.frontBuffer);
            }
        }

        return this.texture;
    }

    private void requestAsyncProbeAndFrame(float seconds)
    {
        synchronized (this.lock)
        {
            this.requestedSeconds = Math.max(0F, seconds);
            this.requestedFrame = 0;
            this.ensureWorkerLocked();
            this.lock.notifyAll();
        }
    }

    private void requestAsyncFrame(int target, float seconds)
    {
        synchronized (this.lock)
        {
            this.requestedSeconds = seconds;

            if (this.requestedFrame != target)
            {
                int window = this.sequentialWindow();
                long now = System.currentTimeMillis();

                if (this.settlingTarget < 0 || Math.abs(target - this.settlingTarget) > window)
                {
                    this.settlingSince = now;
                }

                this.settlingTarget = target;
                this.requestedFrame = target;
            }

            this.ensureWorkerLocked();
            this.lock.notifyAll();
        }
    }

    private void ensureWorkerLocked()
    {
        if (this.workerActive && this.workerThread != null && this.workerThread.isAlive())
        {
            return;
        }

        this.workerActive = true;
        this.workerThread = new Thread(this::runWorker, "BBS Video Decode");
        this.workerThread.setDaemon(true);
        this.workerThread.start();
    }

    private void runWorker()
    {
        int lastDelivered = -1;

        try
        {
            if (this.state == STATE_UNPROBED)
            {
                this.probe();

                if (this.state != STATE_VALID)
                {
                    return;
                }

                synchronized (this.lock)
                {
                    float clamped = MathUtils.clamp(this.requestedSeconds, 0F, this.duration);

                    this.requestedFrame = this.toFrameIndex(clamped);
                    this.settlingTarget = this.requestedFrame;
                    this.settlingSince = 0L;
                }
            }

            this.ensureBuffers();

            while (true)
            {
                int target;
                long waitMs = 0L;

                synchronized (this.lock)
                {
                    while (this.workerActive && (this.requestedFrame < 0 || this.requestedFrame == lastDelivered))
                    {
                        this.lock.wait();
                    }

                    if (!this.workerActive)
                    {
                        return;
                    }

                    target = this.requestedFrame;

                    if (!this.isSequential(target) && !(this.ended && target >= this.streamFrame))
                    {
                        long elapsed = System.currentTimeMillis() - this.settlingSince;

                        if (elapsed < JUMP_SETTLE_MS)
                        {
                            waitMs = JUMP_SETTLE_MS - elapsed;
                        }
                    }

                    if (waitMs > 0L)
                    {
                        this.lock.wait(Math.min(waitMs, 25L));
                        continue;
                    }
                }

                if (!this.isSequential(target))
                {
                    if (this.ended && target >= this.streamFrame)
                    {
                        lastDelivered = target;
                        continue;
                    }

                    this.restart(target / this.fps, target);
                }

                while (this.streamFrame <= target)
                {
                    if (!this.isWorkerStillActive())
                    {
                        return;
                    }

                    if (!this.readFrameInto(this.backBuffer))
                    {
                        this.ended = true;
                        lastDelivered = target;
                        break;
                    }

                    int decoded = this.streamFrame++;

                    if (decoded == target)
                    {
                        this.publishBackBuffer(decoded);
                        lastDelivered = decoded;
                    }
                }
            }
        }
        catch (InterruptedException ignored)
        {}
        finally
        {
            this.closeProcess();

            synchronized (this.lock)
            {
                this.workerActive = false;
            }
        }
    }

    private void publishBackBuffer(int decodedFrame)
    {
        synchronized (this.lock)
        {
            if (!this.workerActive || this.frontBuffer == null || this.backBuffer == null)
            {
                return;
            }

            ByteBuffer swap = this.frontBuffer;
            this.frontBuffer = this.backBuffer;
            this.backBuffer = swap;
            this.readyFrame = decodedFrame;
        }
    }

    private boolean isWorkerStillActive()
    {
        synchronized (this.lock)
        {
            return this.workerActive;
        }
    }

    private void stopWorker()
    {
        Thread thread;

        synchronized (this.lock)
        {
            this.workerActive = false;
            this.requestedFrame = -1;
            this.settlingTarget = -1;
            thread = this.workerThread;
            this.lock.notifyAll();
        }

        this.closeProcess();

        if (thread != null && thread.isAlive() && thread != Thread.currentThread())
        {
            thread.interrupt();

            try
            {
                thread.join(3000L);
            }
            catch (InterruptedException ignored)
            {}
        }

        synchronized (this.lock)
        {
            if (this.workerThread == thread)
            {
                this.workerThread = null;
            }
        }
    }

    private void probe()
    {
        try
        {
            ProcessBuilder builder = new ProcessBuilder(FFMpegUtils.getFFMPEG(), "-i", this.file.getAbsolutePath());

            builder.redirectErrorStream(true);

            Process probe = builder.start();
            String output;

            try (InputStream stream = probe.getInputStream())
            {
                output = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            finally
            {
                probe.destroy();
            }

            Matcher size = SIZE_PATTERN.matcher(output);
            Matcher fps = FPS_PATTERN.matcher(output);
            Matcher duration = DURATION_PATTERN.matcher(output);

            if (!size.find() || !duration.find())
            {
                this.state = STATE_INVALID;

                return;
            }

            this.width = Integer.parseInt(size.group(1));
            this.height = Integer.parseInt(size.group(2));
            this.fps = fps.find() ? Float.parseFloat(fps.group(1)) : 30F;
            this.duration = Integer.parseInt(duration.group(1)) * 3600
                + Integer.parseInt(duration.group(2)) * 60
                + Float.parseFloat(duration.group(3));

            if (this.width <= 0 || this.height <= 0 || this.fps <= 0 || this.duration <= 0)
            {
                this.state = STATE_INVALID;

                return;
            }

            this.state = STATE_VALID;
        }
        catch (Exception e)
        {
            e.printStackTrace();

            this.state = STATE_INVALID;
        }
    }

    private void ensureBuffers()
    {
        int bytes = this.width * this.height * 4;

        synchronized (this.lock)
        {
            if (this.frontBuffer == null)
            {
                this.frontBuffer = MemoryUtil.memAlloc(bytes);
            }

            if (this.backBuffer == null)
            {
                this.backBuffer = MemoryUtil.memAlloc(bytes);
            }

            if (this.readChunk == null)
            {
                this.readChunk = new byte[READ_CHUNK_SIZE];
            }
        }
    }

    private void restart(float seconds, int frame)
    {
        this.closeProcess();

        try
        {
            ProcessBuilder builder = new ProcessBuilder(
                FFMpegUtils.getFFMPEG(),
                "-ss", String.valueOf(seconds),
                "-i", this.file.getAbsolutePath(),
                "-an", "-sn", "-dn",
                "-sws_flags", "fast_bilinear",
                "-f", "rawvideo", "-pix_fmt", "rgba",
                "pipe:1"
            );

            builder.redirectError(ProcessBuilder.Redirect.DISCARD);

            this.process = builder.start();
            this.stream = this.process.getInputStream();
            this.streamFrame = frame;
            this.ended = false;
        }
        catch (Exception e)
        {
            e.printStackTrace();

            this.closeProcess();
            this.state = STATE_INVALID;
        }
    }

    private boolean readFrameInto(ByteBuffer target)
    {
        InputStream in = this.stream;

        if (in == null || target == null)
        {
            return false;
        }

        try
        {
            target.clear();
            int remaining = target.capacity();
            byte[] chunk = this.readChunk;

            while (remaining > 0)
            {
                int toRead = Math.min(chunk.length, remaining);
                int read = in.read(chunk, 0, toRead);

                if (read < 0)
                {
                    return false;
                }

                if (read > 0)
                {
                    target.put(chunk, 0, read);
                    remaining -= read;
                }
            }

            target.flip();

            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private void upload(int frame, ByteBuffer buffer)
    {
        if (this.texture == null)
        {
            this.texture = new Texture();
            this.textureAllocated = false;
        }

        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);

        try
        {
            buffer.rewind();
            this.texture.bind();
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);

            if (!this.textureAllocated || this.texture.width != this.width || this.texture.height != this.height)
            {
                this.texture.setFilter(GL11.GL_LINEAR);
                this.texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
                this.texture.setFormat(TextureFormat.RGBA_U8);
                this.texture.width = this.width;
                this.texture.height = this.height;
                GL11.glTexImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    TextureFormat.RGBA_U8.internal,
                    this.width,
                    this.height,
                    0,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    buffer
                );
                this.textureAllocated = true;
            }
            else
            {
                GL11.glTexSubImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    0,
                    0,
                    this.width,
                    this.height,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    buffer
                );
            }

            if (this.texture.isMipmap())
            {
                this.texture.generateMipmap();
            }
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, binding);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
        }

        this.currentFrame = frame;
    }

    private boolean isSequential(int target)
    {
        return this.process != null && this.process.isAlive()
            && target >= this.streamFrame && target <= this.streamFrame + this.sequentialWindow();
    }

    private int sequentialWindow()
    {
        return Math.max(1, (int) (this.fps * SEQUENTIAL_AHEAD_SECONDS));
    }

    private int toFrameIndex(float seconds)
    {
        return Math.min((int) (seconds * this.fps), (int) (this.duration * this.fps));
    }

    private void closeProcess()
    {
        Process proc = this.process;
        this.process = null;

        if (proc != null)
        {
            proc.destroy();
        }

        InputStream in = this.stream;
        this.stream = null;

        if (in != null)
        {
            try
            {
                in.close();
            }
            catch (Exception ignored)
            {}
        }

        this.ended = false;
    }

    /**
     * Kill the decoding process (the texture keeps the last frame; the stream
     * restarts on the next {@link #getFrame(float)}).
     */
    public void stop()
    {
        this.stopWorker();
    }

    public void delete()
    {
        this.stopWorker();

        if (this.texture != null)
        {
            this.texture.delete();
            this.texture = null;
            this.textureAllocated = false;
        }

        synchronized (this.lock)
        {
            if (this.frontBuffer != null)
            {
                MemoryUtil.memFree(this.frontBuffer);
                this.frontBuffer = null;
            }

            if (this.backBuffer != null)
            {
                MemoryUtil.memFree(this.backBuffer);
                this.backBuffer = null;
            }

            this.readChunk = null;
            this.readyFrame = -1;
        }

        this.state = STATE_INVALID;
    }
}
