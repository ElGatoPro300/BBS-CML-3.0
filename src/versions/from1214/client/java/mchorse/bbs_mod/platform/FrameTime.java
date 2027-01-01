package mchorse.bbs_mod.platform;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;

/** How far the frame is between two ticks. */
public final class FrameTime
{
    private FrameTime()
    {}

    /** From 0 to 1, and still while the game is paused or its ticks are frozen. */
    public static float partial()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** The same, that goes on when the ticks are frozen in the versions that can freeze them for some entities only. */
    public static float partialUnfrozen()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    /** How many ticks passed since the last frame. */
    public static float ticks()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
    }

    /** What the game gives to who draws over its interface. */
    public static float partial(DeltaTracker given)
    {
        return given.getGameTimeDeltaPartialTick(false);
    }
}
