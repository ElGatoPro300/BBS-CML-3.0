package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UV-to-3D coordinate rasterizer for 3D dissipation: the position on the model of each texel of a set of its faces.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class ModelTextureCoordinateMap implements TextureCoordinates
{
    private final int width;
    private final int height;
    private final float[] u;
    private final float[] v;
    private final float[] z;
    private final boolean[] mapped;
    /* The bone each texel belongs to, as an index of the names; -1 where it has none */
    private final int[] boneOf;
    private final List<String> bones;

    private ModelTextureCoordinateMap(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped, int[] boneOf, List<String> bones)
    {
        this.boneOf = boneOf;
        this.bones = bones;
        this.width = width;
        this.height = height;
        this.u = u;
        this.v = v;
        this.z = z;
        this.mapped = mapped;
    }

    /** @return the map of the faces for an image of a size, or {@code null} when none of its texels is on them */
    public static ModelTextureCoordinateMap build(List<ModelBindingGeometry.SurfaceTriangle> faces, int textureWidth, int textureHeight)
    {
        if (faces.isEmpty() || textureWidth <= 0 || textureHeight <= 0)
        {
            return null;
        }

        int totalPixels = textureWidth * textureHeight;
        float[] sumU = new float[totalPixels];
        float[] sumV = new float[totalPixels];
        float[] sumZ = new float[totalPixels];
        int[] counts = new int[totalPixels];
        int[] boneOf = new int[totalPixels];
        List<String> bones = new ArrayList<>();
        Map<String, Integer> boneIndices = new HashMap<>();

        Arrays.fill(boneOf, -1);

        for (ModelBindingGeometry.SurfaceTriangle triangle : faces)
        {
            int bone = triangle.bone().isEmpty() ? -1 : boneIndices.computeIfAbsent(triangle.bone(), (name) ->
            {
                bones.add(name);

                return bones.size() - 1;
            });

            rasterizeTriangle(
                triangle.u0() * textureWidth,
                triangle.v0() * textureHeight,
                triangle.x0(),
                triangle.y0(),
                triangle.z0(),
                triangle.u1() * textureWidth,
                triangle.v1() * textureHeight,
                triangle.x1(),
                triangle.y1(),
                triangle.z1(),
                triangle.u2() * textureWidth,
                triangle.v2() * textureHeight,
                triangle.x2(),
                triangle.y2(),
                triangle.z2(),
                textureWidth,
                textureHeight,
                sumU,
                sumV,
                sumZ,
                counts,
                bone,
                boneOf
            );
        }

        float[] outU = new float[totalPixels];
        float[] outV = new float[totalPixels];
        float[] outZ = new float[totalPixels];
        boolean[] mapped = new boolean[totalPixels];
        int mappedCount = 0;

        for (int i = 0; i < totalPixels; i++)
        {
            if (counts[i] > 0)
            {
                float inv = 1F / counts[i];

                outU[i] = sumU[i] * inv;
                outV[i] = sumV[i] * inv;
                outZ[i] = sumZ[i] * inv;
                mapped[i] = true;
                mappedCount++;
            }
        }

        if (mappedCount == 0)
        {
            return null;
        }

        dilateNeighbors(textureWidth, textureHeight, outU, outV, outZ, mapped, boneOf, 2);

        return new ModelTextureCoordinateMap(textureWidth, textureHeight, outU, outV, outZ, mapped, boneOf, List.copyOf(bones));
    }

    private static void rasterizeTriangle(
        float x0, float y0, float u0, float v0, float z0,
        float x1, float y1, float u1, float v1, float z1,
        float x2, float y2, float u2, float v2, float z2,
        int width, int height,
        float[] sumU, float[] sumV, float[] sumZ, int[] counts, int bone, int[] boneOf
    )
    {
        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(width - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(height - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));

        float denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2);

        if (Math.abs(denom) < 1.0E-5F)
        {
            int px = Math.max(0, Math.min(width - 1, Math.round((x0 + x1 + x2) / 3F)));
            int py = Math.max(0, Math.min(height - 1, Math.round((y0 + y1 + y2) / 3F)));
            int idx = py * width + px;

            sumU[idx] += (u0 + u1 + u2) / 3F;
            sumV[idx] += (v0 + v1 + v2) / 3F;
            sumZ[idx] += (z0 + z1 + z2) / 3F;
            counts[idx]++;
            boneOf[idx] = bone;
            return;
        }

        float invDenom = 1F / denom;

        for (int py = minY; py <= maxY; py++)
        {
            float cy = py + 0.5F;

            for (int px = minX; px <= maxX; px++)
            {
                float cx = px + 0.5F;
                float w0 = ((y1 - y2) * (cx - x2) + (x2 - x1) * (cy - y2)) * invDenom;
                float w1 = ((y2 - y0) * (cx - x2) + (x0 - x2) * (cy - y2)) * invDenom;
                float w2 = 1F - w0 - w1;

                if (w0 >= -0.02F && w1 >= -0.02F && w2 >= -0.02F)
                {
                    int idx = py * width + px;

                    sumU[idx] += w0 * u0 + w1 * u1 + w2 * u2;
                    sumV[idx] += w0 * v0 + w1 * v1 + w2 * v2;
                    sumZ[idx] += w0 * z0 + w1 * z1 + w2 * z2;
                    counts[idx]++;
                    boneOf[idx] = bone;
                }
            }
        }
    }

    private static void dilateNeighbors(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped, int[] boneOf, int passes)
    {
        for (int pass = 0; pass < passes; pass++)
        {
            boolean[] nextMapped = mapped.clone();

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    int idx = y * width + x;

                    if (mapped[idx])
                    {
                        continue;
                    }

                    float accU = 0F;
                    float accV = 0F;
                    float accZ = 0F;
                    int count = 0;
                    int neighborBone = -1;

                    for (int dy = -1; dy <= 1; dy++)
                    {
                        int ny = y + dy;

                        if (ny < 0 || ny >= height)
                        {
                            continue;
                        }

                        for (int dx = -1; dx <= 1; dx++)
                        {
                            int nx = x + dx;

                            if (nx < 0 || nx >= width || (dx == 0 && dy == 0))
                            {
                                continue;
                            }

                            int nIdx = ny * width + nx;

                            if (mapped[nIdx])
                            {
                                accU += u[nIdx];
                                accV += v[nIdx];
                                accZ += z[nIdx];
                                count++;
                                neighborBone = neighborBone == -1 ? boneOf[nIdx] : neighborBone;
                            }
                        }
                    }

                    if (count > 0)
                    {
                        float inv = 1F / count;

                        u[idx] = accU * inv;
                        v[idx] = accV * inv;
                        z[idx] = accZ * inv;
                        boneOf[idx] = neighborBone;
                        nextMapped[idx] = true;
                    }
                }
            }

            System.arraycopy(nextMapped, 0, mapped, 0, mapped.length);
        }
    }

    @Override
    public int width()
    {
        return this.width;
    }

    @Override
    public int height()
    {
        return this.height;
    }

    @Override
    public float u(int pixelX, int pixelY)
    {
        return this.u[this.index(pixelX, pixelY)];
    }

    @Override
    public float v(int pixelX, int pixelY)
    {
        return this.v[this.index(pixelX, pixelY)];
    }

    @Override
    public float z(int pixelX, int pixelY)
    {
        return this.z[this.index(pixelX, pixelY)];
    }

    @Override
    public boolean isMapped(int pixelX, int pixelY)
    {
        if (pixelX < 0 || pixelX >= this.width || pixelY < 0 || pixelY >= this.height)
        {
            return false;
        }

        return this.mapped[pixelY * this.width + pixelX];
    }

    /** @return the names of the bones the texels belong to, by the index {@link #boneAt} gives */
    public List<String> bones()
    {
        return this.bones;
    }

    /** @return the index in {@link #bones} of the bone of a texel, or -1 when it has none */
    public int boneAt(int pixelX, int pixelY)
    {
        return this.boneOf[this.index(pixelX, pixelY)];
    }

    private int index(int pixelX, int pixelY)
    {
        int clampedX = Math.max(0, Math.min(this.width - 1, pixelX));
        int clampedY = Math.max(0, Math.min(this.height - 1, pixelY));

        return clampedY * this.width + clampedX;
    }
}
