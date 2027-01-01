package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;
import mchorse.bbs_mod.graphics.texture.tween.PaintedFaces;
import mchorse.bbs_mod.rendering.soft.SoftInside;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;

/** Which vertices of a skinned mesh go with each bone, and where they are at rest. */
public final class BOBJBoneBoxes
{
    private final BOBJLoader.CompiledData data;
    private final BOBJArmature armature;
    /** Six numbers for each bone, made the first time they are asked for. */
    private float[] boxes;
    private final Map<Integer, PaintedFaces> paintedFaces = new HashMap<>();

    BOBJBoneBoxes(BOBJLoader.CompiledData data, BOBJArmature armature)
    {
        this.data = data;
        this.armature = armature;
    }

    /**
     * @param camera the position of the camera in the space of the armature
     * @return the bones that have the camera inside the box around the vertices they deform (the box of the rest pose,
     *         carried by the bone matrix of the current pose), indexed by bone; {@code null} when there is none
     */
    public boolean[] bonesAround(Vector3f camera)
    {
        float[] boxes = this.boxes();

        this.armature.setupMatrices();

        boolean[] around = null;
        Matrix4f inverse = new Matrix4f();
        Vector3f local = new Vector3f();

        for (int bone = 0; bone < this.armature.matrices.length; bone++)
        {
            Matrix4f matrix = this.armature.matrices[bone];

            if (matrix == null || Math.abs(matrix.determinant()) < 0.00000001F)
            {
                continue;
            }

            inverse.set(matrix).invert().transformPosition(camera, local);

            if (SoftInside.contains(local.x, local.y, local.z, boxes, bone * 6, 0.02F))
            {
                around = around == null ? new boolean[this.armature.matrices.length] : around;
                around[bone] = true;
            }
        }

        return around == null ? null : this.withNeighbors(around);
    }

    /**
     * A limb is usually several bones (an arm, the forearm below it, the hand) and the camera is only inside the box of
     * some of them, so the neighbors count too: from inside a tube, its continuation is made of the vertices of the next
     * bone. The parent and the children of the bones the camera is inside of count, and so does the rest of a chain of
     * bones that has no branch (a bone with one child goes on into it, and back up through a parent whose only child it is),
     * which reaches the hand from the upper arm without spreading from the torso to the whole body. The bones with nothing to
     * draw (the ones of the IK) are not a branch.
     */
    private boolean[] withNeighbors(boolean[] around)
    {
        boolean[] bones = around.clone();
        boolean[] drawn = this.drawnBones();
        int[] children = new int[around.length];

        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (bone.parentBone != null && bone.index >= 0 && bone.index < around.length && bone.parentBone.index >= 0 && bone.parentBone.index < around.length && drawn[bone.index])
            {
                children[bone.parentBone.index] += 1;
            }
        }

        for (BOBJBone bone : this.armature.orderedBones)
        {
            BOBJBone parent = bone.parentBone;

            if (bone.index < 0 || bone.index >= around.length || parent == null || parent.index < 0 || parent.index >= around.length)
            {
                continue;
            }

            bones[parent.index] |= around[bone.index];
            bones[bone.index] |= around[parent.index];
        }

        boolean changed = true;

        for (int pass = 0; changed && pass < around.length; pass++)
        {
            changed = false;

            for (BOBJBone bone : this.armature.orderedBones)
            {
                BOBJBone parent = bone.parentBone;

                if (bone.index < 0 || bone.index >= around.length || parent == null || parent.index < 0 || parent.index >= around.length || !drawn[bone.index] || children[parent.index] != 1)
                {
                    continue;
                }

                if (bones[parent.index] != bones[bone.index])
                {
                    bones[parent.index] = true;
                    bones[bone.index] = true;
                    changed = true;
                }
            }
        }

        return bones;
    }

    /** @return whether each bone, or one below it, has vertices of its own, indexed by bone */
    private boolean[] drawnBones()
    {
        boolean[] drawn = new boolean[this.armature.matrices.length];

        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (bone.index >= 0 && this.boxOf(bone.index) != null)
            {
                for (BOBJBone at = bone; at != null && at.index >= 0 && at.index < drawn.length; at = at.parentBone)
                {
                    drawn[at.index] = true;
                }
            }
        }

        return drawn;
    }

    /** @return the box around the vertices a bone moves more than any other, at rest, or {@code null} for a bone with none */
    public AABB boxOf(int bone)
    {
        float[] boxes = this.boxes();
        int box = bone * 6;

        return box + 6 > boxes.length || boxes[box] > boxes[box + 3] ? null
            : AABB.fromTwoPoints(boxes[box], boxes[box + 1], boxes[box + 2], boxes[box + 3], boxes[box + 4], boxes[box + 5]);
    }

    /** @return the bone that moves a vertex the most, or -1 */
    private int mainBone(int vertex)
    {
        int main = -1;
        float best = 0F;

        for (int slot = vertex * BOBJVertexAlpha.SLOTS; slot < vertex * BOBJVertexAlpha.SLOTS + BOBJVertexAlpha.SLOTS; slot++)
        {
            if (this.data.weightData[slot] > best)
            {
                best = this.data.weightData[slot];
                main = this.data.boneIndexData[slot];
            }
        }

        return main;
    }

    /** @return the faces of the mesh that go with a bone, at rest, with where they are on their image: always the same ones */
    public PaintedFaces getPaintedFaces(int bone)
    {
        return this.paintedFaces.computeIfAbsent(bone, (key) ->
        {
            int[] corners = IntStream.range(0, this.data.posData.length / 3 / 3).filter((face) -> this.mainBone(face * 3) == key).flatMap((face) -> IntStream.range(face * 3, face * 3 + 3)).toArray();
            float[] positions = new float[corners.length * 3];
            float[] uvs = new float[corners.length * 2];

            for (int i = 0; i < corners.length; i++)
            {
                System.arraycopy(this.data.posData, corners[i] * 3, positions, i * 3, 3);
                System.arraycopy(this.data.texData, corners[i] * 2, uvs, i * 2, 2);
            }

            return new PaintedFaces(positions, uvs);
        });
    }

    private float[] boxes()
    {
        if (this.boxes == null)
        {
            this.boxes = this.compile();
        }

        return this.boxes;
    }

    /** The box around the rest-pose vertices of every bone, counting each vertex for the bone with the most weight on it. */
    private float[] compile()
    {
        int bones = this.armature.matrices.length;
        float[] boxes = new float[bones * 6];

        for (int bone = 0; bone < bones; bone++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                boxes[bone * 6 + axis] = Float.MAX_VALUE;
                boxes[bone * 6 + 3 + axis] = -Float.MAX_VALUE;
            }
        }

        for (int vertex = 0; vertex < this.data.posData.length / 3; vertex++)
        {
            int dominant = this.mainBone(vertex);

            if (dominant < 0 || dominant >= bones)
            {
                continue;
            }

            for (int axis = 0; axis < 3; axis++)
            {
                float value = this.data.posData[vertex * 3 + axis];

                boxes[dominant * 6 + axis] = Math.min(boxes[dominant * 6 + axis], value);
                boxes[dominant * 6 + 3 + axis] = Math.max(boxes[dominant * 6 + 3 + axis], value);
            }
        }

        return boxes;
    }
}
