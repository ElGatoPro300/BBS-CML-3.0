package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.LevelRenderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;

/** The targets of the game, where a scene is drawn apart. */
public final class RenderTargets
{
    private RenderTargets()
    {}

    /** Whether a layer of the game binds its own target when it is drawn, over the one that was bound. */
    public static boolean areBoundByLayers()
    {
        return true;
    }

    public static TextureTarget create(int width, int height)
    {
        return new TextureTarget(width, height, true);
    }

    public static void resize(RenderTarget target, int width, int height)
    {
        target.resize(width, height);
    }

    public static void clear(RenderTarget target)
    {
        target.clear();
    }

    /** @param mask the buffers of OpenGL to clear */
    public static void clear(int mask)
    {
        RenderSystem.clear(mask);
    }

    /** Where the outlines of the entities that glow are drawn. */
    public static RenderTarget outlines(LevelRenderer renderer)
    {
        return renderer.entityOutlineTarget();
    }
}
