package mchorse.bbs_mod.utils.keyframes.texture;

import org.joml.Matrix4f;

/**
 * What the wave of a dissipation crosses for one texture.
 *
 * @param model    the id of the model whose surface it crosses, or {@code null} for the plane of the image
 * @param material which faces of the model: {@code null} for all of them, empty for the ones with no material, else the name of
 *                 a material
 * @param toSpace  takes a position of the model to the space the origin is in, or {@code null} for the box of the model itself;
 *                 not to be changed once given
 * @param reach    the distance in that space the wave covers from its start to its end, or {@code 0} for the diagonal of the
 *                 box, which is what the tweens of the texture track take
 * @param flat     the quad of a flat form that crosses a shared wave, or {@code null}
 */
public record TextureSurface(String model, String material, Matrix4f toSpace, float reach, FlatShape flat)
{
    public TextureSurface(String model, String material, Matrix4f toSpace, float reach)
    {
        this(model, material, toSpace, reach, null);
    }

    /** The plane of an image, whose farthest corner from the origin is where the wave ends. */
    public static TextureSurface plane(float originX, float originY)
    {
        float x = Math.max(Math.abs(originX), Math.abs(1F - originX));
        float y = Math.max(Math.abs(originY), Math.abs(1F - originY));

        return new TextureSurface(null, "", null, (float) Math.sqrt(x * x + y * y));
    }
}
