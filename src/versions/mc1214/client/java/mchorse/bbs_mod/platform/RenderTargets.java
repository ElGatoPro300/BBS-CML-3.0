package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;

import net.minecraft.client.Minecraft;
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

    /** What is drawn next goes to the target of the game. */
    public static void bindMain()
    {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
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

    /** After a picking, which leaves its own bound. */
    public static void backToMain(boolean viewport)
    {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(viewport);
    }

    public static int depthOf(RenderTarget target)
    {
        return target.getDepthTextureId();
    }

    public static int idOf(RenderTarget target)
    {
        return target.frameBufferId;
    }

    /** Goes back to the piece of the interface that is being drawn. */
    public static void backToArea(Area area)
    {
        backToMain(false);
        UIUtils.viewportArea(area);
    }
}
