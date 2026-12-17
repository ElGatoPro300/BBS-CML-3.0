package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.capture.GameAudioCapture;
import mchorse.bbs_mod.audio.capture.GameAudioExport;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.UIUtils;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import sun.misc.Unsafe;

public class VideoRecorder implements AutoCloseable
{
    private static final Link RENDER_COMPLETE_SOUND = Link.assets("sounds/render_complete.ogg");

    private Process process;
    private WritableByteChannel channel;
    private boolean recording;
    private volatile boolean playbackMuted;
    private boolean muteClipAudio;
    private GameAudioCapture gameAudio;
    private GameAudioExport gameExport;
    private CompletableFuture<Void> finalization = CompletableFuture.completedFuture(null);

    private ByteBuffer buffer;
    private int textureId = -1;
    private int textureWidth;
    private int textureHeight;
    private int counter;

    /** Tells that the content being exported is over; checked before every frame is captured. */
    private BooleanSupplier endCondition;

    public int serverTicks;
    public int lastServerTicks;

    public boolean isRecording()
    {
        return this.recording;
    }

    /** Whether the audio clips of the film stay silent in the game while it is rendered, as the setting was when it started. */
    public boolean isMutingClipAudio()
    {
        return this.recording && this.muteClipAudio;
    }

    public boolean isCapturingGameAudio()
    {
        return this.gameAudio != null;
    }

    public boolean isPlaybackMuted()
    {
        return this.playbackMuted;
    }

    private void setPlaybackMuted(boolean muted)
    {
        this.playbackMuted = muted;
        if (ALC10.alcGetCurrentContext() != 0L)
        {
            AL10.alListenerf(AL10.AL_GAIN, muted ? 0F : 1F);
        }
    }

    public boolean isFinalizing()
    {
        return !this.finalization.isDone();
    }

    public int getTextureId()
    {
        return this.textureId;
    }

    public int getCounter()
    {
        return this.counter;
    }

    private int[] pbos;
    private GpuBuffer[] gpuStaging;
    private GpuFence[] gpuFences;
    private int pboIndex;

    /**
     * Start recording the video using ffmpeg
     */
    public void startRecording(File audioFile, int textureId, int width, int height)
    {
        if (this.recording || this.isFinalizing())
        {
            return;
        }

        this.counter = 0;
        this.muteClipAudio = BBSSettings.editorMuteRenderAudioClips.get();
        this.textureId = textureId;
        this.textureWidth = width;
        this.textureHeight = height;

        int size = width * height * 3;

        if (this.buffer == null)
        {
            this.buffer = MemoryUtil.memAlloc(size);
        }

        try
        {
            File movies = BBSRendering.getVideoFolder();

            movies.mkdirs();

            Path path = movies.getAbsoluteFile().toPath();
            String movieName = StringUtils.createTimestampFilename();
            if (BBSSettings.videoSettings.gameAudio.get())
            {
                this.gameExport = new GameAudioExport(movies, audioFile);
            }

            String params = audioFile == null || this.gameExport != null
                ? BBSSettings.videoSettings.arguments.get()
                : BBSSettings.videoSettings.argumentsAudio.get();
            StringBuilder filters = new StringBuilder("vflip");
            float frameRate = (float) BBSRendering.getVideoFrameRate();

            int motionBlur = BBSRendering.getMotionBlur();

            for (int i = 0; i < motionBlur; i++)
            {
                filters.append(",tblend=all_mode=average,framestep=2");
            }

            params = params.replace("%WIDTH%", String.valueOf(width));
            params = params.replace("%HEIGHT%", String.valueOf(height));
            params = params.replace("%FPS%", String.valueOf(frameRate));
            params = params.replace("%NAME%", movieName);
            params = params.replace("%FILTERS%", filters.toString());

            if (audioFile != null)
            {
                params = params.replace("%AUDIO_TRACK%", "\"" + audioFile.getAbsolutePath() + "\"");
            }

            List<String> args = new ArrayList<>();
            String encoder = FFMpegUtils.getFFMPEG();

            args.add(encoder);
            args.addAll(Arrays.asList(params.split(" ")));

            if (this.gameExport != null)
            {
                this.gameExport.prepareVideo(args);
            }

            System.out.println("Recording video with following arguments: " + args);

            this.pboIndex = 0;

            if (GlState.isOpenGl())
            {
                this.pbos = new int[2];

                for (int i = 0; i < 2; i++)
                {
                    this.pbos[i] = GL30.glGenBuffers();

                    GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, this.pbos[i]);
                    GL30.glBufferData(GL30.GL_PIXEL_PACK_BUFFER, size, GL30.GL_STREAM_READ);
                }

                GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, 0);
            }
            else
            {
                GpuDevice device = RenderSystem.getDevice();
                int rgbaSize = Math.multiplyExact(Math.multiplyExact(width, height), 4);

                this.gpuStaging = new GpuBuffer[2];
                this.gpuFences = new GpuFence[2];

                for (int i = 0; i < 2; i++)
                {
                    int slot = i;

                    this.gpuStaging[i] = device.createBuffer(() -> "bbs:video_staging_" + slot, GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, rgbaSize);
                }
            }

            ProcessBuilder builder = new ProcessBuilder(args);
            File log = path.resolve(movieName.concat(".log")).toFile();

            if (!BBSSettings.videoEncoderLog.get())
            {
                log = BBSMod.getRuntimePath("video.log");
            }

            builder.directory(path.toAbsolutePath().toFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(log);

            this.process = builder.start();

            /**
             * Java wraps the process output stream into a BufferedOutputStream,
             *
             * but its little buffer is just slowing everything down with the
             * huge amount of data we're dealing here, so unwrap it with this little
             * hack.
             */
            OutputStream os = this.process.getOutputStream();
            Unsafe unsafe = UnsafeUtils.getUnsafe();

            if (os instanceof FilterOutputStream)
            {
                try
                {
                    Field outField = FilterOutputStream.class.getDeclaredField("out");

                    os = (OutputStream) unsafe.getObject(os, unsafe.objectFieldOffset(outField));
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            this.channel = Channels.newChannel(os);
            if (this.gameExport != null)
            {
                this.gameAudio = new GameAudioCapture(this.gameExport.getAudioFile(), frameRate);
            }

            this.recording = true;
            /* Loopback capture is already inaudible and must retain its normal gain. */
            this.setPlaybackMuted(this.gameAudio == null);

            if (this.gameAudio == null)
            {
                UIUtils.playClick(2F);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            this.recording = false;
            this.releaseResources();

            if (this.gameExport != null)
            {
                try
                {
                    this.gameExport.discard();
                }
                catch (IOException cleanupError)
                {
                    e.addSuppressed(cleanupError);
                }

                this.gameExport = null;
                throw new IllegalStateException(UIKeys.VIDEO_SETTINGS_GAME_AUDIO_ERROR.get(), e);
            }

            /* Surface encoder failures so UIFilmRecorder can abort playback. */
            if (e instanceof RuntimeException runtimeException)
            {
                throw runtimeException;
            }

            throw new RuntimeException(e);
        }

        this.serverTicks = this.lastServerTicks = 0;
    }

    /**
     * Stop recording
     */
    public void setEndCondition(BooleanSupplier endCondition)
    {
        this.endCondition = endCondition;
    }

    public void stopRecording()
    {
        if (!this.recording)
        {
            return;
        }

        this.recording = false;
        this.endCondition = null;
        GameAudioExport export = this.gameExport;
        this.gameExport = null;
        boolean success = true;

        try
        {
            /* The last image is still in the PBO / staging buffer when the timeline stops. */
            if (this.counter > 0)
            {
                int slotCount = this.pbos != null ? this.pbos.length : (this.gpuStaging != null ? this.gpuStaging.length : 0);

                if (slotCount > 0)
                {
                    this.writePbo((this.pboIndex + slotCount - 1) % slotCount);
                }
            }

            if (this.gameAudio != null)
            {
                this.gameAudio.close();
                this.gameAudio = null;
            }

            this.channel.close();
            this.channel = null;
            success = this.process.waitFor(60L, TimeUnit.SECONDS) && this.process.exitValue() == 0;
        }
        catch (Exception error)
        {
            success = false;
            error.printStackTrace();
        }
        finally
        {
            this.releaseResources();
            this.serverTicks = this.lastServerTicks = 0;
        }

        if (export != null && this.counter == 0)
        {
            try
            {
                export.discard();
            }
            catch (IOException error)
            {
                error.printStackTrace();
            }

            return;
        }

        if (!success)
        {
            this.notifyExportFailure(export != null);
            return;
        }

        if (export != null && this.counter > 0)
        {
            this.finalization = CompletableFuture.runAsync(() ->
            {
                try
                {
                    export.finish();
                }
                catch (Exception error)
                {
                    throw new CompletionException(error);
                }
            });
            this.finalization.whenComplete((result, error) -> Minecraft.getInstance().execute(() ->
            {
                if (error == null)
                {
                    this.onExportComplete();
                }
                else
                {
                    error.printStackTrace();
                    this.notifyExportFailure(true);
                }
            }));
        }
        else if (export == null)
        {
            this.onExportComplete();
        }
    }

    private void releaseResources()
    {
        this.setPlaybackMuted(false);

        if (this.gameAudio != null)
        {
            try
            {
                this.gameAudio.close();
            }
            catch (Exception error)
            {
                error.printStackTrace();
            }

            this.gameAudio = null;
        }

        if (this.pbos != null)
        {
            if (GlState.isOpenGl())
            {
                for (int pbo : this.pbos)
                {
                    GL30.glDeleteBuffers(pbo);
                }
            }
        }

        if (this.gpuFences != null)
        {
            for (int i = 0; i < this.gpuFences.length; i++)
            {
                if (this.gpuFences[i] != null)
                {
                    this.gpuFences[i].close();
                    this.gpuFences[i] = null;
                }
            }
        }

        if (this.gpuStaging != null)
        {
            for (int i = 0; i < this.gpuStaging.length; i++)
            {
                if (this.gpuStaging[i] != null && !this.gpuStaging[i].isClosed())
                {
                    this.gpuStaging[i].close();
                }

                this.gpuStaging[i] = null;
            }
        }

        this.pbos = null;
        this.gpuStaging = null;
        this.gpuFences = null;
        this.textureId = -1;
        MemoryUtil.memFree(this.buffer);
        this.buffer = null;

        try
        {
            if (this.channel != null)
            {
                this.channel.close();
            }
        }
        catch (IOException error)
        {
            error.printStackTrace();
        }

        this.channel = null;

        if (this.process != null)
        {
            this.process.destroy();
            this.process = null;
        }
    }

    private void notifyExportFailure(boolean gameAudio)
    {
        if (UIScreen.getCurrentMenu() != null)
        {
            UIScreen.getCurrentMenu().context.notifyError(gameAudio ? UIKeys.VIDEO_SETTINGS_GAME_AUDIO_ERROR : UIKeys.GENERAL_ERROR);
        }
    }

    private void onExportComplete()
    {
        if (BBSSettings.videoSettings.playSoundAfterExport.get())
        {
            if (BBSModClient.getSounds().play(RENDER_COMPLETE_SOUND) == null)
            {
                UIUtils.playClick(0.5F);
            }
        }

        if (BBSSettings.videoSettings.openFolderAfterExport.get())
        {
            File folder = BBSRendering.getVideoFolder();
            Minecraft.getInstance().execute(() -> UIUtils.openFolder(folder));
        }
    }

    private void writePbo(int index) throws IOException
    {
        if (!GlState.isOpenGl())
        {
            this.writeStagingRenderPearl(index);

            return;
        }

        int packBuffer = GL30.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING);
        GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, this.pbos[index]);
        ByteBuffer mappedBuffer = GL30.glMapBuffer(GL30.GL_PIXEL_PACK_BUFFER, GL30.GL_READ_ONLY);

        try
        {
            if (mappedBuffer == null)
            {
                throw new IOException("Cannot read video frame buffer");
            }

            while (mappedBuffer.hasRemaining())
            {
                this.channel.write(mappedBuffer);
            }
        }
        finally
        {
            if (mappedBuffer != null)
            {
                GL30.glUnmapBuffer(GL30.GL_PIXEL_PACK_BUFFER);
            }

            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, packBuffer);
        }
    }

    private void writeStagingRenderPearl(int index) throws IOException
    {
        if (this.gpuStaging == null || this.gpuStaging[index] == null || this.gpuStaging[index].isClosed())
        {
            throw new IOException("Cannot read video frame staging buffer");
        }

        GpuFence fence = this.gpuFences != null ? this.gpuFences[index] : null;

        if (fence != null)
        {
            try (fence)
            {
                fence.awaitCompletion(GpuFence.NO_TIMEOUT);
            }

            this.gpuFences[index] = null;
        }

        int pixelCount = this.textureWidth * this.textureHeight;

        try (GpuBufferSlice.MappedView mapped = this.gpuStaging[index].map(true, false))
        {
            ByteBuffer src = mapped.data();

            this.buffer.clear();

            for (int i = 0; i < pixelCount; i++)
            {
                int base = i * 4;

                this.buffer.put(src.get(base + 2));
                this.buffer.put(src.get(base + 1));
                this.buffer.put(src.get(base));
            }

            this.buffer.flip();

            while (this.buffer.hasRemaining())
            {
                this.channel.write(this.buffer);
            }
        }
    }

    private void captureTexture(int pbo) throws IOException
    {
        if (!GlState.isOpenGl())
        {
            this.captureTextureRenderPearl(pbo);

            return;
        }

        int texture = GL30.glGetInteger(GL30.GL_TEXTURE_BINDING_2D);
        int packBuffer = GL30.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING);
        int alignment = GL30.glGetInteger(GL30.GL_PACK_ALIGNMENT);
        int rowLength = GL30.glGetInteger(GL30.GL_PACK_ROW_LENGTH);
        int skipPixels = GL30.glGetInteger(GL30.GL_PACK_SKIP_PIXELS);
        int skipRows = GL30.glGetInteger(GL30.GL_PACK_SKIP_ROWS);

        try
        {
            GlState._bindTexture(this.textureId);

            if (GL30.glGetTexLevelParameteri(GL30.GL_TEXTURE_2D, 0, GL30.GL_TEXTURE_WIDTH) != this.textureWidth
                || GL30.glGetTexLevelParameteri(GL30.GL_TEXTURE_2D, 0, GL30.GL_TEXTURE_HEIGHT) != this.textureHeight)
            {
                throw new IOException("Video frame dimensions do not match the export dimensions");
            }

            GL30.glPixelStorei(GL30.GL_PACK_ALIGNMENT, 1);
            GL30.glPixelStorei(GL30.GL_PACK_ROW_LENGTH, 0);
            GL30.glPixelStorei(GL30.GL_PACK_SKIP_PIXELS, 0);
            GL30.glPixelStorei(GL30.GL_PACK_SKIP_ROWS, 0);
            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, this.pbos[pbo]);
            GL30.glGetTexImage(GL30.GL_TEXTURE_2D, 0, GL30.GL_BGR, GL30.GL_UNSIGNED_BYTE, 0L);
        }
        finally
        {
            GlState._bindTexture(texture);
            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, packBuffer);
            GL30.glPixelStorei(GL30.GL_PACK_ALIGNMENT, alignment);
            GL30.glPixelStorei(GL30.GL_PACK_ROW_LENGTH, rowLength);
            GL30.glPixelStorei(GL30.GL_PACK_SKIP_PIXELS, skipPixels);
            GL30.glPixelStorei(GL30.GL_PACK_SKIP_ROWS, skipRows);
        }
    }

    private void captureTextureRenderPearl(int slot) throws IOException
    {
        GpuTexture source = this.textureId > 0 ? GpuTextureRegistry.resolveTexture(this.textureId) : null;

        if (source == null)
        {
            RenderTarget main = Minecraft.getInstance().gameRenderer != null ? Minecraft.getInstance().gameRenderer.mainRenderTarget() : null;

            source = main != null ? main.getColorTexture() : null;
        }

        if (source == null || source.isClosed())
        {
            throw new IOException("Video frame source texture is unavailable");
        }

        if (source.getWidth(0) != this.textureWidth || source.getHeight(0) != this.textureHeight)
        {
            throw new IOException("Video frame dimensions do not match the export dimensions");
        }

        if (this.gpuFences[slot] != null)
        {
            this.gpuFences[slot].close();
            this.gpuFences[slot] = null;
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        encoder.copyTextureToBuffer(source, this.gpuStaging[slot], 0L, 0);
        this.gpuFences[slot] = encoder.createFence();
        encoder.submit();
    }

    /**
     * Record a frame
     */
    public void recordFrame()
    {
        if (!this.recording)
        {
            return;
        }

        /* The frame about to be captured already belongs to the time after the content ended, so it
         * must not reach the video: stop here instead of one frame later */
        if (this.endCondition != null && this.endCondition.getAsBoolean())
        {
            this.stopRecording();

            return;
        }

        try
        {
            int slotCount = this.pbos != null ? this.pbos.length : this.gpuStaging.length;
            int pbo = this.pboIndex;
            int nextPbo = (this.pboIndex + 1) % slotCount;

            this.captureTexture(pbo);

            if (this.counter != 0)
            {
                this.writePbo(nextPbo);
            }

            if (this.gameAudio != null)
            {
                this.gameAudio.recordFrame();
            }

            this.pboIndex = nextPbo;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            boolean capture = this.gameAudio != null;
            this.stopRecording();
            this.notifyExportFailure(capture);

            return;
        }

        this.counter += 1;
    }

    @Override
    public void close()
    {
        this.stopRecording();

        try
        {
            this.finalization.get(60L, TimeUnit.SECONDS);
        }
        catch (Exception error)
        {
            error.printStackTrace();
        }
    }

    /**
     * Toggle recording of the video
     */
    public void toggleRecording(int textureId, int textureWidth, int textureHeight)
    {
        if (this.recording)
        {
            this.stopRecording();
        }
        else
        {
            this.startRecording(null, textureId, textureWidth, textureHeight);
        }

        UIUtils.playClick();
    }
}
