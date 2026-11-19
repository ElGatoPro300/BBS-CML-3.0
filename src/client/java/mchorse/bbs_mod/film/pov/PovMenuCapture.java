package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuButton;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.mixin.client.PovDeathScreenAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;

/** Capture only the reference's supported menus. The editor/options screens are excluded. */
public final class PovMenuCapture
{
    private final Clips data;
    private PovMenuClip clip;
    private Screen screen;

    public static void writeButton(PovMenuButton button, ClickableWidget widget, int tick)
    {
        PovRecording.write(button.text, tick, PovClientText.capture(widget.getMessage()));
        PovRecording.write(button.active, tick, widget.active);
        PovRecording.write(button.visible, tick, widget.visible);
        PovRecording.write(button.x, tick, (double) widget.getX());
        PovRecording.write(button.y, tick, (double) widget.getY());
        PovRecording.write(button.width, tick, (double) widget.getWidth());
        PovRecording.write(button.height, tick, (double) widget.getHeight());
    }

    public PovMenuCapture(Clips data)
    {
        this.data = data;
    }

    public void reset()
    {
        this.clip = null;
        this.screen = null;
    }

    public void capture(MinecraftClient client, int tick)
    {
        Screen screen = client.currentScreen;
        int sleep = client.player.getSleepTimer();
        String type = screen instanceof DeathScreen ? "death"
            : screen instanceof SleepingChatScreen || sleep > 0 ? "sleep"
            : screen instanceof GameMenuScreen menu && menu.shouldShowMenu() ? "game_menu" : null;
        if (type == null)
        {
            if (this.clip != null && this.clip.type.get().equals("sleep"))
            {
                int local = tick - this.clip.tick.get();
                PovRecording.write(this.clip.shade, local, 0F);
                PovRecording.write(this.clip.cursorVisible, local, false);
                this.clip.duration.set(local + 1);
                for (PovMenuButton button : this.clip.buttons.getList())
                {
                    PovRecording.write(button.visible, local, false);
                }
            }
            this.reset();
            return;
        }
        int width = screen == null ? client.getWindow().getScaledWidth() : screen.width;
        int height = screen == null ? client.getWindow().getScaledHeight() : screen.height;
        boolean wakeTail = type.equals("sleep") && screen == null && this.clip != null && this.clip.type.get().equals("sleep");
        if (this.clip == null || !this.clip.type.get().equals(type) || !wakeTail && this.screen != screen
            || this.clip.canvasWidth.get() != width || this.clip.canvasHeight.get() != height)
        {
            this.clip = new PovMenuClip();
            this.clip.recorded.set(true);
            this.clip.type.set(type);
            this.clip.tick.set(tick);
            this.clip.canvasWidth.set(width);
            this.clip.canvasHeight.set(height);
            this.data.addClip(this.clip);
        }
        this.screen = screen;
        int local = tick - this.clip.tick.get();
        this.clip.duration.set(local + 1);
        this.clip.layer.set(this.data.findFreeLayer(this.clip));
        PovRecording.write(this.clip.shade, local, type.equals("sleep")
            ? PovMenuClip.sleepOpacity(sleep) : 1F);
        PovRecording.write(this.clip.cursorVisible, local, screen != null);
        PovRecording.write(this.clip.cursorX, local, client.mouse.getX() / Math.max(1D, client.getWindow().getWidth()));
        PovRecording.write(this.clip.cursorY, local, client.mouse.getY() / Math.max(1D, client.getWindow().getHeight()));
        if (screen != null)
        {
            PovRecording.write(this.clip.heading, local, PovClientText.capture(screen.getTitle()));
        }
        if (screen instanceof DeathScreen death)
        {
            PovDeathScreenAccessor source = (PovDeathScreenAccessor) death;
            PovRecording.write(this.clip.message, local, PovClientText.capture(source.bbs$getPovDeathMessage()));
            PovRecording.write(this.clip.score, local, PovClientText.capture(source.bbs$getPovScoreText()));
        }
        int index = 0;
        if (screen != null)
        {
            for (Element element : screen.children())
            {
                if (element instanceof ButtonWidget widget)
                {
                    writeButton(this.clip.button(index++), widget, local);
                }
            }
        }
        for (int i = index; i < this.clip.buttons.getList().size(); i++)
        {
            PovRecording.write(this.clip.button(i).visible, local, false);
        }
    }

}
