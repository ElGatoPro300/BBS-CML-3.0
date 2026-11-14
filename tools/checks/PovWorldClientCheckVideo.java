import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Runs the real encoder against the resized world target without changing user export preferences. */
public final class PovWorldClientCheckVideo
{
    private BaseType settings;
    private Path folder;
    private long started;
    private boolean stopping;

    public boolean enabled()
    {
        return "1".equals(System.getenv("BBS_POV_CHECK_ENCODE"));
    }

    private void pressVideoKey()
    {
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(BBSModClient.getKeyRecordVideo());
        if (key.getCategory() == InputUtil.Type.MOUSE)
        {
            KeyBinding.onKeyPressed(key);
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        int code = key.getCategory() == InputUtil.Type.SCANCODE ? GLFW.GLFW_KEY_UNKNOWN : key.getCode();
        int scan = key.getCategory() == InputUtil.Type.SCANCODE ? key.getCode() : 0;
        client.keyboard.onKey(client.getWindow().getHandle(), code, scan, GLFW.GLFW_PRESS, 0);
        client.keyboard.onKey(client.getWindow().getHandle(), code, scan, GLFW.GLFW_RELEASE, 0);
    }

    public void start() throws Exception
    {
        if (!this.enabled())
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
        video.width.set(1280);
        video.height.set(720);
        video.delay.set(0F);
        video.openFolderAfterExport.set(false);
        video.playSoundAfterExport.set(false);
        this.started = System.nanoTime();
        this.stopping = false;
        this.pressVideoKey();
    }

    public boolean ready(PovWorldClientCheck.Capture capture) throws Exception
    {
        if (this.settings == null)
        {
            return true;
        }
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        PovWorldClientCheck.require(System.nanoTime() - this.started < 20_000_000_000L, "Native encoder frame deadline expired");
        if (this.stopping)
        {
            return !recorder.isRecording() && !BBSModClient.isVideoExportDelayPending();
        }
        if (recorder.isRecording() && recorder.getCounter() >= 8)
        {
            capture.save("export-scene-only");
            this.pressVideoKey();
            this.stopping = true;
        }
        return false;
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
            System.out.println("PASS: native F4 start/stop, resized-world video encoding, final PBO flush and output stream; frames=" + recorder.getCounter());
        }
        this.restore();
    }

    public void restore()
    {
        if (this.settings != null)
        {
            while (BBSModClient.getKeyRecordVideo().wasPressed())
            {
                /* Consume pending export requests before restoring user settings. */
            }
            BBSModClient.getVideoRecorder().stopRecording();
            BBSSettings.videoSettings.fromData(this.settings);
            this.settings = null;
        }
    }
}
