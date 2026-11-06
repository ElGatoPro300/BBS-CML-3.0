package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import java.util.function.Supplier;

/** Sets the uniforms of the shell program for the style of a layer, and tells the color the vertices of that layer carry. */
final class OutlineGeometryPaint
{
    /** A texture that is white everywhere: the vanilla program multiplies it by the color of the vertices. */
    static final Identifier WHITE = Identifier.ofVanilla("textures/misc/white.png");

    private OutlineGeometryPaint()
    {}

    /**
     * The color of the vertices when the shell is drawn with a vanilla program, as under a shader pack: that program has none
     * of the uniforms of the own one, so every mode is reduced to one color. The Rainbow is one color that changes with the clock
     * (no gradient), and the Faces mode shows the first side that has some color.
     *
     * @return the color (red, green, blue, alpha) of the vertices, or {@code null} when the layer draws nothing
     */
    static float[] flat(OutlineGeometryStyle style, float opacity)
    {
        int argb = style.color();

        if (style.mode() == OutlineGeometryColorMode.FACES)
        {
            argb = 0;

            for (OutlineFace face : OutlineFace.values())
            {
                if ((style.faces().get(face) >>> 24) > 0)
                {
                    argb = style.faces().get(face);

                    break;
                }
            }
        }

        float alpha = (argb >>> 24) / 255F * opacity;

        if (alpha <= 0F)
        {
            return null;
        }

        if (style.mode() == OutlineGeometryColorMode.RAINBOW)
        {
            float seconds = style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F;
            float hue = (float) (style.rainbowPhase() - Math.floor(style.rainbowPhase())) - seconds * style.rainbowSpeed() * 0.25F;

            return new float[] {rainbow(hue, 0F), rainbow(hue, 2F / 3F), rainbow(hue, 1F / 3F), alpha};
        }

        return new float[] {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, alpha};
    }

    /** One channel of the rainbow: the same function as the shader. */
    private static float rainbow(float hue, float shift)
    {
        float x = hue + shift;
        float fraction = x - (float) Math.floor(x);

        return Math.max(0F, Math.min(1F, Math.abs(fraction * 6F - 3F) - 1F));
    }

    /** The program draws the color of its vertices: the depth pass. */
    static void plain(ShaderProgram program)
    {
        setInt(program, "Mode", 0);
    }

    /**
     * @param opacity       the opacity of the form, which the alpha of the style is multiplied by
     * @param groupToModel  the matrix that takes a position of the geometry to the space of the form, read only with the
     *                      gradient of the rainbow; {@code null} when the geometry has no such space (a mob), and then the
     *                      rainbow has no gradient
     * @return the color (red, green, blue, alpha) the vertices of the layer carry, or {@code null} when the layer draws nothing
     */
    static float[] apply(ShaderProgram program, OutlineGeometryStyle style, float opacity, Supplier<Matrix4f> groupToModel)
    {
        boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
        boolean rainbow = style.mode() == OutlineGeometryColorMode.RAINBOW;

        setInt(program, "Mode", faces ? 1 : rainbow ? 2 : 0);

        if (rainbow)
        {
            /* The rainbow has the color of the shader; the alpha of the main color and the opacity of the form are the draw's */
            float alpha = (style.color() >>> 24) / 255F * opacity;

            if (alpha <= 0F)
            {
                return null;
            }

            boolean gradient = style.rainbowGradient() && groupToModel != null;

            /* The frame of the modifier (it stops when the timeline does and an export is the same every time), or the real clock */
            setFloat(program, "Seconds", style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F);
            setQuad(program, "Rainbow", style.rainbowSpeed(), style.rainbowScale(), gradient ? 1F : 0F, (float) (style.rainbowPhase() - Math.floor(style.rainbowPhase())));

            if (gradient)
            {
                setMatrix(program, "GroupToModel", groupToModel.get());
            }

            return new float[] {1F, 1F, 1F, alpha};
        }

        if (faces)
        {
            /* The sides carry their own colors; the opacity of the form is the alpha of the draw */
            for (OutlineFace face : OutlineFace.values())
            {
                int argb = style.faces().get(face);

                setColor(program, "FaceColor" + face.ordinal(), (argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F);
            }

            return new float[] {1F, 1F, 1F, opacity};
        }

        int argb = style.color();
        float alpha = (argb >>> 24) / 255F * opacity;

        return alpha <= 0F ? null : new float[] {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, alpha};
    }

    private static void setInt(ShaderProgram program, String name, int value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void setFloat(ShaderProgram program, String name, float value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void setQuad(ShaderProgram program, String name, float x, float y, float z, float w)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }

    private static void setMatrix(ShaderProgram program, String name, Matrix4f matrix)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(matrix);
        }
    }

    private static void setColor(ShaderProgram program, String name, float r, float g, float b, float a)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(r, g, b, a);
        }
    }
}
