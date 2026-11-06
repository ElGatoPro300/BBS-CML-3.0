package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds the shell of the cubes of a cubic model: for every cube a closed box slightly larger than the cube, turned inside
 * out, so that culling the back faces leaves only the far side of the box and its rim peeks out past the silhouette of the
 * cube. The shell of a group is made once, in the space of the group, exactly where the body VAO of the group is (the pivot
 * and the rotation of each cube applied, the transform of the group left to the draw), so the animation of the model is only
 * the matrix of the group and nothing is rebuilt per pose. Only the width of the shell changes the geometry.
 */
public final class OutlineShellBuilder
{
    /**
     * The corners of the four vertices of each face, in the order of {@code OutlineFace}: for every axis 0 picks the minimum
     * and 1 the maximum of the box. The same order as the quads of {@code ModelCube#generateQuads}, whose triangles are
     * counterclockwise seen from outside.
     */
    private static final int[][][] CORNERS = {
        {{1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}},
        {{1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}},
        {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
        {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
        {{1, 1, 0}, {0, 1, 0}, {0, 1, 1}, {1, 1, 1}},
        {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}}
    };

    /** The outward normal of each face. */
    private static final float[][] NORMALS = {
        {0F, 0F, -1F}, {1F, 0F, 0F}, {0F, 0F, 1F}, {-1F, 0F, 0F}, {0F, 1F, 0F}, {0F, -1F, 0F}
    };

    /** The two triangles of a quad turned the other way: the winding of the shell is clockwise seen from outside. */
    private static final int[] TRIANGLES = {0, 2, 1, 0, 3, 2};

    private static final int VERTICES_PER_CUBE = NORMALS.length * TRIANGLES.length;

    private OutlineShellBuilder()
    {}

    /**
     * @param inflate how far the shell stands from the cubes, in model pixels
     * @return the shell of every group that has cubes, as a VAO in the space of the group; must run on the render thread
     */
    public static Map<ModelGroup, ModelVAO> build(Model model, float inflate)
    {
        Map<ModelGroup, ModelVAO> shells = new HashMap<>();

        for (ModelGroup group : model.getAllGroups())
        {
            if (group.cubes.isEmpty())
            {
                continue;
            }

            int count = group.cubes.size() * VERTICES_PER_CUBE;
            float[] vertices = new float[count * 3];
            float[] normals = new float[count * 3];
            float[] texCoords = new float[count * 2];
            int at = 0;

            for (ModelCube cube : group.cubes)
            {
                at = emit(cube, inflate, vertices, normals, texCoords, at);
            }

            /* The tangents are only read by a shader pack, which this geometry does not feed yet */
            shells.put(group, new ModelVAO(new ModelVAOData(vertices, normals, new float[count * 4], texCoords)));
        }

        return shells;
    }

    /** Writes the 36 vertices of the shell of one cube from vertex {@code at}; returns the next free vertex. */
    private static int emit(ModelCube cube, float inflate, float[] vertices, float[] normals, float[] texCoords, int at)
    {
        float grow = cube.inflate + inflate;
        float[][] bounds = {
            {(cube.origin.x - grow) / 16F, (cube.origin.y - grow) / 16F, (cube.origin.z - grow) / 16F},
            {(cube.origin.x + cube.size.x + grow) / 16F, (cube.origin.y + cube.size.y + grow) / 16F, (cube.origin.z + cube.size.z + grow) / 16F}
        };

        /* What the body does with a cube: the pivot, the rotation (Z, then Y, then X) and back from the pivot */
        Matrix4f matrix = new Matrix4f()
            .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
            .rotateZ(MathUtils.toRad(cube.rotate.z))
            .rotateY(MathUtils.toRad(cube.rotate.y))
            .rotateX(MathUtils.toRad(cube.rotate.x))
            .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F);
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();

        for (int face = 0; face < NORMALS.length; face++)
        {
            /* The side that is seen is the inside of the box: its normal points inwards */
            normal.set(-NORMALS[face][0], -NORMALS[face][1], -NORMALS[face][2]);
            matrix.transformDirection(normal);

            for (int corner : TRIANGLES)
            {
                int[] pick = CORNERS[face][corner];

                position.set(bounds[pick[0]][0], bounds[pick[1]][1], bounds[pick[2]][2]);
                matrix.transformPosition(position);

                vertices[at * 3] = position.x;
                vertices[at * 3 + 1] = position.y;
                vertices[at * 3 + 2] = position.z;
                normals[at * 3] = normal.x;
                normals[at * 3 + 1] = normal.y;
                normals[at * 3 + 2] = normal.z;
                /* The side of the cube this face belongs to, for the colors by side that arrive in a later phase */
                texCoords[at * 2] = face;
                texCoords[at * 2 + 1] = 0F;
                at += 1;
            }
        }

        return at;
    }
}
