import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.VideoRecorder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Runs the real encoder against the resized world target without changing user export preferences. */
public final class PovWorldClientCheckVideo
{
    private BaseType settings;
    private Path folder;
    private long started;

    public void start() throws Exception
    {
        if (!"1".equals(System.getenv("BBS_POV_CHECK_ENCODE")))
        {
            return;
        }
        ValueVideoSettings video = BBSSettings.videoSettings;
        this.settings = video.toData();
        this.folder = Files.createTempDirectory(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent(), "encoded-");
        video.path.set(this.folder.toAbsolutePath().toString());
        video.arguments.set(ValueVideoSettings.DEFAULT_FFMPEG_ARGUMENTS);
        video.gameAudio.set(false);
        video.audio.set(false);
        video.frameRate.set(20);
        video.motionBlur.set(0);
        video.heldFrames.set(1);
        video.openFolderAfterExport.set(false);
        video.playSoundAfterExport.set(false);
        BBSModClient.getVideoRecorder().startRecording(null, BBSRendering.getTexture().id, 1280, 720);
        this.started = System.nanoTime();
        PovWorldClientCheck.require(BBSModClient.getVideoRecorder().isRecording(), "Native encoder did not start");
    }

    public boolean ready()
    {
        if (this.settings == null)
        {
            return true;
        }
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        PovWorldClientCheck.require(recorder.isRecording(), "Native encoder stopped before the frame budget");
        PovWorldClientCheck.require(System.nanoTime() - this.started < 20_000_000_000L, "Native encoder frame deadline expired");
        return recorder.getCounter() >= 8;
    }

    public void stop() throws Exception
    {
        if (this.settings == null)
        {
            return;
        }
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        recorder.stopRecording();
        PovWorldClientCheck.require(recorder.getCounter() >= 8, "Native world encoder captured too few frames");
        try (Stream<Path> files = Files.list(this.folder))
        {
            Path output = files.filter(file -> file.toString().endsWith(".mp4")).findFirst().orElseThrow();
            PovWorldClientCheck.require(Files.size(output) > 1000L, "Native encoder produced an empty stream");
            Files.writeString(this.folder.getParent().resolve("encoded-video.txt"), output.toAbsolutePath().toString());
            Files.writeString(this.folder.getParent().resolve("encoded-frames.txt"), Integer.toString(recorder.getCounter()));
            Files.writeString(this.folder.getParent().resolve("encoded-encoder.txt"), FFMpegUtils.getFFMPEG());
            System.out.println("PASS: native resized-world video encoding, final PBO flush and output stream; frames=" + recorder.getCounter());
        }
        this.restore();
    }

    public void restore()
    {
        if (this.settings != null)
        {
            BBSModClient.getVideoRecorder().stopRecording();
            BBSSettings.videoSettings.fromData(this.settings);
            this.settings = null;
        }
    }
}
