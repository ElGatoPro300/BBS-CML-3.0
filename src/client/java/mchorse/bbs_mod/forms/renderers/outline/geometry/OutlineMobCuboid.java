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
    /** Whether every corner of every face has a UV: a cuboid that has not is drawn with no texture (a made-up UV would clip the outline at random). */
    final boolean uvComplete;
    final RenderLayer layer;
    /** The bone of the mob the cuboid belongs to, or {@code null} for a part that is no bone. */
    final String bone;

    private OutlineMobCuboid(Matrix4f matrix, float[] box, float[][][] uv, boolean uvComplete, RenderLayer layer, String bone)
    {
        this.matrix = matrix;
        this.box = box;
        this.uv = uv;
        this.uvComplete = uvComplete;
        this.layer = layer;
        this.bone = bone;
    }


    /** The faces of the shell as {@code OutlineShellBuilder} orders them: the axis their normal is along and whether they stand at the maximum. */
    private static final int[][] FACES = {{2, 0}, {0, 1}, {2, 1}, {0, 0}, {1, 1}, {1, 0}};
    private static final float EPSILON = 1.0E-3F;

    static OutlineMobCuboid of(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer, String bone)
    {
        ModelPart.Quad[] quads = ((ModelPartCuboidAccessor) cuboid).bbs$sides();
        float[] box = {cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ};

        if (quads == null || quads.length == 0)
        {
            return new OutlineMobCuboid(matrix, box, null, false, layer, bone);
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

        /* The quad of each face, found by where its vertices stand: all on the minimum or the maximum of one axis. A cuboid with no thickness along an axis (a tail, a
         * sheet) has both of its quads on both sides, so there the direction the game gives the quad (its sign along the axis) says which face it is */
        ModelPart.Quad[] byFace = new ModelPart.Quad[FACES.length];

        for (ModelPart.Quad quad : quads)
        {
            int axis = Math.abs(quad.direction.x) >= Math.abs(quad.direction.y) && Math.abs(quad.direction.x) >= Math.abs(quad.direction.z) ? 0 : Math.abs(quad.direction.y) >= Math.abs(quad.direction.z) ? 1 : 2;
            boolean flat = box[3 + axis] - box[axis] < EPSILON;
            boolean max;

            if (flat)
            {
                max = component(quad.direction, axis) > 0F;
            }
            else
            {
                float at = 0F;

                for (ModelPart.Vertex vertex : quad.vertices)
                {
                    at += component(vertex.pos, axis) / quad.vertices.length;
                }

                max = Math.abs(at - box[3 + axis]) < Math.abs(at - box[axis]);
            }

            for (int face = 0; face < FACES.length; face++)
            {
                if (FACES[face][0] == axis && (FACES[face][1] == 1) == max)
                {
                    byFace[face] = quad;
                }
            }
        }

        /* The UV of a face of the shell are those of its own face of the cuboid, corner by corner (as the shells of the model form do): what the transparency of the
         * texture is asked of, and what the modes of paint read */
        float[][][] uv = new float[FACES.length][4][2];
        boolean complete = true;

        for (int face = 0; face < FACES.length; face++)
        {
            ModelPart.Quad own = byFace[face];

            if (own == null)
            {
                complete = false;

                continue;
            }

            for (int corner = 0; corner < 4; corner++)
            {
                int[] pick = OutlineShellBuilder.CORNERS[face][corner];
                ModelPart.Vertex match = null;

                /* The vertex of the quad that stands at the corner: the same two coordinates along the face */
                for (ModelPart.Vertex vertex : own.vertices)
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

                if (match == null)
                {
                    complete = false;
                }
                else
                {
                    uv[face][corner][0] = match.u;
                    uv[face][corner][1] = match.v;
                }
            }
        }

        return new OutlineMobCuboid(matrix, box, uv, complete, layer, bone);
    }

    private static float component(Vector3f vector, int axis)
    {
        return axis == 0 ? vector.x : axis == 1 ? vector.y : vector.z;
    }
}
