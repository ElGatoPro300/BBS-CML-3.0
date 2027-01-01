package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** What happens in the client. */
public final class ClientEvents
{
    private ClientEvents()
    {}

    /** Each time the world of the client has ticked. */
    public static void worldTicked(Runnable listener)
    {
        ClientTickEvents.END_WORLD_TICK.register((world) -> listener.run());
    }

    /** Draws over the interface of the game. */
    public static void hud(HudListener listener)
    {
        HudRenderCallback.EVENT.register((context, tick) -> listener.draw(context, FrameTime.partial(tick)));
    }

    /** Runs what makes items, which cannot be before the game knows what they are made of. */
    public static void itemsReady(Runnable listener)
    {
        listener.run();
    }

    public interface HudListener
    {
        /** @param partial how far the frame is between two ticks */
        void draw(GuiGraphicsExtractor context, float partial);
    }
}
