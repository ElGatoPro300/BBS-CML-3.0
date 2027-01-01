package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.shaders.Uniform;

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
        float minY = (float) bounds.minY();
        float height = (float) bounds.sizeY();
        OutlineGradientAnchor anchor = gradient.inherited() ? OutlineGradientAnchor.current() : null;

        if (anchor != null)
        {
            /* A gradient of the owner on a body part: the height and the bottom are the owner's (with the growth of this layer), in the space of the owner */
            float grow = Math.max(0F, (float) (bounds.sizeY() - anchor.self().sizeY()) / 2F);

            height = (float) anchor.owner().sizeY() + 2F * grow;
            minY = (float) anchor.owner().minY() - grow;
            groupToModel = new Matrix4f(anchor.partToOwner()).mul(groupToModel);
        }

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
        Vector4f normal = new Vector4f(0F, gradient.cycles() / height, 0F, -minY * gradient.cycles() / height);

        return chain.transpose().transform(normal);
    }

    /**
     * What gives the vertices of a shell their colors from the gradient, for a program that only reads the color of the vertices (the
     * vanilla one of a shader pack, an effect): the gradient, the row of its coordinate for the matrices of the draw, and the factors of
     * the color.
     *
     * @param opacity   multiplied into the alpha
     * @param tint      multiplies the color (the brightness an effect draws with)
     * @param imageOnly whether the image alone is shown, so the color is white
     */
    public record Vertices(OutlineGradient gradient, Vector4f row, float opacity, float tintR, float tintG, float tintB, boolean imageOnly, boolean byTexture)
    {}

    /** The color of every vertex (four bytes each) of positions given three floats each, by the coordinate of the position along the gradient. */
    public static byte[] vertexColors(Vertices paint, float[] positions)
    {
        int count = positions.length / 3;
        byte[] colors = new byte[count * 4];
        Vector4f row = paint.row();

        for (int i = 0; i < count; i++)
        {
            int argb = paint.gradient().colorAt(row.x * positions[i * 3] + row.y * positions[i * 3 + 1] + row.z * positions[i * 3 + 2] + row.w);

            colors[i * 4] = channel(paint.imageOnly() ? 1F : (argb >> 16 & 255) / 255F * paint.tintR());
            colors[i * 4 + 1] = channel(paint.imageOnly() ? 1F : (argb >> 8 & 255) / 255F * paint.tintG());
            colors[i * 4 + 2] = channel(paint.imageOnly() ? 1F : (argb & 255) / 255F * paint.tintB());
            colors[i * 4 + 3] = channel((argb >>> 24) / 255F * paint.opacity());
        }

        return colors;
    }

    /** The UV of every vertex for the texture of the gradient: the coordinate along the gradient as the u, in the middle of the row. */
    static float[] vertexUv(Vertices paint, float[] positions)
    {
        int count = positions.length / 3;
        float[] uv = new float[count * 2];
        Vector4f row = paint.row();

        for (int i = 0; i < count; i++)
        {
            uv[i * 2] = row.x * positions[i * 3] + row.y * positions[i * 3 + 1] + row.z * positions[i * 3 + 2] + row.w;
            uv[i * 2 + 1] = 0.5F;
        }

        return uv;
    }

    private static byte channel(float value)
    {
        return (byte) Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /** Sets the uniforms of the gradient on the program of the shell (the mode is the caller's). */
    static void upload(CompiledShaderProgram program, OutlineGradient gradient, ColorBounds bounds, Matrix4f groupToModel)
    {
        float[] positions = new float[8];
        int count = gradient.stops().size();

        for (int i = 0; i < count; i++)
        {
            OutlineGradient.Stop stop = gradient.stops().get(i);
            Uniform color = program.getUniform("GradientColor" + i);

            positions[i] = stop.position();

            if (color != null)
            {
                color.setMat2x2((stop.argb() >> 16 & 255) / 255F, (stop.argb() >> 8 & 255) / 255F, (stop.argb() & 255) / 255F, (stop.argb() >>> 24) / 255F);
            }
        }

        set(program, "GradientPos0", positions[0], positions[1], positions[2], positions[3]);
        set(program, "GradientPos1", positions[4], positions[5], positions[6], positions[7]);

        Uniform number = program.getUniform("GradientCount");

        if (number != null)
        {
            number.set(count);
        }

        Vector4f row = row(gradient, bounds, groupToModel);

        set(program, "GradientRow", row.x, row.y, row.z, row.w);
    }

    private static void set(CompiledShaderProgram program, String name, float x, float y, float z, float w)
    {
        Uniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.setMat2x2(x, y, z, w);
        }
    }
}
