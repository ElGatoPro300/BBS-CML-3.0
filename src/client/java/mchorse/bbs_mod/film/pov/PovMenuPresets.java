package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/** Authored presets retain translation components; detached native widgets never receive input. */
public final class PovMenuPresets
{
    public static void apply(PovMenuClip clip, String type, int width, int height)
    {
        clip.type.set(type);
        clip.canvasWidth.set(width);
        clip.canvasHeight.set(height);
        clip.recorded.set(false);
        clip.sourceOffset.set(0);
        clip.buttons.fromData(new ListType());
        clip.heading.removeAll();
        clip.message.removeAll();
        clip.score.removeAll();
        clip.shade.removeAll();
        clip.shade.insert(0F, type.equals("sleep") ? 0.8F : 1F);
        clip.heading.insert(0F, PovClientText.capture(Text.translatable(type.equals("death") ? "deathScreen.title" : "menu.game")));
        if (type.equals("game_menu"))
        {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null)
            {
                GameMenuScreen screen = new GameMenuScreen(true);
                screen.init(client, width, height);
                int index = 0;
                for (Element element : screen.children())
                {
                    if (element instanceof ClickableWidget widget)
                    {
                        PovMenuCapture.writeButton(clip.button(index++), widget, 0);
                    }
                }
            }
            else
            {
                button(clip, "menu.returnToGame", width / 2 - 100, height / 4 + 48, 200);
                button(clip, "menu.options", width / 2 - 100, height / 4 + 72, 200);
                button(clip, "menu.returnToMenu", width / 2 - 100, height / 4 + 96, 200);
            }
        }
        else if (type.equals("death"))
        {
            button(clip, "deathScreen.respawn", width / 2 - 100, height / 4 + 72, 200);
            button(clip, "deathScreen.titleScreen", width / 2 - 100, height / 4 + 96, 200);
        }
        else if (type.equals("sleep"))
        {
            button(clip, "multiplayer.stopSleeping", width / 2 - 100, height - 40, 200);
        }
    }

    private static void button(PovMenuClip clip, String key, int x, int y, int width)
    {
        ButtonWidget button = ButtonWidget.builder(Text.translatable(key), widget -> {}).dimensions(x, y, width, 20).build();
        PovMenuCapture.writeButton(clip.button(clip.buttons.getList().size()), button, 0);
    }

    private PovMenuPresets()
    {}
}
