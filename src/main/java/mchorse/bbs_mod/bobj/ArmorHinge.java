package mchorse.bbs_mod.bobj;

import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** Geometric Simple+ armor hinge; armor atlas UVs must never be classified as player skin UVs.
 * Adapted from BBS SNB Addon, Copyright (c) 2026 Glaxium, MIT; see licenses/BBS-SNB-Addon.md. */
public final class ArmorHinge
{
    private final BOBJBone upper;
    private final BOBJBone lower;
    private final float height;
    private final List<Integer> front = new ArrayList<>();
    private final List<Integer> back = new ArrayList<>();
    private final Vector4f temporary = new Vector4f();

    public ArmorHinge(BOBJLoader.CompiledData data, String upper, String lower, float height)
    {
        this.upper = data.mesh.armature.bones.get(upper);
        this.lower = data.mesh.armature.bones.get(lower);
        this.height = height;
        for (int vertex = 0; vertex < data.posData.length / 3; vertex++)
        {
            if (Math.abs(data.posData[vertex * 3 + 1] - height) > 0.09F) continue;
            for (int slot = 0; slot < 4; slot++)
            {
                int index = data.boneIndexData[vertex * 4 + slot];
                if (index < 0 || data.weightData[vertex * 4 + slot] <= 0F) continue;
                BOBJBone bone = data.mesh.armature.orderedBones.get(index);
                if (bone == this.upper || bone == this.lower)
                {
                    (data.posData[vertex * 3 + 2] < 0F ? this.back : this.front).add(vertex);
                    break;
                }
            }
        }
    }

    public void apply(BOBJLoader.CompiledData data, float[] positions, float[] normals)
    {
        if (this.upper == null || this.lower == null) return;
        float factor = Math.max(0F, Math.min(1F, (this.lower.transform.rotate.x + (float) Math.PI / 2F) / (float) Math.PI));
        this.side(data, positions, normals, this.front, factor);
        this.side(data, positions, normals, this.back, 1F - factor);
    }

    private void side(BOBJLoader.CompiledData data, float[] positions, float[] normals, List<Integer> vertices, float factor)
    {
        int previous = -1;
        for (int vertex : vertices)
        {
            float z = data.posData[vertex * 3 + 2];
            this.temporary.set(data.posData[vertex * 3], this.height + (factor * 2F - 1F) * Math.abs(z), z, 1F);
            data.mesh.armature.matrices[this.upper.index].transform(this.temporary);
            positions[vertex * 3] = this.temporary.x;
            positions[vertex * 3 + 1] = this.temporary.y;
            positions[vertex * 3 + 2] = this.temporary.z;
            int triangle = vertex - vertex % 3;
            int third = triangle;
            while (third == vertex || third == previous) third++;
            if (third < triangle + 3)
            {
                System.arraycopy(normals, third * 3, normals, vertex * 3, 3);
                if (previous >= triangle) System.arraycopy(normals, third * 3, normals, previous * 3, 3);
            }
            previous = vertex;
        }
    }
}
