package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds the shell of the cubes of a cubic model: for every cube a closed box slightly larger than the cube, turned inside
 * out, so that culling the back faces leaves only the far side of the box and its rim peeks out past the silhouette of the
 * cube. The shell of a group is made once, in the space of the group, exactly where the body VAO of the group is (the pivot
 * and the rotation of each cube applied, the transform of the group left to the draw), so the animation of the model is only
 * the matrix of the group and nothing is rebuilt per pose. Only the width of the shell and the filters change the geometry;
 * {@link OutlineFaceSelection} chooses which faces are made.
 */
public final class OutlineShellBuilder
{
    /**
     * The corners of the four vertices of each face, in the order of {@code OutlineFace}: for every axis 0 picks the minimum
     * and 1 the maximum of the box. The same order as the quads of {@code ModelCube#generateQuads}, whose triangles are
     * counterclockwise seen from outside.
     */
    static final int[][][] CORNERS = {
        {{1, 0, 0}, {0, 0, 0}, {0, 1, 0}, {1, 1, 0}},
        {{1, 0, 1}, {1, 0, 0}, {1, 1, 0}, {1, 1, 1}},
        {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
        {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
        {{1, 1, 0}, {0, 1, 0}, {0, 1, 1}, {1, 1, 1}},
        {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}}
    };

    /** The outward normal of each face. */
    static final float[][] NORMALS = {
        {0F, 0F, -1F}, {1F, 0F, 0F}, {0F, 0F, 1F}, {-1F, 0F, 0F}, {0F, 1F, 0F}, {0F, -1F, 0F}
    };

    /** The two triangles of a quad turned the other way: the winding of the shell is clockwise seen from outside. */
    static final int[] TRIANGLES = {0, 2, 1, 0, 3, 2};

    /** The face on the other side of the cube: the shell face that is seen shows the texture of this one. */
    private static final int[] OPPOSITE = {2, 3, 0, 1, 5, 4};

    /**
     * For every corner of every face, the index of the corner of the opposite face that stands at the same place seen along the
     * normal (the same two coordinates), so the shell copies the UV of the face behind it corner by corner.
     */
    private static final int[][] MATCH = match();

    private static final int VERTICES_PER_FACE = TRIANGLES.length;

    private OutlineShellBuilder()
    {}

    private static int[][] match()
    {
        int[][] match = new int[NORMALS.length][4];

        for (int face = 0; face < NORMALS.length; face++)
        {
            int axis = NORMALS[face][0] != 0F ? 0 : NORMALS[face][1] != 0F ? 1 : 2;

            for (int corner = 0; corner < 4; corner++)
            {
                int[] pick = CORNERS[face][corner];

                for (int other = 0; other < 4; other++)
                {
                    int[] candidate = CORNERS[OPPOSITE[face]][other];
                    boolean same = true;

                    for (int a = 0; a < 3; a++)
                    {
                        same &= a == axis || candidate[a] == pick[a];
                    }

                    if (same)
                    {
                        match[face][corner] = other;
                    }
                }
            }
        }

        return match;
    }

    /**
     * The quad whose texture a face of the shell shows, with its corners in the order of the face: the quad of the face itself, except for a flat bone (a cube with no thickness), whose
     * shell face that is seen is the far one and shows the face on the near side (see {@link OutlineFaceSelection#shownFace}), taken corner by corner to the place of the shell face.
     */
    private static ModelQuad shownQuad(ModelCube cube, int face)
    {
        int shown = OutlineFaceSelection.shownFace(cube, face);

        if (shown == face)
        {
            return quadOf(cube, face);
        }

        ModelQuad source = quadOf(cube, shown);
        ModelQuad own = quadOf(cube, face);

        if (source == null || source.vertices.size() != 4)
        {
            return own;
        }

        ModelQuad matched = new ModelQuad();

        matched.normal.set(NORMALS[face][0], NORMALS[face][1], NORMALS[face][2]);

        for (int corner = 0; corner < 4; corner++)
        {
            matched.vertices.add(source.vertices.get(MATCH[face][corner]));
        }

        return matched;
    }

    /** The quad the cube draws for a face (the faces without a UV have none), or {@code null}. */
    private static ModelQuad quadOf(ModelCube cube, int face)
    {
        float[] normal = NORMALS[face];

        for (ModelQuad quad : cube.quads)
        {
            if (quad.normal.x == normal[0] && quad.normal.y == normal[1] && quad.normal.z == normal[2])
            {
                return quad;
            }
        }

        return null;
    }

    /**
     * What the body does with a cube: the pivot, the rotation (Z, then Y, then X) and back from the pivot.
     *
     * @return the matrix that takes a point of the cube, in blocks, to the space of its group
     */
    static Matrix4f cubeMatrix(ModelCube cube)
    {
        return new Matrix4f()
            .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
            .rotateZ(MathUtils.toRad(cube.rotate.z))
            .rotateY(MathUtils.toRad(cube.rotate.y))
            .rotateX(MathUtils.toRad(cube.rotate.x))
            .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F);
    }

    /**
     * @param inflate how far the shell stands from the cubes, in model pixels
     * @param filters which faces are made
     * @return the shell of every group that has cubes, as a VAO in the space of the group; must run on the render thread
     */
    public static Map<ModelGroup, ModelVAO> build(Model model, float inflate, OutlineShellFilters filters)
    {
        Map<ModelGroup, ModelVAO> shells = new HashMap<>();
        Pixels pixels = filters.texture() == null ? null : load(filters.texture());
        OutlineFaceSelection.Alpha alpha = pixels == null ? null : alphaOf(pixels);

        try
        {
            for (ModelGroup group : model.getAllGroups())
            {
                if (group.cubes.isEmpty())
                {
                    continue;
                }

                boolean[][] keep = OutlineFaceSelection.select(group.cubes, inflate, filters.minBlock(), filters.omitInner(), alpha, model.textureWidth, model.textureHeight);
                float[][][][] rects = new float[group.cubes.size()][NORMALS.length][][];
                int count = 0;

                /* A face with some transparent texels is made only over the opaque ones (the face of the body is not drawn there), so a program that
                 * cannot discard by the texture still leaves them out */
                for (int i = 0; i < group.cubes.size(); i++)
                {
                    for (int face = 0; face < NORMALS.length; face++)
                    {
                        if (keep[i][face])
                        {
                            rects[i][face] = filters.ownUv() && alpha != null ? OutlineShellClip.rects(shownQuad(group.cubes.get(i), face), alpha) : null;
                            count += (rects[i][face] == null ? 1 : rects[i][face].length) * VERTICES_PER_FACE;
                        }
                    }
                }

                if (count == 0)
                {
                    continue;
                }

                float[] vertices = new float[count * 3];
                float[] normals = new float[count * 3];
                float[] texCoords = new float[count * 2];
                byte[] sides = new byte[count];
                int at = 0;

                for (int i = 0; i < group.cubes.size(); i++)
                {
                    at = emit(group.cubes.get(i), inflate, keep[i], rects[i], filters.plainUv(), filters.ownUv(), vertices, normals, texCoords, sides, at);
                }

                /* The tangents are only read by a shader pack, which this geometry does not feed yet */
                shells.put(group, new ModelVAO(new ModelVAOData(vertices, normals, new float[count * 4], texCoords)).setSides(sides).setPositions(vertices));
            }
        }
        finally
        {
            if (pixels != null)
            {
                pixels.delete();
            }
        }

        return shells;
    }

    /** The value of a channel of the four corners of a face (around it) at {@code s}, {@code t} between them. */
    private static float bilerp(float[][] corners, int channel, float s, float t)
    {
        float bottom = corners[0][channel] + (corners[1][channel] - corners[0][channel]) * s;
        float top = corners[3][channel] + (corners[2][channel] - corners[3][channel]) * s;

        return bottom + (top - bottom) * t;
    }

    /** The alpha of the pixels of a texture. */
    private static OutlineFaceSelection.Alpha alphaOf(Pixels pixels)
    {
        return new OutlineFaceSelection.Alpha()
        {
            @Override
            public int width()
            {
                return pixels.width;
            }

            @Override
            public int height()
            {
                return pixels.height;
            }

            @Override
            public float at(int x, int y)
            {
                return pixels.getColor(x, y).a;
            }
        };
    }

    /** The pixels of a texture, or {@code null} when they cannot be read (then the transparency is not looked at). */
    private static Pixels load(Link texture)
    {
        if (texture instanceof MultiLink)
        {
            return null;
        }

        try
        {
            return BBSModClient.getTextures().getPixels(texture);
        }
        catch (Exception exception)
        {
            return null;
        }
    }

    /**
     * Writes the vertices of the faces of the shell of one cube that are kept; returns the next free vertex. The UV of a face are the
     * ones of the opposite face of the cube, corner by corner, because the side of the shell that is seen looks at the cube from the
     * other side (or, with {@code ownUv}, of its own face of the cube); with {@code plainUv} off, twice the side is added to the u (the own program decodes it).
     */
    private static int emit(ModelCube cube, float inflate, boolean[] keep, boolean plainUv, boolean ownUv, float[] vertices, float[] normals, float[] texCoords, int at)
    {
        return emit(cube, inflate, keep, new float[NORMALS.length][][], plainUv, ownUv, vertices, normals, texCoords, new byte[vertices.length / 3], at);
    }

    /**
     * The same with the part of each face that is made (see {@link OutlineShellClip}: {@code null} is the whole face) and the side of every vertex
     * written to {@code sides}.
     */
    private static int emit(ModelCube cube, float inflate, boolean[] keep, float[][][] rects, boolean plainUv, boolean ownUv, float[] vertices, float[] normals, float[] texCoords, byte[] sides, int at)
    {
        float grow = cube.inflate + inflate;
        float[][] bounds = {
            {(cube.origin.x - grow) / 16F, (cube.origin.y - grow) / 16F, (cube.origin.z - grow) / 16F},
            {(cube.origin.x + cube.size.x + grow) / 16F, (cube.origin.y + cube.size.y + grow) / 16F, (cube.origin.z + cube.size.z + grow) / 16F}
        };

        Matrix4f matrix = cubeMatrix(cube);
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();

        for (int face = 0; face < NORMALS.length; face++)
        {
            if (!keep[face])
            {
                continue;
            }

            /* The side that is seen is the inside of the box: its normal points inwards */
            normal.set(-NORMALS[face][0], -NORMALS[face][1], -NORMALS[face][2]);
            matrix.transformDirection(normal);

            ModelQuad ownQuad = shownQuad(cube, face);
            /* The face behind gives the UV unless the shell shows its own texture (and has one); the other one is the fallback */
            ModelQuad behind = ownUv && ownQuad != null ? null : quadOf(cube, OPPOSITE[face]);
            ModelQuad own = behind == null ? ownQuad : null;

            /* The four corners of the face: their position and their UV, which the parts of the face are interpolated from */
            float[][] corners = new float[4][5];

            for (int corner = 0; corner < 4; corner++)
            {
                int[] pick = CORNERS[face][corner];

                if (behind != null && behind.vertices.size() == 4)
                {
                    corners[corner][3] = behind.vertices.get(MATCH[face][corner]).uv.x;
                    corners[corner][4] = behind.vertices.get(MATCH[face][corner]).uv.y;
                }
                else if (own != null && own.vertices.size() == 4)
                {
                    corners[corner][3] = own.vertices.get(corner).uv.x;
                    corners[corner][4] = own.vertices.get(corner).uv.y;
                }

                position.set(bounds[pick[0]][0], bounds[pick[1]][1], bounds[pick[2]][2]);
                matrix.transformPosition(position);
                corners[corner][0] = position.x;
                corners[corner][1] = position.y;
                corners[corner][2] = position.z;
            }

            at = writeFace(corners, normal, rects[face], plainUv, face, vertices, normals, texCoords, sides, at);
        }

        return at;
    }

    /**
     * Writes the two triangles of one face of a shell (or of each part of it), inside out. Shared by the shell of a cube and by the flat shell of
     * a form with no cubes ({@link OutlineFlatShell}), so the winding, the normals and the side of every vertex are made in one place.
     *
     * @param corners the four corners of the face, going around it, as {x, y, z, u, v}
     * @param normal  the normal that is stored (the one that points into the box)
     * @param parts   the parts of the face that are made as {s0, s1, t0, t1} between the corners, or {@code null} for the whole face
     * @return the next free vertex
     */
    static int writeFace(float[][] corners, Vector3f normal, float[][] parts, boolean plainUv, int face, float[] vertices, float[] normals, float[] texCoords, byte[] sides, int at)
    {
        float[][] made = parts == null ? new float[][] {{0F, 1F, 0F, 1F}} : parts;

        for (float[] part : made)
        {
            for (int corner : TRIANGLES)
            {
                /* The corners of a face go around it: (0, 0), (1, 0), (1, 1), (0, 1) in the two directions of the part */
                float s = corner == 1 || corner == 2 ? part[1] : part[0];
                float t = corner >= 2 ? part[3] : part[2];

                for (int axis = 0; axis < 3; axis++)
                {
                    vertices[at * 3 + axis] = bilerp(corners, axis, s, t);
                    normals[at * 3 + axis] = axis == 0 ? normal.x : axis == 1 ? normal.y : normal.z;
                }

                float u = bilerp(corners, 3, s, t);

                /* The side of the cube this face belongs to rides in the u for the colors by side */
                texCoords[at * 2] = plainUv ? u : u + 2F * face;
                texCoords[at * 2 + 1] = bilerp(corners, 4, s, t);
                sides[at] = (byte) face;
                at += 1;
            }
        }

        return at;
    }
}
