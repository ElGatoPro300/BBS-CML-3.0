import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.audio.wav.WaveWriter;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Real film button, native audio-clip mixer and encoder, with fixture-owned inputs. */
public final class PovWorldClientCheckEditorExport
{
    private final List<Path> tones = new ArrayList<>();
    private final PovWorldClientCheckEditorRecording recording = new PovWorldClientCheckEditorRecording();
    private boolean pausedDone;
    private BaseType settings;
    private Boolean welcome;
    private Boolean loop;
    private Screen screen;
    private UIDashboard dashboard;
    private UIDashboardPanel previousPanel;
    private UIFilmPanel panel;
    private Film previousFilm;
    private Path folder;
    private long started;
    private int stage;
    private int frames;

    public boolean step(PovWorldClientCheckPausedRecording paused, Replay source) throws Exception
    {
        if (!this.pausedDone)
        {
            if (!paused.step()) return false;
            this.pausedDone = true;
        }
        if (!"1".equals(System.getenv("BBS_POV_CHECK_EDITOR_EXPORT"))) return true;
        if (this.stage == 0)
        {
            this.start(source);
            return false;
        }
        PovWorldClientCheck.require(System.nanoTime() - this.started < 60_000_000_000L,
            "Film editor export did not finish before its deadline; stage=" + this.stage);
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        if (this.stage == 1)
        {
            if (!(MinecraftClient.getInstance().currentScreen instanceof UIScreen)) return false;
            this.panel.preview.recordVideo.callback.accept(this.panel.preview.recordVideo);
            this.stage = 2;
        }
        else if (this.stage == 2 && recorder.isRecording())
        {
            this.stage = 3;
        }
        else if (this.stage == 3 && !recorder.isRecording() && !recorder.isFinalizing())
        {
            this.frames = recorder.getCounter();
            PovWorldClientCheck.require(this.frames == 20, "Film editor export frame count was " + this.frames);
            try (Stream<Path> files = Files.list(this.folder))
            {
                Path movie = files.filter(file -> file.toString().endsWith(".mp4")).findFirst().orElseThrow();
                Files.writeString(this.folder.getParent().resolve("editor-video.txt"), movie.toAbsolutePath().toString());
                Files.writeString(this.folder.getParent().resolve("editor-frames.txt"), Integer.toString(this.frames));
                Files.writeString(this.folder.getParent().resolve("editor-encoder.txt"), FFMpegUtils.getFFMPEG());
            }
            System.out.println("PASS: actual Film editor record-video button, POV camera/hands/HUD and mixed audio clips, " + this.frames + " frames");
            this.stage = 4;
        }
        else if (this.stage == 4 && this.recording.step(this.panel))
        {
            this.restore();
            return true;
        }
        return false;
    }

    private void start(Replay source) throws Exception
    {
        this.started = System.nanoTime();
        this.settings = BBSSettings.videoSettings.toData();
        this.welcome = BBSSettings.welcomeShown.getRuntimeValue();
        this.loop = BBSSettings.editorLoop.getRuntimeValue();
        BBSSettings.welcomeShown.setRuntimeValue(true);
        BBSSettings.editorLoop.setRuntimeValue(false);
        this.screen = MinecraftClient.getInstance().currentScreen;
        this.dashboard = BBSModClient.getDashboard();
        this.previousPanel = this.dashboard.getPanels().panel;
        this.panel = this.dashboard.getPanel(UIFilmPanel.class);
        this.previousFilm = this.panel.getData();
        Film film = new Film();
        film.setId("pov-editor-export-fixture");
        film.resolution.set(1280, 720);
        film.replays.addReplay().fromData(source.toData());
        PovCameraClientClip camera = new PovCameraClientClip();
        camera.selector.set(0);
        camera.duration.set(20);
        film.camera.addClip(camera);
        this.tone(film, 440, 0, 20, 0.2F);
        this.tone(film, 880, 10, 10, 0.4F);
        this.folder = Files.createTempDirectory(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent(), "editor-encoded-");
        ValueVideoSettings video = BBSSettings.videoSettings;
        video.path.set(this.folder.toAbsolutePath().toString());
        video.arguments.set(ValueVideoSettings.DEFAULT_FFMPEG_ARGUMENTS);
        video.audio.set(true);
        video.gameAudio.set(false);
        video.frameRate.set(20);
        video.motionBlur.set(0);
        video.heldFrames.set(1);
        video.width.set(1280);
        video.height.set(720);
        video.delay.set(0F);
        video.openFolderAfterExport.set(false);
        video.playSoundAfterExport.set(false);
        UIScreen.open(this.dashboard);
        this.dashboard.setPanel(this.panel);
        this.panel.fill(film);
        this.panel.setCursor(0);
        this.stage = 1;
    }

    private void tone(Film film, int frequency, int tick, int duration, float volume) throws Exception
    {
        byte[] data = new byte[48000 * 2];
        for (int i = 0; i < 48000; i++)
        {
            short sample = (short) (Math.sin(i * frequency * 2D * Math.PI / 48000D) * 8191D);
            data[i * 2] = (byte) sample;
            data[i * 2 + 1] = (byte) (sample >> 8);
        }
        Files.createDirectories(BBSMod.getAudioFolder().toPath());
        Path file = Files.createTempFile(BBSMod.getAudioFolder().toPath(), "pov-editor-tone-", ".wav");
        this.tones.add(file);
        WaveWriter.write(file.toFile(), new Wave(1, 1, 48000, 16, data));
        AudioClip clip = new AudioClientClip();
        clip.audio.set(Link.assets("audio/" + file.getFileName()));
        clip.tick.set(tick);
        clip.duration.set(duration);
        clip.volume.set(volume);
        film.camera.addClip(clip);
    }

    public void restore() throws Exception
    {
        if (this.settings == null) return;
        this.recording.restore();
        if (this.panel != null)
        {
            this.panel.recorder.stop();
            this.panel.fill(this.previousFilm);
        }
        if (this.dashboard != null && this.previousPanel != null) this.dashboard.setPanel(this.previousPanel);
        MinecraftClient.getInstance().setScreen(this.screen);
        BBSSettings.videoSettings.fromData(this.settings);
        BBSSettings.welcomeShown.setRuntimeValue(this.welcome);
        BBSSettings.editorLoop.setRuntimeValue(this.loop);
        for (Path file : this.tones) Files.deleteIfExists(file);
        this.tones.clear();
        this.settings = null;
    }
}
