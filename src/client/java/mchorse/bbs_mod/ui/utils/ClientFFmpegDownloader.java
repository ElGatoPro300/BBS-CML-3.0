package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.ffmpeg.FFmpegInstaller;

import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates background FFmpeg installation and marshals progress/results to the Minecraft client thread.
 */
public final class ClientFFmpegDownloader
{
    private static final double BYTES_PER_MIB = 1024D * 1024D;

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicBoolean running = new AtomicBoolean(false);

    private static IKey formatStageMessage(FFmpegInstaller.Stage stage, long transferred, long total)
    {
        if (stage == FFmpegInstaller.Stage.FETCHING_MANIFEST)
        {
            return UIKeys.WELCOME_FFMPEG_FETCHING;
        }

        if (stage == FFmpegInstaller.Stage.VERIFYING)
        {
            return UIKeys.WELCOME_FFMPEG_VERIFYING;
        }

        if (stage == FFmpegInstaller.Stage.EXTRACTING)
        {
            return UIKeys.WELCOME_FFMPEG_EXTRACTING;
        }

        if (total > 0L)
        {
            int percent = (int) Math.min(100L, (transferred * 100L) / total);

            return UIKeys.WELCOME_FFMPEG_DOWNLOADING.format(percent + "%");
        }

        double mib = transferred / BYTES_PER_MIB;

        return UIKeys.WELCOME_FFMPEG_DOWNLOADING.format(String.format(Locale.ROOT, "%.1f MB", mib));
    }

    private static float computeProgress(FFmpegInstaller.Stage stage, long transferred, long total)
    {
        if (stage != FFmpegInstaller.Stage.DOWNLOADING)
        {
            return stage == FFmpegInstaller.Stage.DONE ? 1F : -1F;
        }

        if (total <= 0L)
        {
            return -1F;
        }

        return Math.min(1F, Math.max(0F, (float) transferred / (float) total));
    }

    private static IKey formatError(IOException exception)
    {
        if (exception instanceof FFmpegInstaller.UnsupportedPlatformException)
        {
            return UIKeys.WELCOME_FFMPEG_UNSUPPORTED_OS;
        }

        String message = exception.getMessage();

        if (message == null || message.isBlank())
        {
            message = exception.getClass().getSimpleName();
        }

        return UIKeys.WELCOME_FFMPEG_DOWNLOAD_FAILED.format(message);
    }

    public boolean isRunning()
    {
        return this.running.get();
    }

    public void cancel()
    {
        this.cancelled.set(true);
    }

    public boolean start(Listener listener)
    {
        if (!this.running.compareAndSet(false, true))
        {
            return false;
        }

        this.cancelled.set(false);

        MinecraftClient client = MinecraftClient.getInstance();
        Path targetDir = FFMpegUtils.getManagedDirectory();

        Thread worker = new Thread(() ->
        {
            try
            {
                Path installed = FFmpegInstaller.install(targetDir, (stage, transferred, total) ->
                {
                    IKey message = formatStageMessage(stage, transferred, total);
                    float progress = computeProgress(stage, transferred, total);

                    client.execute(() -> listener.onProgress(message, progress));
                }, this.cancelled);

                client.execute(() ->
                {
                    this.running.set(false);
                    BBSSettings.videoEncoderPath.set(installed.toAbsolutePath().toString());
                    listener.onSuccess(installed);
                });
            }
            catch (FFmpegInstaller.CancelledException exception)
            {
                client.execute(() ->
                {
                    this.running.set(false);
                    listener.onCancelled();
                });
            }
            catch (IOException exception)
            {
                IKey error = formatError(exception);

                client.execute(() ->
                {
                    this.running.set(false);
                    listener.onError(error);
                });
            }
        }, "BBS FFmpeg downloader");

        worker.setDaemon(true);
        worker.start();

        return true;
    }

    public interface Listener
    {
        void onProgress(IKey status, float progress);

        void onSuccess(Path installedPath);

        void onError(IKey error);

        void onCancelled();
    }
}
