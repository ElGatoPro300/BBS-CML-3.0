import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.BookScreen;
import net.minecraft.text.Text;

import java.lang.reflect.Field;
import java.util.List;

/** Real client-clock recording through native singleplayer pause, rather than direct capture calls. */
public final class PovWorldClientCheckPausedRecording
{
    private Recorder recorder;
    private Object previousRecorder;
    private Screen previousScreen;
    private Replay target;
    private WorldFilmController observer;
    private Field recorderField;
    private int stage;
    private int elapsed;
    private int clock;
    private int otherClock;
    private int countdown;
    private int deadline;
    private int shutdowns;

    public PovWorldClientCheckPausedRecording()
    {
        FilmEvents.SHUTDOWN.register(controller ->
        {
            if (controller == this.recorder || controller == this.observer)
            {
                this.shutdowns++;
            }
        });
    }

    public void start() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Films films = BBSModClient.getFilms();
        this.previousScreen = client.currentScreen;
        this.recorderField = Films.class.getDeclaredField("recorder");
        this.recorderField.setAccessible(true);
        this.previousRecorder = this.recorderField.get(films);
        Film film = new Film();
        this.target = film.replays.addReplay();
        this.target.pov.enabled.set(true);
        this.recorder = new Recorder(film, Morph.getMorph(client.player).getForm(), 0, 0);
        this.recorder.countdown = 3;
        this.recorderField.set(films, this.recorder);
        Film background = new Film();
        background.setId("pov-paused-recording-observer");
        this.observer = new WorldFilmController(background);
        this.observer.duration = 10000;
        films.add(this.observer);
        this.stage = 0;
        this.deadline = 0;
        client.setScreen(new GameMenuScreen(true));
    }

    private void mark(int stage)
    {
        this.stage = stage;
        this.elapsed = 0;
        this.clock = this.recorder.getTick();
        this.otherClock = this.observer.getTick();
        this.countdown = this.recorder.countdown;
    }

    public boolean step() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        PovWorldClientCheck.require(++this.deadline < 160, "Native paused recording did not finish before its deadline");
        this.elapsed++;
        if (this.stage == 0 && client.isPaused())
        {
            this.mark(1);
        }
        else if (this.stage == 1 && this.elapsed == 12)
        {
            PovWorldClientCheck.require(client.isPaused() && this.recorder.getTick() == this.clock + 12 - this.countdown,
                "Paused menu did not advance the take clock exactly once per client tick after countdown");
            PovWorldClientCheck.require(this.observer.getTick() == this.otherClock,
                "Paused recording advanced another film controller");
            this.target.pov.recordChat.set(false);
            client.setScreen(new BookScreen(new BookScreen.Contents(List.of(Text.literal("Paused recording page")))));
            this.mark(2);
        }
        else if (this.stage == 2 && this.elapsed == 8)
        {
            PovWorldClientCheck.require(client.isPaused() && this.recorder.getTick() == this.clock + 8
                && this.observer.getTick() == this.otherClock, "Paused book recording froze or advanced other film state");
            this.target.pov.enabled.set(false);
            this.mark(3);
        }
        else if (this.stage == 3 && this.elapsed == 6)
        {
            PovWorldClientCheck.require(this.recorder.getTick() == this.clock, "Disabled POV changed the legacy paused recording clock");
            this.target.pov.enabled.set(true);
            this.recorder.countdown = 2;
            this.mark(4);
        }
        else if (this.stage == 4 && this.elapsed == 2)
        {
            PovWorldClientCheck.require(this.recorder.getTick() == this.clock && this.recorder.countdown == 0,
                "Paused countdown captured a frame before it completed");
        }
        else if (this.stage == 4 && this.elapsed == 3)
        {
            PovWorldClientCheck.require(this.recorder.getTick() == this.clock + 1, "Paused countdown did not resume capture");
            client.setScreen(null);
            this.mark(5);
        }
        else if (this.stage == 5 && !client.isPaused())
        {
            this.mark(6);
        }
        else if (this.stage == 6 && this.elapsed == 3)
        {
            PovWorldClientCheck.require(this.recorder.getTick() == this.clock + 3 && this.observer.getTick() == this.otherClock + 3,
                "Closing the paused screen did not resume the normal recording/controller clock");
            this.recorder.pov.merge(this.target);
            PovWorldClientCheck.require(this.target.pov.actions.getClips(PovMenuClip.class).stream()
                .anyMatch(clip -> clip.type.get().equals("game_menu") && clip.duration.get() >= 8),
                "Real paused take saved a one-tick menu");
            PovWorldClientCheck.require(this.target.pov.actions.getClips(PovGuiClip.class).stream()
                .anyMatch(clip -> clip.type.get().equals("minecraft:book") && clip.duration.get() >= 8),
                "Real paused take saved a one-tick book");
            this.restore();
            PovWorldClientCheck.require(this.shutdowns == 2, "World controller/recorder did not each run base shutdown exactly once");
            System.out.println("PASS: actual paused menu/book take clocks, countdown, selective POV, isolated film clocks and normal recording resumption");
            return true;
        }
        return false;
    }

    public void restore() throws Exception
    {
        if (this.recorder != null)
        {
            this.recorderField.set(BBSModClient.getFilms(), this.previousRecorder);
            MinecraftClient.getInstance().setScreen(this.previousScreen);
            BBSModClient.getFilms().remove(this.observer.film.getId());
            this.recorder.shutdown();
            this.recorder = null;
        }
    }
}
