package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

/** UV-to-3D normalized coordinate rasterizer for 3D dissipation tweening.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class ModelTextureCoordinateMap implements TextureCoordinates
{
    private final int width;
    private final int height;
    private final float[] u;
    private final float[] v;
    private final float[] z;
    private final boolean[] mapped;

    private ModelTextureCoordinateMap(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped)
    {
        this.width = width;
        this.height = height;
        this.u = u;
        this.v = v;
        this.z = z;
        this.mapped = mapped;
    }

    public static ModelTextureCoordinateMap build(ModelInstance modelInstance, int textureWidth, int textureHeight)
    {
        if (modelInstance == null || modelInstance.model == null || textureWidth <= 0 || textureHeight <= 0)
        {
            return null;
        }

        ModelBindingGeometry.ExtractedGeometry extracted = ModelBindingGeometry.extract(modelInstance);

        if (extracted == null || extracted.triangles().isEmpty())
        {
            return null;
        }

        ModelBindingGeometry.Bounds bounds = extracted.bounds();
        int totalPixels = textureWidth * textureHeight;
        float[] sumU = new float[totalPixels];
        float[] sumV = new float[totalPixels];
        float[] sumZ = new float[totalPixels];
        int[] counts = new int[totalPixels];

        for (ModelBindingGeometry.SurfaceTriangle triangle : extracted.triangles())
        {
            float nx0 = bounds.normalizeX(triangle.x0());
            float ny0 = bounds.normalizeY(triangle.y0());
            float nz0 = bounds.normalizeZ(triangle.z0());

            float nx1 = bounds.normalizeX(triangle.x1());
            float ny1 = bounds.normalizeY(triangle.y1());
            float nz1 = bounds.normalizeZ(triangle.z1());

            float nx2 = bounds.normalizeX(triangle.x2());
            float ny2 = bounds.normalizeY(triangle.y2());
            float nz2 = bounds.normalizeZ(triangle.z2());

            rasterizeTriangle(
                triangle.u0() * textureWidth,
                triangle.v0() * textureHeight,
                nx0,
                ny0,
                nz0,
                triangle.u1() * textureWidth,
                triangle.v1() * textureHeight,
                nx1,
                ny1,
                nz1,
                triangle.u2() * textureWidth,
                triangle.v2() * textureHeight,
                nx2,
                ny2,
                nz2,
                textureWidth,
                textureHeight,
                sumU,
                sumV,
                sumZ,
                counts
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

                outU[i] = clamp01(sumU[i] * inv);
                outV[i] = clamp01(sumV[i] * inv);
                outZ[i] = clamp01(sumZ[i] * inv);
                mapped[i] = true;
                mappedCount++;
            }
        }

        if (mappedCount == 0)
        {
            return null;
        }

        dilateNeighbors(textureWidth, textureHeight, outU, outV, outZ, mapped, 2);

        return new ModelTextureCoordinateMap(textureWidth, textureHeight, outU, outV, outZ, mapped);
    }

    private static void rasterizeTriangle(
        float x0, float y0, float u0, float v0, float z0,
        float x1, float y1, float u1, float v1, float z1,
        float x2, float y2, float u2, float v2, float z2,
        int width, int height,
        float[] sumU, float[] sumV, float[] sumZ, int[] counts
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
                }
            }
        }
    }

    private static void dilateNeighbors(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped, int passes)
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
                            }
                        }
                    }

                    if (count > 0)
                    {
                        float inv = 1F / count;

                        u[idx] = accU * inv;
                        v[idx] = accV * inv;
                        z[idx] = accZ * inv;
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

    private int index(int pixelX, int pixelY)
    {
        int clampedX = Math.max(0, Math.min(this.width - 1, pixelX));
        int clampedY = Math.max(0, Math.min(this.height - 1, pixelY));

        return clampedY * this.width + clampedX;
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
