package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.ui.utils.Area;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;

/** The targets of the game, that are made and drawn to. */
public final class RenderTargets
{
    private RenderTargets()
    {}

    /** What is drawn next goes to the target of the game. */
    public static void bindMain()
    {
        Framebuffer.bindMinecraft(Minecraft.getInstance().getMainRenderTarget());
    }

    public static TextureTarget create(int width, int height)
    {
        return new TextureTarget("bbs_offscreen", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
    }

    public static void resize(RenderTarget target, int width, int height)
    {
        target.resize(width, height);
    }

    public static void clear(RenderTarget target)
    {
        Framebuffer.bindMinecraft(target);
        DepthConvention.clearColorAndDepth();
    }

    /** Nothing to do: the picking puts back what was bound before it. */
    public static void backToMain(boolean viewport)
    {}

    /** The number of its picture, for what reads it as a texture. */
    public static int idOf(RenderTarget target)
    {
        return RenderBackend.colorTexture(target);
    }

    /** Goes back to the piece of the interface that is being drawn: the picking already puts it back. */
    public static void backToArea(Area area)
    {}
}
