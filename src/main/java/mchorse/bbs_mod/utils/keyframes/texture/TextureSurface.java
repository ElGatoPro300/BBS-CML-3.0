package mchorse.bbs_mod.utils.keyframes.texture;

import org.joml.Matrix4f;

import java.util.Map;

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
 * @param widthRatio the width of the box of that space over its height, negative when it is seen mirrored from the front, as
 *                   the box of a model is
 * @param depthRatio the depth of the box over its height
 * @param flat     the quad of a flat form that crosses a shared wave, or {@code null}
 * @param bones    by bone of the model, what takes a position of the model at rest to where a pose snapshot has it, or
 *                 {@code null} for the model at rest; not to be changed once given
 */
public record TextureSurface(String model, String material, Matrix4f toSpace, float reach, FlatShape flat, float widthRatio, float depthRatio, Map<String, Matrix4f> bones)
{
    private static final int PLANE_SAMPLES = 64;


    /** The plane of an image: its size, and so its sides and the reach of a wave over it, are known where the wave is made. */
    public static TextureSurface plane()
    {
        return new TextureSurface(null, "", null, 0F, null, 1F, 1F, null);
    }

    public boolean isPlane()
    {
        return this.model == null && this.flat == null && this.toSpace == null;
    }

    /**
     * @return the way a wave over a plane has to go to cover it: to its corner farthest from the origin, or, over an outline,
     * which is not convex, to the farthest of the points of a grid
     */
    public static float planeReach(TextureTweenStyle style, float widthRatio)
    {
        if (style.silhouette() == null)
        {
            float x = Math.max(Math.abs(style.originX()), Math.abs(1F - style.originX()));
            float y = Math.max(Math.abs(style.originY()), Math.abs(1F - style.originY()));

            return style.distance(x, y, 0F, widthRatio, 1F);
        }

        float reach = 0F;

        for (int i = 0; i <= PLANE_SAMPLES; i++)
        {
            for (int j = 0; j <= PLANE_SAMPLES; j++)
            {
                /* The rows of an image go down and the outline measures up */
                reach = Math.max(reach, style.distance(i / (float) PLANE_SAMPLES - style.originX(), style.originY() - j / (float) PLANE_SAMPLES, 0F, widthRatio, 1F));
            }
        }

        return reach;
    }
}
