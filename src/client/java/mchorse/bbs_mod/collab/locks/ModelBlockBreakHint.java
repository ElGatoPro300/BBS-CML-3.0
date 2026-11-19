package mchorse.bbs_mod.collab.locks;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Action-bar notice when a player tries to break a locked model block.
 */
public final class ModelBlockBreakHint
{
    private static final long COOLDOWN_MS = 1000L;

    private static long lastAt;

    public static void showLocked()
    {
        long now = System.currentTimeMillis();

        if (now - lastAt < COOLDOWN_MS)
        {
            return;
        }

        lastAt = now;

        Minecraft client = Minecraft.getInstance();

        if (client.gui != null)
        {
            client.gui.hud.setOverlayMessage(Component.translatable("bbs.collab.locks.notify.model_block_locked"), false);
        }
    }

    private ModelBlockBreakHint()
    {}
}
