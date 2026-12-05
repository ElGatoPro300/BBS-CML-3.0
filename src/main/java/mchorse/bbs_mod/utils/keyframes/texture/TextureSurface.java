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
 * @param reach    the distance the wave covers from its start to its end, as its {@link TextureWaveShape} measures it, or
 *                 {@code 0} when whoever makes the wave has to find it
 * @param widthRatio the width of the box of that space over its height
 * @param depthRatio the depth of the box over its height
 * @param flat     the quad of a flat form that crosses a shared wave, or {@code null}
 */
public record TextureSurface(String model, String material, Matrix4f toSpace, float reach, FlatShape flat, float widthRatio, float depthRatio)
{

    /** The plane of an image: its size, and so its sides and the reach of a wave over it, are known where the wave is made. */
    public static TextureSurface plane()
    {
        return new TextureSurface(null, "", null, 0F, null, 1F, 1F);
    }

    public boolean isPlane()
    {
        return this.model == null && this.flat == null && this.toSpace == null;
    }

    /** @return the distance to the corner of a plane that is the farthest from the origin: where a wave over it ends */
    public static float planeReach(TextureWaveShape shape, float originX, float originY, float widthRatio)
    {
        float x = Math.max(Math.abs(originX), Math.abs(1F - originX));
        float y = Math.max(Math.abs(originY), Math.abs(1F - originY));

        return shape.distance(x, y, 0F, widthRatio, 1F);
    }
}
