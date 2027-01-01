package mchorse.bbs_mod.audio.capture;

import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Encodes video first, then mixes the completed loopback and optional film tracks. */
public final class GameAudioExport
{
    private final File directory;
    private final File logs;
    private final File filmAudio;
    private final String audioBitrate;
    private final Path gameAudio;
    private Path video;
    private Path output;

    public GameAudioExport(File directory, File logs, File filmAudio, String audioBitrate) throws IOException
    {
        this.directory = directory;
        this.logs = logs;
        this.filmAudio = filmAudio;
        this.audioBitrate = audioBitrate;
        this.gameAudio = Files.createTempFile(directory.toPath(), "game-audio-", ".wav");
    }

    public File getAudioFile()
    {
        return this.gameAudio.toFile();
    }

    public void prepareVideo(List<String> arguments) throws IOException
    {
        int last = arguments.size() - 1;
        String name = arguments.get(last);
        this.output = this.directory.toPath().resolve(name).toAbsolutePath();
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);

        if (extension.equals("png"))
        {
            /* The images can't hold a sound: it goes in a file beside them */
            Path folder = this.directory.toPath().resolve(name.replace('%', '_')).toAbsolutePath().getParent();

            this.output = folder.resolve(folder.getFileName() + ".wav");

            return;
        }

        if (!List.of("mp4", "mov", "mkv", "webm", "avi").contains(extension) || Files.exists(this.output))
        {
            throw new IOException("Game audio requires a new MP4, MOV, MKV, WebM or AVI output file");
        }

        this.video = Files.createTempFile(this.directory.toPath(), "game-audio-video-", "." + extension);
        Files.delete(this.video);
        arguments.set(last, this.video.toString());
    }

    public void finish() throws IOException, InterruptedException
    {
        List<String> arguments = new ArrayList<>(List.of(FFMpegUtils.getFFMPEG(), "-nostdin", "-i", this.gameAudio.toString()));

        if (this.filmAudio != null)
        {
            arguments.addAll(List.of("-i", this.filmAudio.getAbsolutePath()));
        }

        if (this.video != null)
        {
            arguments.addAll(List.of("-i", this.video.toString()));
        }

        if (this.filmAudio != null)
        {
            arguments.addAll(List.of("-filter_complex", "[0:a][1:a]amix=inputs=2:duration=longest:normalize=0[a]", "-map", "[a]"));
        }
        else
        {
            arguments.addAll(List.of("-map", "0:a:0"));
        }

        if (this.video != null)
        {
            arguments.addAll(List.of("-map", this.filmAudio != null ? "2:v:0" : "1:v:0", "-c:v", "copy"));
        }

        String name = this.output.toString().toLowerCase(Locale.ROOT);
        String codec = name.endsWith(".webm") ? "libopus" : name.endsWith(".avi") || name.endsWith(".wav") ? "pcm_s16le" : "aac";
        arguments.addAll(List.of("-c:a", codec));

        /* PCM is not compressed */
        if (!codec.startsWith("pcm"))
        {
            arguments.addAll(List.of("-b:a", this.audioBitrate));
        }

        arguments.addAll(List.of("-shortest", this.output.toString()));
        Path log = this.logs.toPath().resolve(this.gameAudio.getFileName() + ".log");
        Process process = new ProcessBuilder(arguments).directory(this.directory).redirectErrorStream(true).redirectOutput(log.toFile()).start();

        try
        {
            if (!process.waitFor(60L, TimeUnit.SECONDS) || process.exitValue() != 0)
            {
                throw new IOException("Game audio mux failed; see " + log);
            }

            this.discard();
            Files.deleteIfExists(log);
        }
        finally
        {
            process.destroy();
        }
    }

    public void discard() throws IOException
    {
        Files.deleteIfExists(this.gameAudio);

        if (this.video != null)
        {
            Files.deleteIfExists(this.video);
        }
    }
}
