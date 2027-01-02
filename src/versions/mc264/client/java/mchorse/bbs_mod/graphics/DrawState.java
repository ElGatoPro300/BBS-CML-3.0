package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Minecraft;

import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

/** What the drawing has now, to ask for it and put it back. It is set with {@link GlState}. */
public final class DrawState
{
    private DrawState()
    {}

    public static boolean isCull()
    {
        return GlState.isCullEnabled();
    }

    public static boolean isBlend()
    {
        return !Boolean.FALSE.equals(GlState.getBlendEnabledOverride());
    }

    public static boolean isScissor()
    {
        return GlState.isScissorEnabled();
    }

    public static boolean isPolygonOffset()
    {
        return Boolean.TRUE.equals(GlState.getPolygonOffsetEnabled());
    }

    public static boolean isDepthWrite()
    {
        return !Boolean.FALSE.equals(GlState.getDepthWriteOverride());
    }

    /** @return -1 when each pipeline says its own, which {@link GlState#depthFunc(int)} takes as that */
    public static int depthFunc()
    {
        CompareOp function = GlState.getDepthFuncOverride();

        return function == null ? -1 : switch (function)
        {
            case NEVER_PASS -> 0x200;
            case LESS_THAN -> 0x201;
            case EQUAL -> 0x202;
            case LESS_THAN_OR_EQUAL -> 0x203;
            case GREATER_THAN -> 0x204;
            case NOT_EQUAL -> 0x205;
            case GREATER_THAN_OR_EQUAL -> 0x206;
            case ALWAYS_PASS -> 0x207;
        };
    }

    /** Whether the faces that look at the camera are the ones that are not drawn. */
    public static boolean isFrontCulled()
    {
        return GlState.isFrontFaceCulled();
    }

    public static void cullFront(boolean front)
    {
        GlState.setFrontFaceCulled(front);
    }

    /** @param mirrored whether what is drawn is mirrored, which turns its faces around */
    public static void cullFront(boolean front, boolean mirrored)
    {
        cullFront(front != mirrored);
    }

    public static Faces faces()
    {
        return new Faces(isFrontCulled());
    }

    public static int[] viewport()
    {
        if (GlState.hasViewport())
        {
            return GlState.getViewport();
        }

        Window window = Minecraft.getInstance().getWindow();

        return new int[] {0, 0, window.getWidth(), window.getHeight()};
    }

    /** Nothing to do: a target has the textures that were given to it. */
    public static void noColors()
    {}

    /** The color that {@code clear} leaves. */
    public static float[] clearColor()
    {
        return GlState.getClearColor();
    }

    /** Nothing to do: each pipeline says all that it needs. */
    public static void plain()
    {}

    /** Nothing to do: each pipeline says all that it needs. */
    public static void exact()
    {}

    /** Leaves one of the textures that are drawn to without anything. */
    public static void clear(int attachment)
    {
        clear(attachment, new Vector4f());
    }

    /** Leaves the texture that is drawn to in a color. */
    public static void clear(float red, float green, float blue, float alpha)
    {
        clear(0, new Vector4f(red, green, blue, alpha));
    }

    private static void clear(int attachment, Vector4f color)
    {
        GpuDevice device = RenderSystem.tryGetDevice();
        Framebuffer target = Framebuffer.current();

        if (device == null || target == null)
        {
            return;
        }

        int index = 0;

        for (Texture texture : target.textures)
        {
            if (!texture.getFormat().isColor() || index++ != attachment)
            {
                continue;
            }

            GpuTexture gpu = texture.getGpuTexture();

            if (gpu != null && !gpu.isClosed())
            {
                device.createCommandEncoder().clearColorTexture(gpu, color);
            }

            return;
        }
    }

    public static Blend blend()
    {
        return new Blend(GlState.getBlendFunctionOverride());
    }

    /**
     * Mixes what is drawn with the color there is, and leaves the opacity of it. The pipelines have no constant to mix with: the opacity of
     * what is drawn says how much.
     *
     * @return the opacity it has to be drawn with
     */
    public static float mix(float amount, float opacity)
    {
        GlState.blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE);

        return amount;
    }

    /** The faces that were drawn, of the two sides. */
    public record Faces(boolean frontCulled)
    {
        public void restore()
        {
            cullFront(this.frontCulled);
        }
    }

    /** The mixing of the colors there was. */
    public record Blend(BlendFunction function)
    {
        public void restore()
        {
            GlState.setBlendFunctionOverride(this.function);
        }
    }
}
