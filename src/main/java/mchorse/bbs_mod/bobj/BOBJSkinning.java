package mchorse.bbs_mod.bobj;

import org.joml.Math;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Arrays;

/** CPU deformation of immutable mesh data, independent of the graphics backend. */
public final class BOBJSkinning
{
    private final float[] positions;
    private final float[] normals;
    private final int[] offsets;
    private final int[] bones;
    private final float[] weights;
    private final int[] pickingData;
    private final float[] candidate = new float[16];
    private float[] palette = new float[0];
    /** The same for the normals: the palette itself, unless something changes the shape of a bone. */
    private float[] normalPalette = this.palette;
    private boolean initialized;

    public BOBJSkinning(float[] positions, float[] normals, int[] bones, float[] weights)
    {
        this.positions = positions;
        this.normals = normals;
        int count = positions.length / 3;
        this.offsets = new int[count + 1];
        this.pickingData = new int[count * 2];
        int active = 0;

        for (int vertex = 0; vertex < count; vertex++)
        {
            this.offsets[vertex] = active;
            float maximum = -1F;

            for (int slot = vertex * 4; slot < vertex * 4 + 4; slot++)
            {
                if (weights[slot] > 0F)
                {
                    active++;

                    if (weights[slot] > maximum)
                    {
                        maximum = weights[slot];
                        this.pickingData[vertex * 2] = Math.max(0, bones[slot]);
                    }
                }
            }
        }

        this.offsets[count] = active;
        this.bones = new int[active];
        this.weights = new float[active];
        int target = 0;

        for (int slot = 0; slot < count * 4; slot++)
        {
            if (weights[slot] > 0F)
            {
                this.bones[target] = bones[slot];
                this.weights[target++] = weights[slot];
            }
        }
    }

    /** Tracks the actual resident pose, including changes between actors sharing a mesh. */
    public boolean updatePose(Matrix4f[] matrices)
    {
        return this.updatePose(matrices, null);
    }

    /** Whether the pose there is now is this one. */
    public boolean isPosed(Matrix4f[] matrices)
    {
        if (!this.initialized || this.palette.length != matrices.length * 16)
        {
            return false;
        }

        float[] matrix = new float[16];

        for (int bone = 0; bone < matrices.length; bone++)
        {
            if (!Arrays.equals(matrices[bone].get(matrix), 0, 16, this.palette, bone * 16, bone * 16 + 16))
            {
                return false;
            }
        }

        return true;
    }

    /** @param shapes what of each matrix changes the shape of its bone ({@link BOBJArmature#shapes}), as the normals do not follow it like the points do */
    public boolean updatePose(Matrix4f[] matrices, Matrix4f[] shapes)
    {
        boolean changed = !this.initialized || this.palette.length != matrices.length * 16;

        if (this.palette.length != matrices.length * 16)
        {
            this.palette = new float[matrices.length * 16];
        }

        for (int bone = 0; bone < matrices.length; bone++)
        {
            matrices[bone].get(this.candidate);
            int offset = bone * 16;

            for (int component = 0; component < 16; component++)
            {
                float value = this.candidate[component];
                changed |= Float.floatToRawIntBits(this.palette[offset + component]) != Float.floatToRawIntBits(value);
                this.palette[offset + component] = value;
            }
        }

        this.initialized = true;
        this.normalPalette = shapes == null ? this.palette : this.shapedNormals(shapes);

        return changed;
    }

    /** The matrices of the normals of the pose there is now, 16 numbers for each bone. They are read and never changed. */
    public float[] normalPalette()
    {
        return this.normalPalette;
    }

    /** A stretch leans the faces the other way than it does the normals. */
    private float[] shapedNormals(Matrix4f[] shapes)
    {
        float[] normals = this.palette.clone();
        Matrix3f bone = new Matrix3f();

        for (int index = 0; index < shapes.length; index++)
        {
            if (shapes[index] == null)
            {
                continue;
            }

            int m = index * 16;

            bone.set(normals[m], normals[m + 1], normals[m + 2], normals[m + 4], normals[m + 5], normals[m + 6], normals[m + 8], normals[m + 9], normals[m + 10]);
            bone.mulLocal(new Matrix3f(shapes[index]).invert()).mulLocal(shapes[index].normal(new Matrix3f()));

            for (int column = 0; column < 3; column++)
            {
                for (int row = 0; row < 3; row++)
                {
                    normals[m + column * 4 + row] = bone.get(column, row);
                }
            }
        }

        return normals;
    }

    public int[] createPickingData()
    {
        return this.pickingData.clone();
    }

    /** Preserves homogeneous position division and the original, unnormalized normal blend. */
    public void deform(float[] outputPositions, float[] outputNormals)
    {
        for (int vertex = 0; vertex < this.offsets.length - 1; vertex++)
        {
            int offset = vertex * 3;
            int start = this.offsets[vertex];
            int end = this.offsets[vertex + 1];

            if (start == end)
            {
                System.arraycopy(this.positions, offset, outputPositions, offset, 3);
                System.arraycopy(this.normals, offset, outputNormals, offset, 3);
                continue;
            }

            float x = this.positions[offset], y = this.positions[offset + 1], z = this.positions[offset + 2];
            float nx = this.normals[offset], ny = this.normals[offset + 1], nz = this.normals[offset + 2];
            float rx = 0F, ry = 0F, rz = 0F, rw = 0F;
            float rnx = 0F, rny = 0F, rnz = 0F;
            float[] m = this.palette;
            float[] n = this.normalPalette;

            for (int influence = start; influence < end; influence++)
            {
                int b = this.bones[influence] * 16;
                float weight = this.weights[influence];
                rx += Math.fma(m[b], x, Math.fma(m[b + 4], y, Math.fma(m[b + 8], z, m[b + 12]))) * weight;
                ry += Math.fma(m[b + 1], x, Math.fma(m[b + 5], y, Math.fma(m[b + 9], z, m[b + 13]))) * weight;
                rz += Math.fma(m[b + 2], x, Math.fma(m[b + 6], y, Math.fma(m[b + 10], z, m[b + 14]))) * weight;
                rw += Math.fma(m[b + 3], x, Math.fma(m[b + 7], y, Math.fma(m[b + 11], z, m[b + 15]))) * weight;
                rnx += Math.fma(n[b], nx, Math.fma(n[b + 4], ny, n[b + 8] * nz)) * weight;
                rny += Math.fma(n[b + 1], nx, Math.fma(n[b + 5], ny, n[b + 9] * nz)) * weight;
                rnz += Math.fma(n[b + 2], nx, Math.fma(n[b + 6], ny, n[b + 10] * nz)) * weight;
            }

            outputPositions[offset] = rx / rw;
            outputPositions[offset + 1] = ry / rw;
            outputPositions[offset + 2] = rz / rw;
            outputNormals[offset] = rnx;
            outputNormals[offset + 1] = rny;
            outputNormals[offset + 2] = rnz;
        }
    }
}
