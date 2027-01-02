package mchorse.bbs_mod.graphics;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** What the drawing has now, to ask for it and put it back. It is set with {@link GlState}. */
public final class DrawState
{
    private static final int BLEND_COLOR = 0x8005;

    private DrawState()
    {}

    public static boolean isCull()
    {
        return GL11.glIsEnabled(GL11.GL_CULL_FACE);
    }

    public static boolean isBlend()
    {
        return GL11.glIsEnabled(GL11.GL_BLEND);
    }

    public static boolean isScissor()
    {
        return GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    }

    public static boolean isPolygonOffset()
    {
        return GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
    }

    public static boolean isDepthWrite()
    {
        return GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    }

    public static int depthFunc()
    {
        return GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    }

    /** Whether the faces that look at the camera are the ones that are not drawn. */
    public static boolean isFrontCulled()
    {
        return GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) == GL11.GL_FRONT;
    }

    public static void cullFront(boolean front)
    {
        GL11.glCullFace(front ? GL11.GL_FRONT : GL11.GL_BACK);
    }

    /** @param mirrored whether what is drawn is mirrored, which turns its faces around */
    public static void cullFront(boolean front, boolean mirrored)
    {
        GL11.glFrontFace(mirrored ? GL11.GL_CW : GL11.GL_CCW);
        cullFront(front);
    }

    public static Faces faces()
    {
        return new Faces(GL11.glGetInteger(GL11.GL_CULL_FACE_MODE), GL11.glGetInteger(GL11.GL_FRONT_FACE));
    }

    public static int[] viewport()
    {
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        return viewport;
    }

    /** The bound target only has a depth. */
    public static void noColors()
    {
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
    }

    /** The color that {@code clear} leaves. */
    public static float[] clearColor()
    {
        float[] color = new float[4];

        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, color);

        return color;
    }

    /** For a draw of a whole picture: nothing of the world keeps a part of it out. */
    public static void plain()
    {
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
    }

    /** The same, for one whose colors have to stay as they are. */
    public static void exact()
    {
        plain();
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        GL11.glDisable(GL11.GL_DITHER);
    }

    /** Leaves one of the textures that are drawn to without anything. */
    public static void clear(int attachment)
    {
        GL30.glClearBufferfv(GL11.GL_COLOR, attachment, new float[] {0F, 0F, 0F, 0F});
    }

    /** Leaves the texture that is drawn to in a color. */
    public static void clear(float red, float green, float blue, float alpha)
    {
        GL30.glClearBufferfv(GL11.GL_COLOR, 0, new float[] {red, green, blue, alpha});
    }

    public static Blend blend()
    {
        float[] color = new float[4];

        GL11.glGetFloatv(BLEND_COLOR, color);

        return new Blend(
            GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
            GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA), color
        );
    }

    /**
     * Mixes what is drawn with the color there is, and leaves the opacity of it.
     *
     * @return the opacity it has to be drawn with
     */
    public static float mix(float amount, float opacity)
    {
        GL14.glBlendColor(0F, 0F, 0F, amount);
        GlState.blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);

        return opacity;
    }

    /** The faces that were drawn, of the two sides. */
    public record Faces(int culled, int front)
    {
        public void restore()
        {
            GL11.glCullFace(this.culled);
            GL11.glFrontFace(this.front);
        }
    }

    /** The mixing of the colors there was. */
    public record Blend(int sourceColor, int destinationColor, int sourceAlpha, int destinationAlpha, float[] color)
    {
        public void restore()
        {
            GlState.blendFuncSeparate(this.sourceColor, this.destinationColor, this.sourceAlpha, this.destinationAlpha);
            GL14.glBlendColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        }
    }
}
