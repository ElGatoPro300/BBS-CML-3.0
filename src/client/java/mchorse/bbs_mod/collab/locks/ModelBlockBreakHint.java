package mchorse.bbs_mod.collab.locks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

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

        MinecraftClient client = MinecraftClient.getInstance();

        if (client.inGameHud != null)
        {
            client.inGameHud.setOverlayMessage(Text.translatable("bbs.collab.locks.notify.model_block_locked"), false);
        }
    }

    private ModelBlockBreakHint()
    {}
}
