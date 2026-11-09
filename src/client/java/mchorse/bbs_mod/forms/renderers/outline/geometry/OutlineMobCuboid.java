package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.mixin.client.ModelPartCuboidAccessor;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A cuboid with the matrix of the part that drew it, its box in the units of the model (sixteenths of a block) and the UV of the four corners of each of the six faces of the
 * shell, as the shell shows them (those of the opposite face), or {@code null} when the cuboid has no quads to read.
 */
final class OutlineMobCuboid
{
    final Matrix4f matrix;
    final float[] box;
    final float[][][] uv;
    final RenderLayer layer;
    /** The bone of the mob the cuboid belongs to, or {@code null} for a part that is no bone. */
    final String bone;

    private OutlineMobCuboid(Matrix4f matrix, float[] box, float[][][] uv, RenderLayer layer, String bone)
    {
        this.matrix = matrix;
        this.box = box;
        this.uv = uv;
        this.layer = layer;
        this.bone = bone;
    }


    /** The faces of the shell as {@code OutlineShellBuilder} orders them: the axis their normal is along and whether they stand at the maximum. */
    private static final int[][] FACES = {{2, 0}, {0, 1}, {2, 1}, {0, 0}, {1, 1}, {1, 0}};
    /** The face on the other side. */
    private static final int[] OPPOSITE = {2, 3, 0, 1, 5, 4};
    private static final float EPSILON = 1.0E-3F;

    static OutlineMobCuboid of(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer, String bone)
    {
        ModelPart.Quad[] quads = ((ModelPartCuboidAccessor) cuboid).bbs$sides();
        float[] box = {cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ};

        if (quads == null || quads.length == 0)
        {
            return new OutlineMobCuboid(matrix, box, null, layer, bone);
        }

        /* The vertices include the dilation of the cuboid (armor, outer layers), which the fields of the box do not */
        box = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        for (ModelPart.Quad quad : quads)
        {
            for (ModelPart.Vertex vertex : quad.vertices)
            {
                box[0] = Math.min(box[0], vertex.pos.x);
                box[1] = Math.min(box[1], vertex.pos.y);
                box[2] = Math.min(box[2], vertex.pos.z);
                box[3] = Math.max(box[3], vertex.pos.x);
                box[4] = Math.max(box[4], vertex.pos.y);
                box[5] = Math.max(box[5], vertex.pos.z);
            }
        }

        /* The quad of each face, found by where its vertices stand and not by the direction the game gives it (the axes of the model are flipped) */
        ModelPart.Quad[] byFace = new ModelPart.Quad[FACES.length];

        for (ModelPart.Quad quad : quads)
        {
            for (int face = 0; face < FACES.length; face++)
            {
                int axis = FACES[face][0];
                float at = FACES[face][1] == 1 ? box[3 + axis] : box[axis];
                boolean all = true;

                for (ModelPart.Vertex vertex : quad.vertices)
                {
                    all &= Math.abs(component(vertex.pos, axis) - at) < EPSILON;
                }

                if (all)
                {
                    byFace[face] = quad;
                }
            }
        }

        float[][][] uv = new float[FACES.length][4][2];

        for (int face = 0; face < FACES.length; face++)
        {
            ModelPart.Quad behind = byFace[OPPOSITE[face]];

            if (behind == null)
            {
                continue;
            }

            for (int corner = 0; corner < 4; corner++)
            {
                int[] pick = OutlineShellBuilder.CORNERS[face][corner];
                ModelPart.Vertex match = null;

                /* The vertex of the face behind that stands at the same place seen along the normal: the same two coordinates */
                for (ModelPart.Vertex vertex : behind.vertices)
                {
                    boolean same = true;

                    for (int axis = 0; axis < 3; axis++)
                    {
                        if (axis != FACES[face][0])
                        {
                            same &= Math.abs(component(vertex.pos, axis) - (pick[axis] == 0 ? box[axis] : box[3 + axis])) < EPSILON;
                        }
                    }

                    if (same)
                    {
                        match = vertex;
                    }
                }

                if (match != null)
                {
                    uv[face][corner][0] = match.u;
                    uv[face][corner][1] = match.v;
                }
            }
        }

        return new OutlineMobCuboid(matrix, box, uv, layer, bone);
    }

    private static float component(Vector3f vector, int axis)
    {
        return axis == 0 ? vector.x : axis == 1 ? vector.y : vector.z;
    }
}
