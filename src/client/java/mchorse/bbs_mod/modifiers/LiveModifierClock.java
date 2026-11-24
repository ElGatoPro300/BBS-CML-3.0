package mchorse.bbs_mod.modifiers;

import net.minecraft.client.MinecraftClient;

/**
 * The clock the modifiers of a live form (a player wearing a form, an entity with a form) run on, in ticks with the partial tick. The
 * Step and the Trail of a live form read the age of the entity that wears it, so the effects (pose, glint, colour, outline) read it too:
 * with the clock of the player they would disagree with them by the difference of the ages of both. It is set for the length of a draw
 * by the morph renderer; outside one (the previews, the inventory) it is the clock of the player. Render thread only.
 */
public final class LiveModifierClock
{
    private static float live = Float.NaN;

    private LiveModifierClock()
    {}

    public static void set(float tick)
    {
        live = tick;
    }

    public static void clear()
    {
        live = Float.NaN;
    }

    /** @return the clock of the live form being drawn, or the one of the player */
    public static float now()
    {
        if (!Float.isNaN(live))
        {
            return live;
        }

        MinecraftClient client = MinecraftClient.getInstance();

        return client.player != null ? client.player.age + client.getRenderTickCounter().getTickProgress(false) : 0F;
    }
}
