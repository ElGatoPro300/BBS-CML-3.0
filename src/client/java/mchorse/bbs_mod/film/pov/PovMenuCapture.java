package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuButton;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.mixin.client.PovDeathScreenAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/** Capture only the reference's supported menus. The editor/options screens are excluded. */
public final class PovMenuCapture
{
    private final Clips data;
    private PovMenuClip clip;
    private Screen screen;

    public static void writeButton(PovMenuButton button, AbstractWidget widget, int tick)
    {
        PovRecording.write(button.text, tick, PovClientText.capture(widget.getMessage()));
        PovRecording.write(button.active, tick, widget.active);
        PovRecording.write(button.visible, tick, widget.isVisible());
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

    public void capture(Minecraft client, int tick)
    {
        Screen screen = client.gui.screen();
        int sleep = client.player.getSleepTimer();
        String type = screen instanceof DeathScreen ? "death"
            : screen instanceof InBedChatScreen || sleep > 0 ? "sleep"
            : screen instanceof PauseScreen menu && menu.showsPauseMenu() ? "game_menu" : null;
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
        int width = screen == null ? client.getWindow().getGuiScaledWidth() : screen.width;
        int height = screen == null ? client.getWindow().getGuiScaledHeight() : screen.height;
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
        PovRecording.write(this.clip.cursorX, local, ((MouseAccessor) client.mouseHandler).bbs$getX() / Math.max(1D, client.getWindow().getWidth()));
        PovRecording.write(this.clip.cursorY, local, ((MouseAccessor) client.mouseHandler).bbs$getY() / Math.max(1D, client.getWindow().getHeight()));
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
            for (GuiEventListener element : screen.children())
            {
                if (element instanceof Button widget)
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
