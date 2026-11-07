package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The Gradient mode for the program of the shell: the colors and positions of the gradient as uniforms, and the row that takes a position
 * of the geometry to the coordinate the colors are laid along (so the vertex shader measures it and the fragment shader looks the color up).
 */
public final class OutlineGradientPaint
{
    private OutlineGradientPaint()
    {}

    /**
     * The row of the transform that gives the coordinate of a position of the geometry along the gradient: dotted with the position (and a 1),
     * it is 0 at the bottom of the form and 1 at its top with the gradient not moved. The gradient is placed in the form by its translation
     * (in heights of the form), then rotated around its pivot (in blocks), and the coordinate is the height in its own frame.
     *
     * @param groupToModel the matrix that takes a position of the geometry to the space of the form
     */
    public static Vector4f row(OutlineGradient gradient, ColorBounds bounds, Matrix4f groupToModel)
    {
        float height = (float) bounds.sizeY();

        if (!(height > 1.0E-4F))
        {
            height = 1F;
        }

        Matrix4f placement = new Matrix4f()
            .translate(gradient.tx() * height, gradient.ty() * height, gradient.tz() * height)
            .translate(gradient.px(), gradient.py(), gradient.pz())
            .rotateZ((float) Math.toRadians(gradient.rz()))
            .rotateY((float) Math.toRadians(gradient.ry()))
            .rotateX((float) Math.toRadians(gradient.rx()))
            .translate(-gradient.px(), -gradient.py(), -gradient.pz());

        /* Form to gradient frame, after geometry to form; the row of the height of that frame, measured from the bottom of the form */
        Matrix4f chain = placement.invert().mul(groupToModel);
        Vector4f normal = new Vector4f(0F, 1F / height, 0F, (float) -bounds.minY() / height);

        return chain.transpose().transform(normal);
    }

    /** Sets the uniforms of the gradient on the program of the shell (the mode is the caller's). */
    static void upload(ShaderProgram program, OutlineGradient gradient, ColorBounds bounds, Matrix4f groupToModel)
    {
        float[] positions = new float[8];
        int count = gradient.stops().size();

        for (int i = 0; i < count; i++)
        {
            OutlineGradient.Stop stop = gradient.stops().get(i);
            GlUniform color = program.getUniform("GradientColor" + i);

            positions[i] = stop.position();

            if (color != null)
            {
                color.set((stop.argb() >> 16 & 255) / 255F, (stop.argb() >> 8 & 255) / 255F, (stop.argb() & 255) / 255F, (stop.argb() >>> 24) / 255F);
            }
        }

        set(program, "GradientPos0", positions[0], positions[1], positions[2], positions[3]);
        set(program, "GradientPos1", positions[4], positions[5], positions[6], positions[7]);

        GlUniform number = program.getUniform("GradientCount");

        if (number != null)
        {
            number.set(count);
        }

        Vector4f row = row(gradient, bounds, groupToModel);

        set(program, "GradientRow", row.x, row.y, row.z, row.w);
    }

    private static void set(ShaderProgram program, String name, float x, float y, float z, float w)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }
}
