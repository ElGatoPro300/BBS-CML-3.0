package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Vector3f;

/**
 * Some triangles and where they are on their image, to know what color is seen of them. Two of them are never the same: who has the faces keeps the only one there is.
 */
public final class PaintedFaces
{
    /** The most places that are looked at along a side of a triangle. */
    private static final int MOST = 32;

    private final float[] positions;
    private final float[] uvs;
    private float area = -1F;

    private static Vector3f corner(float[] positions, int corner)
    {
        return new Vector3f(positions[corner * 3], positions[corner * 3 + 1], positions[corner * 3 + 2]);
    }

    /**
     * @param positions three for each corner
     * @param uvs       two for each corner, 0 to 1 over the image
     */
    public PaintedFaces(float[] positions, float[] uvs)
    {
        this.positions = positions;
        this.uvs = uvs;
    }

    private float areaOf(int triangle)
    {
        Vector3f a = corner(this.positions, triangle * 3);

        return corner(this.positions, triangle * 3 + 1).sub(a).cross(corner(this.positions, triangle * 3 + 2).sub(a)).length() * 0.5F;
    }

    /** How big all of them are together. */
    public float getArea()
    {
        if (this.area < 0F)
        {
            float area = 0F;

            for (int i = 0; i < this.positions.length / 9; i++)
            {
                area += this.areaOf(i);
            }

            this.area = area;
        }

        return this.area;
    }

    /** @return the average of what is seen on them, each place by how big it is and how much it is seen, packed RGB, or -1 when nothing is */
    int average(Pixels image)
    {
        double[] sum = new double[4];

        for (int i = 0; i < this.positions.length / 9; i++)
        {
            float area = this.areaOf(i);

            if (area > 0F)
            {
                this.add(image, i * 6, area, sum);
            }
        }

        return sum[3] > 0D ? (int) Math.round(sum[0] / sum[3]) << 16 | (int) Math.round(sum[1] / sum[3]) << 8 | (int) Math.round(sum[2] / sum[3]) : -1;
    }

    /** One triangle, cut in smaller ones that are about as big as a texel. */
    private void add(Pixels image, int at, float area, double[] sum)
    {
        float u = this.uvs[at];
        float v = this.uvs[at + 1];
        float alongU = this.uvs[at + 2] - u;
        float alongV = this.uvs[at + 3] - v;
        float acrossU = this.uvs[at + 4] - u;
        float acrossV = this.uvs[at + 5] - v;
        float longest = Math.max(
            Math.max(Math.abs(alongU), Math.max(Math.abs(acrossU), Math.abs(acrossU - alongU))) * image.width,
            Math.max(Math.abs(alongV), Math.max(Math.abs(acrossV), Math.abs(acrossV - alongV))) * image.height
        );
        int cuts = Math.max(1, Math.min(MOST, (int) Math.ceil(longest - 1.0E-3F)));

        for (int i = 0; i < cuts; i++)
        {
            for (int j = 0; j < cuts * 2 - i * 2 - 1; j++)
            {
                /* The middle of each one: they point one way and the other in turns */
                float third = (j & 1) == 0 ? 1F / 3F : 2F / 3F;
                float across = (i + third) / cuts;
                float along = (j / 2 + third) / cuts;
                int x = Math.floorMod((int) Math.floor((u + alongU * along + acrossU * across) * image.width), image.width);
                int y = Math.floorMod((int) Math.floor((v + alongV * along + acrossV * across) * image.height), image.height);
                int color = image.getRgba(x, y);
                double much = area * (color & 0xFF) / (double) (cuts * cuts);

                /* It gives them as RGBA */
                sum[0] += (color >>> 24) * much;
                sum[1] += (color >> 16 & 0xFF) * much;
                sum[2] += (color >> 8 & 0xFF) * much;
                sum[3] += much;
            }
        }
    }
}
