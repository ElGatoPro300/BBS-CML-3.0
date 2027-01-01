package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.capture.GameAudioCapture;
import mchorse.bbs_mod.audio.capture.GameAudioExport;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.ui.TransparentFormat;
import mchorse.bbs_mod.settings.values.ui.VideoQuality;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.ui.film.views.PanoramaCapture;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.panorama.PanoramaLayout;
import mchorse.bbs_mod.utils.panorama.PanoramaTag;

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
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import sun.misc.Unsafe;

public class VideoRecorder implements AutoCloseable
{
    private static final Link RENDER_COMPLETE_SOUND = Link.assets("sounds/render_complete.ogg");
    private static final long ENCODER_TIMEOUT_MINUTES = 10L;

    private Process process;
    private WritableByteChannel channel;
    private boolean recording;
    private volatile boolean playbackMuted;
    private boolean muteClipAudio;
    private GameAudioCapture gameAudio;
    private GameAudioExport gameExport;
    /** Track with the audio clips of the film, temporary. */
    private File audioFile;
    private CompletableFuture<Void> finalization = CompletableFuture.completedFuture(null);

    private ByteBuffer buffer;
    private int textureId = -1;
    private int textureWidth;
    private int textureHeight;
    /** Whether the frames are sent with their alpha, as BGRA instead of BGR. */
    private boolean withAlpha;
    private int counter;

    /** Tells that the content being exported is over; checked before every frame is captured. */
    private BooleanSupplier endCondition;

    public int serverTicks;
    public int lastServerTicks;

    /** The six views of a 360° video; it is only open while one is made. */
    public PanoramaCapture getPanorama()
    {
        return this.panorama;
    }

    /** The pictures of a transparent video; it is only open while one is made. */
    public MatteCapture getMatte()
    {
        return this.matte;
    }

    /**
     * With the 360° or the transparent option, begins to draw what they need, so that it is ready when the video starts.
     *
     * @param width the one of the video
     */
    public void prepareCapture(int width)
    {
        if (BBSSettings.videoSettings.getTransparentFormat() != null)
        {
            /* The frames that are mixed into one have to be multiplied by their alpha, or the edges get dark */
            this.matte.open(MatteWorld.of(BBSSettings.videoSettings), BBSRendering.getMotionBlur() > 0);
        }

        if (BBSSettings.videoSettings.panorama.get())
        {
            this.panorama.open(width);
        }
    }

    public boolean isCaptureReady()
    {
        return (!this.panorama.isOpen() || this.panorama.isReady()) && (!this.matte.isOpen() || this.matte.isReady());
    }

    /** Gives up what {@link #prepareCapture(int)} began. */
    public void closeCapture()
    {
        this.panorama.close();
        this.matte.close();
    }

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

    private final PanoramaCapture panorama = new PanoramaCapture();
    private final MatteCapture matte = new MatteCapture();
    /** Where to tell that the video is a 360° one, or {@code null}. */
    private Path panoramaFile;

    private int[] pbos;
    private GpuBuffer[] gpuStaging;
    private GpuFence[] gpuFences;
    private int pboIndex;

    /**
     * Start recording the video using ffmpeg
     *
     * @param filmId film that gives its name to the video; null to name it by the date
     * @param audioFile temporary track of the film, or null; once the recording starts, the recorder deletes it at the end
     */
    public void startRecording(String filmId, File audioFile, int textureId, int width, int height)
    {
        if (this.recording || this.isFinalizing())
        {
            return;
        }

        this.prepareCapture(width);

        TransparentFormat transparent = this.matte.isOpen() ? BBSSettings.videoSettings.getTransparentFormat() : null;

        PanoramaLayout layout = this.panorama.getLayout();

        if (layout != null)
        {
            textureId = this.panorama.getTexture();
            width = layout.sheetWidth();
            height = layout.sheetHeight();
        }
        else if (transparent != null && this.matte.isReady() && !this.matte.hasFailed())
        {
            textureId = this.matte.getTexture().id;
        }

        this.withAlpha = transparent != null;
        this.panoramaFile = null;
        this.counter = 0;
        this.muteClipAudio = BBSSettings.editorMuteRenderAudioClips.get();
        this.textureId = textureId;
        this.textureWidth = width;
        this.textureHeight = height;

        int size = width * height * (transparent == null ? 3 : 4);

        if (this.buffer == null)
        {
            this.buffer = MemoryUtil.memAlloc(size);
        }

        try
        {
            File movies = BBSRendering.getVideoFolder();

            movies.mkdirs();

            VideoQuality quality = BBSSettings.videoSettings.getQuality();
            boolean keepLog = BBSSettings.videoEncoderLog.get();
            File logs = keepLog ? new File(movies, "logs") : BBSMod.getRuntimePath("video.log").getAbsoluteFile().getParentFile();

            logs.mkdirs();

            if (BBSSettings.videoSettings.gameAudio.get())
            {
                this.gameExport = new GameAudioExport(movies, logs, audioFile, quality.audioBitrate);
            }

            if (transparent != null && (this.matte.hasFailed() || !this.matte.isReady()))
            {
                throw new IOException("The transparent picture couldn't be drawn");
            }

            boolean filmAudio = audioFile != null && this.gameExport == null;
            String params = filmAudio ? BBSSettings.videoSettings.argumentsAudio.get() : BBSSettings.videoSettings.arguments.get();

            if (transparent != null)
            {
                params = transparent.getArguments(filmAudio, quality);
            }

            StringBuilder filters = new StringBuilder("vflip");
            float frameRate = (float) BBSRendering.getVideoFrameRate();

            int motionBlur = BBSRendering.getMotionBlur();

            if (transparent != null && motionBlur > 0)
            {
                filters.append(TransparentFormat.MIX_BEGIN);
            }

            for (int i = 0; i < motionBlur; i++)
            {
                filters.append(",tblend=all_mode=average,framestep=2");
            }

            if (transparent != null && motionBlur > 0)
            {
                filters.append(TransparentFormat.MIX_END);
            }

            if (layout != null)
            {
                filters.append(',').append(layout.filter());
            }

            Map<String, String> variables = new HashMap<>();

            variables.put("%WIDTH%", String.valueOf(width));
            variables.put("%HEIGHT%", String.valueOf(height));
            variables.put("%FPS%", String.valueOf(frameRate));
            variables.put("%FILTERS%", filters.toString());
            variables.put("%CRF%", String.valueOf(quality.crf));
            variables.put("%AUDIO_BITRATE%", quality.audioBitrate);

            if (audioFile != null)
            {
                variables.put("%AUDIO_TRACK%", audioFile.getAbsolutePath());
            }

            String filmName = VideoOutput.getFilmName(filmId);
            VideoOutput output = VideoOutput.create(movies, filmName.isEmpty() ? StringUtils.createTimestampFilename() : filmName, params, variables);

            List<String> args = new ArrayList<>();
            String encoder = FFMpegUtils.getFFMPEG();

            args.add(encoder);
            args.addAll(output.arguments);

            if (layout != null)
            {
                this.panoramaFile = movies.getAbsoluteFile().toPath().resolve(args.get(args.size() - 1));
            }

            if (this.gameExport != null)
            {
                this.gameExport.prepareVideo(args);
            }

            /* The images of a sequence have a folder of their own, which the encoder doesn't make */
            File parent = movies.getAbsoluteFile().toPath().resolve(args.get(args.size() - 1).replace('%', '_')).toFile().getParentFile();

            if (parent != null)
            {
                parent.mkdirs();
            }

            System.out.println("Recording video with following arguments: " + args);

            this.pboIndex = 0;

            GpuDevice device = RenderSystem.getDevice();
            int rgbaSize = Math.multiplyExact(Math.multiplyExact(width, height), 4);

            this.gpuStaging = new GpuBuffer[2];
            this.gpuFences = new GpuFence[2];

            for (int i = 0; i < 2; i++)
            {
                int slot = i;

                this.gpuStaging[i] = device.createBuffer(() -> "bbs:video_staging_" + slot, GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, rgbaSize);
            }

            ProcessBuilder builder = new ProcessBuilder(args);

            builder.directory(movies.getAbsoluteFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(new File(logs, keepLog ? output.name.concat(".log") : "video.log"));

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

            this.audioFile = audioFile;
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
            this.closeCapture();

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

    public void setEndCondition(BooleanSupplier endCondition)
    {
        this.endCondition = endCondition;
    }

    /**
     * Stops capturing. The encoder ends the file in the background, see {@link #isFinalizing()} and {@link #whenFinalized(Runnable)}.
     */
    public void stopRecording()
    {
        if (!this.recording)
        {
            return;
        }

        this.recording = false;
        this.endCondition = null;

        Process encoder = this.process;
        GameAudioExport export = this.gameExport;
        File audio = this.audioFile;
        Path panoramaFile = this.panoramaFile;
        boolean empty = export != null && this.counter == 0;
        boolean captured = false;

        this.gameExport = null;
        this.audioFile = null;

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

            /* From here the encoder is not a resource of the recording: it has to end the file */
            this.process = null;
            captured = true;
        }
        catch (Exception error)
        {
            error.printStackTrace();
        }
        finally
        {
            this.releaseResources();
            this.closeCapture();
            this.serverTicks = this.lastServerTicks = 0;
        }

        boolean complete = captured;

        this.finalization = CompletableFuture.runAsync(() -> this.finalizeVideo(encoder, export, audio, panoramaFile, complete, empty));
        this.finalization.whenComplete((result, error) -> Minecraft.getInstance().execute(() ->
        {
            if (error != null)
            {
                error.printStackTrace();
                this.notifyExportFailure(export != null);
            }
            else if (!empty)
            {
                this.onExportComplete();
            }
        }));
    }

    /** Runs out of the client thread, so the game doesn't freeze while the encoder ends. */
    private void finalizeVideo(Process encoder, GameAudioExport export, File audio, Path panoramaFile, boolean captured, boolean empty)
    {
        try
        {
            boolean ended = encoder.waitFor(ENCODER_TIMEOUT_MINUTES, TimeUnit.MINUTES);

            if (empty)
            {
                export.discard();

                return;
            }

            if (!captured || !ended || encoder.exitValue() != 0)
            {
                throw new IOException("The encoder did not complete the video");
            }

            if (export != null)
            {
                export.finish();
            }

            if (panoramaFile != null && PanoramaTag.isSupported(panoramaFile) && Files.exists(panoramaFile))
            {
                PanoramaTag.write(panoramaFile);
            }
        }
        catch (Exception error)
        {
            throw new CompletionException(error);
        }
        finally
        {
            encoder.destroy();

            /* It was only made to be put in the video */
            if (audio != null && !audio.delete())
            {
                audio.deleteOnExit();
            }
        }
    }

    /** Runs the given code on the client thread once the last video is written, or right away if there is none pending. */
    public void whenFinalized(Runnable runnable)
    {
        this.finalization.whenComplete((result, error) -> Minecraft.getInstance().execute(runnable));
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
        this.writeStagingRenderPearl(index);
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

                if (this.withAlpha)
                {
                    this.buffer.put(src.get(base + 3));
                }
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
        this.captureTextureRenderPearl(pbo);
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
            if (this.panorama.hasFailed())
            {
                throw new IOException("The 360° picture couldn't be drawn");
            }

            if (this.matte.hasFailed())
            {
                throw new IOException("The transparent picture couldn't be drawn");
            }

            int slotCount = this.gpuStaging.length;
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
            this.startRecording(null, null, textureId, textureWidth, textureHeight);
        }

        UIUtils.playClick();
    }
}
