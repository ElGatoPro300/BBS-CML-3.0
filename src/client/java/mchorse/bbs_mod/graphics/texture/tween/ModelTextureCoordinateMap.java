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
    /* The bones that move each texel, a few a texel, as indices of the names with what they take of it; -1 where there are fewer */
    private final int slots;
    private final int[] boneSlots;
    private final float[] weightSlots;
    private final List<String> bones;

    private ModelTextureCoordinateMap(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped, int slots, int[] boneSlots, float[] weightSlots, List<String> bones)
    {
        this.slots = slots;
        this.boneSlots = boneSlots;
        this.weightSlots = weightSlots;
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
        int slots = 1;

        for (ModelBindingGeometry.SurfaceTriangle triangle : faces)
        {
            if (triangle.skin() != null)
            {
                slots = ModelBindingGeometry.Skin.SLOTS;

                break;
            }
        }

        int[] boneSlots = new int[totalPixels * slots];
        float[] weightSlots = new float[totalPixels * slots];
        List<String> bones = new ArrayList<>();
        Map<String, Integer> boneIndices = new HashMap<>();
        int[] ids = new int[12];
        float[] weights = new float[12];

        Arrays.fill(boneSlots, -1);

        for (ModelBindingGeometry.SurfaceTriangle triangle : faces)
        {
            influences(triangle, boneIndices, bones, ids, weights);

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
                ids,
                weights,
                slots,
                boneSlots,
                weightSlots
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

        dilateNeighbors(textureWidth, textureHeight, outU, outV, outZ, mapped, slots, boneSlots, weightSlots, 2);

        return new ModelTextureCoordinateMap(textureWidth, textureHeight, outU, outV, outZ, mapped, slots, boneSlots, weightSlots, List.copyOf(bones));
    }

    private static void rasterizeTriangle(
        float x0, float y0, float u0, float v0, float z0,
        float x1, float y1, float u1, float v1, float z1,
        float x2, float y2, float u2, float v2, float z2,
        int width, int height,
        float[] sumU, float[] sumV, float[] sumZ, int[] counts, int[] ids, float[] corners, int slots, int[] boneSlots, float[] weightSlots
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
            store(idx, 1F / 3F, 1F / 3F, 1F / 3F, ids, corners, slots, boneSlots, weightSlots);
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
                    store(idx, w0, w1, w2, ids, corners, slots, boneSlots, weightSlots);
                }
            }
        }
    }

    private static void dilateNeighbors(int width, int height, float[] u, float[] v, float[] z, boolean[] mapped, int slots, int[] boneSlots, float[] weightSlots, int passes)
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
                    int neighbor = -1;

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
                                neighbor = neighbor == -1 ? nIdx : neighbor;
                            }
                        }
                    }

                    if (count > 0)
                    {
                        float inv = 1F / count;

                        u[idx] = accU * inv;
                        v[idx] = accV * inv;
                        z[idx] = accZ * inv;
                        System.arraycopy(boneSlots, neighbor * slots, boneSlots, idx * slots, slots);
                        System.arraycopy(weightSlots, neighbor * slots, weightSlots, idx * slots, slots);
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

    /** @return how many bones at most move a texel */
    public int slots()
    {
        return this.slots;
    }

    /** @return the index in {@link #bones} of the bone of a slot of a texel, or -1 when it has none */
    public int boneAt(int pixelX, int pixelY, int slot)
    {
        return this.boneSlots[this.index(pixelX, pixelY) * this.slots + slot];
    }

    /** @return what the bone of a slot of a texel takes of it */
    public float weightAt(int pixelX, int pixelY, int slot)
    {
        return this.weightSlots[this.index(pixelX, pixelY) * this.slots + slot];
    }

    /** The bones that move the corners of a face, by index of the names and with their weights, four a corner. */
    private static void influences(ModelBindingGeometry.SurfaceTriangle triangle, Map<String, Integer> indices, List<String> names, int[] ids, float[] weights)
    {
        Arrays.fill(ids, -1);
        Arrays.fill(weights, 0F);

        ModelBindingGeometry.Skin skin = triangle.skin();

        if (skin != null)
        {
            for (int i = 0; i < ids.length; i++)
            {
                if (skin.bones()[i] != null)
                {
                    ids[i] = indexOf(skin.bones()[i], indices, names);
                    weights[i] = skin.weights()[i];
                }
            }
        }
        else if (!triangle.bone().isEmpty())
        {
            int bone = indexOf(triangle.bone(), indices, names);

            for (int corner = 0; corner < 3; corner++)
            {
                ids[corner * ModelBindingGeometry.Skin.SLOTS] = bone;
                weights[corner * ModelBindingGeometry.Skin.SLOTS] = 1F;
            }
        }
    }

    private static int indexOf(String name, Map<String, Integer> indices, List<String> names)
    {
        return indices.computeIfAbsent(name, (key) ->
        {
            names.add(key);

            return names.size() - 1;
        });
    }

    /** Writes the bones that move a texel: what the three corners of its face give, the strongest ones. */
    private static void store(int texel, float w0, float w1, float w2, int[] ids, float[] corners, int slots, int[] boneSlots, float[] weightSlots)
    {
        int[] found = new int[12];
        float[] total = new float[12];
        int count = 0;
        float[] mix = {w0, w1, w2};

        for (int corner = 0; corner < 3; corner++)
        {
            for (int slot = 0; slot < ModelBindingGeometry.Skin.SLOTS; slot++)
            {
                int bone = ids[corner * ModelBindingGeometry.Skin.SLOTS + slot];

                if (bone < 0)
                {
                    continue;
                }

                float weight = corners[corner * ModelBindingGeometry.Skin.SLOTS + slot] * mix[corner];
                int at = 0;

                while (at < count && found[at] != bone)
                {
                    at++;
                }

                if (at == count)
                {
                    found[count] = bone;
                    count++;
                }

                total[at] += weight;
            }
        }

        for (int slot = 0; slot < slots; slot++)
        {
            int best = -1;

            for (int i = 0; i < count; i++)
            {
                if (found[i] >= 0 && (best == -1 || total[i] > total[best]))
                {
                    best = i;
                }
            }

            boneSlots[texel * slots + slot] = best == -1 ? -1 : found[best];
            weightSlots[texel * slots + slot] = best == -1 ? 0F : total[best];

            if (best != -1)
            {
                found[best] = -1;
            }
        }
    }

    private int index(int pixelX, int pixelY)
    {
        int clampedX = Math.max(0, Math.min(this.width - 1, pixelX));
        int clampedY = Math.max(0, Math.min(this.height - 1, pixelY));

        return clampedY * this.width + clampedX;
    }
}
