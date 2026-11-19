import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SleepingChatScreen;
import net.minecraft.text.Text;

import java.util.List;

/** Native menu capture and rendered-frame checks share the main world's resources. */
public final class PovWorldClientCheckMenus
{
    public void prepare(MinecraftClient client, Replay source)
    {
        Replay recorded = new Replay("menu-capture");
        recorded.pov.enabled.set(true);
        recorded.pov.recordChat.set(false);
        recorded.pov.recordToasts.set(false);
        PovCapture take = new PovCapture(recorded);
        Screen previous = client.currentScreen;
        try
        {
            client.setScreen(new GameMenuScreen(true));
            take.capture(0);
            DeathScreen death = new DeathScreen(Text.literal("POV death fixture"), false);
            client.setScreen(death);
            take.capture(1);
            for (int i = 0; i < 20; i++)
            {
                death.tick();
            }
            take.capture(21);
            client.setScreen(new SleepingChatScreen());
            take.capture(22);
            client.setScreen(null);
            take.capture(23);
            take.merge(recorded);
            List<PovMenuClip> menus = recorded.pov.actions.getClips(PovMenuClip.class);
            PovWorldClientCheck.require(menus.size() == 3 && !menus.getFirst().buttons.getList().isEmpty(), "Actual pause/death/sleep screens were not captured");
            PovWorldClientCheck.require(!menus.get(1).button(0).active.interpolate(0F, true) && menus.get(1).button(0).active.interpolate(20F, false),
                "Death button activation must be saved instead of depending on the live player's death state");
            PovWorldClientCheck.require(menus.get(2).buttons.getList().size() == 1, "Sleep menus must not turn the chat input field into a button");
            for (PovMenuClip menu : menus)
            {
                menu.tick.set(0);
                menu.duration.set(1000);
                menu.enabled.set(false);
                menu.layer.set(source.pov.actions.findFreeLayer(menu));
                if (menu.type.get().equals("sleep"))
                {
                    menu.shade.removeAll();
                    menu.shade.insert(0F, 0.8F);
                    menu.button(0).visible.removeAll();
                    menu.button(0).visible.insert(0F, true);
                }
                source.pov.actions.addClip(menu);
            }
            System.out.println("PASS: actual pause/death/sleep capture, rich widgets and delayed death buttons");
        }
        finally
        {
            client.setScreen(previous);
        }
    }

    public void steps(int tick, Replay source, PovWorldClientCheck.Capture capture) throws Exception
    {
        boolean iris = tick >= 180 && tick <= 186;
        if (!iris && (tick < 103 || tick > 109))
        {
            return;
        }
        int step = tick - (iris ? 180 : 103);
        List<PovMenuClip> menus = source.pov.actions.getClips(PovMenuClip.class);
        if (step == 0)
        {
            menus.getFirst().enabled.set(true);
        }
        else if (step % 2 == 0)
        {
            int index = step / 2 - 1;
            capture.save("menu-" + menus.get(index).type.get() + (iris ? "-iris" : "-vanilla"));
            menus.get(index).enabled.set(false);
            if (index < 2)
            {
                menus.get(index + 1).enabled.set(true);
            }
        }
    }

}
