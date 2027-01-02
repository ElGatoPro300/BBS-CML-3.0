package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** What happens in the client. */
public final class ClientEvents
{
    private ClientEvents()
    {}

    /** Each time the world of the client has ticked. */
    public static void worldTicked(Runnable listener)
    {
        ClientTickEvents.END_LEVEL_TICK.register((world) -> listener.run());
    }

    /** Draws over the interface of the game. */
    public static void hud(HudListener listener)
    {
        HudElementRegistry.addLast(Ids.of(BBSMod.MOD_ID, "hud"), (context) -> listener.draw(context, FrameTime.partial(Minecraft.getInstance().getDeltaTracker())));
    }

    /** Runs what makes items, which cannot be before the game knows what they are made of. */
    public static void itemsReady(Runnable listener)
    {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> listener.run());
    }

    public interface HudListener
    {
        /** @param partial how far the frame is between two ticks */
        void draw(GuiGraphicsExtractor context, float partial);
    }
}
