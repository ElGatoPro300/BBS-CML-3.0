package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.Minecraft;

/** How far the frame is between two ticks. */
public final class FrameTime
{
    private FrameTime()
    {}

    /** From 0 to 1, and still while the ticks are frozen. */
    public static float partial()
    {
        return Minecraft.getInstance().getFrameTime();
    }

    /** The same, that goes on when the ticks are frozen in the versions that can freeze them for some entities only. */
    public static float partialUnfrozen()
    {
        return Minecraft.getInstance().getFrameTime();
    }

    /** How many ticks passed since the last frame. */
    public static float ticks()
    {
        return Minecraft.getInstance().getDeltaFrameTime();
    }

    /** What the game gives to who draws over its interface. */
    public static float partial(float given)
    {
        return given;
    }

    public static float partial(WorldRenderContext context)
    {
        return context.tickDelta();
    }

    public static float partialUnfrozen(WorldRenderContext context)
    {
        return context.tickDelta();
    }
}
