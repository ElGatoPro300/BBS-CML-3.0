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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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

    /** How far, in model pixels, the shell of a flat bone stands from its plane on each side. */
    private static final float FLAT_DEPTH = 0.03F;

    private OutlineShellBuilder()
    {}

    /** The mesh of the walls of the flat bones of a group, which is made apart from the shell so each wall can be seen only from its side. */
    private static final class WallMesh
    {
        final float[] vertices;
        final float[] normals;
        final float[] texCoords;
        final byte[] sides;
        /** The pieces: the first vertex, the count and the plane of the face (normal and d) of each set of walls. */
        final List<float[]> pieces = new ArrayList<>();
        int at;

        WallMesh(int count)
        {
            this.vertices = new float[count * 3];
            this.normals = new float[count * 3];
            this.texCoords = new float[count * 2];
            this.sides = new byte[count];
        }
    }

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

    /** @return the box of a cube grown by the given amounts on each axis, in blocks */
    private static float[][] boundsOf(ModelCube cube, float growX, float growY, float growZ)
    {
        return new float[][] {
            {(cube.origin.x - growX) / 16F, (cube.origin.y - growY) / 16F, (cube.origin.z - growZ) / 16F},
            {(cube.origin.x + cube.size.x + growX) / 16F, (cube.origin.y + cube.size.y + growY) / 16F, (cube.origin.z + cube.size.z + growZ) / 16F}
        };
    }

    /** @return whether a face is on the plane of a flat bone (the faces the shell of a flat bone is made of) */
    private static boolean isPlaneFace(ModelCube cube, int face)
    {
        int flat = OutlineFaceSelection.flatAxis(cube);

        return flat >= 0 && (face == 0 || face == 2 ? flat == 2 : face == 1 || face == 3 ? flat == 0 : flat == 1);
    }

    /** @return the length in model pixels of the side of a face that goes from its corner 0 to the corner {@code to} */
    private static float sideLength(ModelCube cube, int face, int to)
    {
        float[] size = {cube.size.x, cube.size.y, cube.size.z};
        float length = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            length += Math.abs(CORNERS[face][to][axis] - CORNERS[face][0][axis]) * size[axis];
        }

        return length;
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

        for (ModelQuad quad : cube.getSides())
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
                /* The UV of the ring of a flat bone for the route of a shader pack (an opaque texel), see OutlineShellClip#anchor */
                float[][][] anchors = new float[group.cubes.size()][NORMALS.length][];
                /* The walls of a flat bone along the contour of its texels (see OutlineShellClip#grownWalls), for the face of each pair that is made first */
                float[][][][] walls = new float[group.cubes.size()][NORMALS.length][][];
                int wallCount = 0;
                int count = 0;

                /* A face with some transparent texels is made only over the opaque ones (the face of the body is not drawn there), so a program that
                 * cannot discard by the texture still leaves them out */
                for (int i = 0; i < group.cubes.size(); i++)
                {
                    for (int face = 0; face < NORMALS.length; face++)
                    {
                        if (keep[i][face])
                        {
                            ModelCube cube = group.cubes.get(i);

                            if (filters.ownUv() && alpha != null && isPlaneFace(cube, face))
                            {
                                /* A face of a flat bone: its silhouette grown by the width from the edge of each texel; null (the whole grown face) when it cannot be cut */
                                rects[i][face] = OutlineShellClip.grownRects(shownQuad(cube, face), alpha, cube.inflate + inflate, sideLength(cube, face, 1), sideLength(cube, face, 3));

                                if (filters.anchored() && rects[i][face] != null && rects[i][face].length > 0)
                                {
                                    anchors[i][face] = OutlineShellClip.anchor(shownQuad(cube, face), alpha);
                                }

                                if (filters.walls() && rects[i][face] != null && rects[i][face].length > 0)
                                {
                                    walls[i][face] = OutlineShellClip.grownWalls(shownQuad(cube, face), alpha, cube.inflate + inflate, sideLength(cube, face, 1), sideLength(cube, face, 3));
                                    wallCount += (walls[i][face] == null ? 0 : walls[i][face].length) * 2 * VERTICES_PER_FACE;
                                }
                            }
                            else
                            {
                                rects[i][face] = filters.ownUv() && alpha != null ? OutlineShellClip.rects(shownQuad(cube, face), alpha) : null;
                            }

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
                WallMesh wallMesh = new WallMesh(wallCount);

                /* The shells of the cubes of a group go in one draw with no depth between them, so the last one emitted is on top: the biggest cube (an overlay around another) goes first and
                 * the one inside it last, which is the nearer of the two shells seen from outside */
                List<ModelCube> emitted = new ArrayList<>();
                int[] ends = new int[group.cubes.size()];

                for (int i : emitOrder(group.cubes))
                {
                    at = emit(group.cubes.get(i), inflate, keep[i], rects[i], anchors[i], walls[i], wallMesh, filters.plainUv(), filters.ownUv(), vertices, normals, texCoords, sides, at);
                    ends[emitted.size()] = at;
                    emitted.add(group.cubes.get(i));
                }

                OutlineRoundShell.Shell made = OutlineRoundShell.of(new OutlineRoundShell.Shell(vertices, normals, texCoords, sides), emitted, ends, inflate / 16F);

                /* The tangents are only read by a shader pack, which this geometry does not feed yet */
                ModelVAOData data = new ModelVAOData(made.vertices(), made.normals(), new float[made.sides().length * 4], made.texCoords());
                ModelVAO shell = new ModelVAO(data).setData(data).setSides(made.sides()).setPositions(made.vertices());

                if (wallMesh.at > 0)
                {
                    ModelVAOData wallData = new ModelVAOData(wallMesh.vertices, wallMesh.normals, new float[wallMesh.at * 4], wallMesh.texCoords);
                    ModelVAO wallVao = new ModelVAO(wallData).setData(wallData).setSides(wallMesh.sides).setPositions(wallMesh.vertices);
                    int pieces = wallMesh.pieces.size();
                    int[] first = new int[pieces];
                    int[] counts = new int[pieces];
                    float[] planes = new float[pieces * 4];

                    for (int piece = 0; piece < pieces; piece++)
                    {
                        float[] set = wallMesh.pieces.get(piece);

                        first[piece] = (int) set[0];
                        counts[piece] = (int) set[1];
                        System.arraycopy(set, 2, planes, piece * 4, 4);
                    }

                    wallVao.setPieces(first, counts, new float[pieces * 3]);
                    shell.setWalls(wallVao.setPlanes(planes));
                }

                shells.put(group, shell);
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

    /** The indices of the cubes of a group in the order their shells are emitted: the biggest first (volume with the inflate of the cube); equal cubes keep their place. */
    private static int[] emitOrder(List<ModelCube> cubes)
    {
        int[] order = new int[cubes.size()];
        float[] volumes = new float[order.length];

        for (int i = 0; i < order.length; i++)
        {
            ModelCube cube = cubes.get(i);

            order[i] = i;
            volumes[i] = (cube.size.x + cube.inflate * 2F) * (cube.size.y + cube.inflate * 2F) * (cube.size.z + cube.inflate * 2F);
        }

        /* A group has a few cubes, and the insertion sort is stable */
        for (int i = 1; i < order.length; i++)
        {
            int value = order[i];
            int j = i - 1;

            while (j >= 0 && volumes[order[j]] < volumes[value])
            {
                order[j + 1] = order[j];
                j -= 1;
            }

            order[j + 1] = value;
        }

        return order;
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
        return emit(cube, inflate, keep, new float[NORMALS.length][][], new float[NORMALS.length][], new float[NORMALS.length][][], new WallMesh(0), plainUv, ownUv, vertices, normals, texCoords, new byte[vertices.length / 3], at);
    }

    /**
     * The same with the part of each face that is made (see {@link OutlineShellClip}: {@code null} is the whole face) and the side of every vertex
     * written to {@code sides}.
     */
    private static int emit(ModelCube cube, float inflate, boolean[] keep, float[][][] rects, float[][] anchors, float[][][] walls, WallMesh wallMesh, boolean plainUv, boolean ownUv, float[] vertices, float[] normals, float[] texCoords, byte[] sides, int at)
    {
        float grow = cube.inflate + inflate;
        /* A flat bone has its shell in its own plane (a sliver behind it, to keep it apart from the body in the depth test), not a width away from it: the outline is at the height of the
         * part, around it */
        int flat = OutlineFaceSelection.flatAxis(cube);
        float[][] bounds = boundsOf(cube, flat == 0 ? FLAT_DEPTH : grow, flat == 1 ? FLAT_DEPTH : grow, flat == 2 ? FLAT_DEPTH : grow);
        /* The face of a flat bone that is cut by its texels is made on the edge of the part, and its parts go past it by the width: where the part is, the outline is */
        float[][] exactBounds = flat < 0 ? null : boundsOf(cube, flat == 0 ? FLAT_DEPTH : 0F, flat == 1 ? FLAT_DEPTH : 0F, flat == 2 ? FLAT_DEPTH : 0F);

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
            boolean exact = exactBounds != null && rects[face] != null && isPlaneFace(cube, face);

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

                float[][] box = exact ? exactBounds : bounds;

                position.set(box[pick[0]][0], box[pick[1]][1], box[pick[2]][2]);
                matrix.transformPosition(position);
                corners[corner][0] = position.x;
                corners[corner][1] = position.y;
                corners[corner][2] = position.z;
            }

            /* A program that cuts by the texture it has bound would discard the ring that is past the texels: its UV is an opaque texel */
            if (exact && plainUv && anchors[face] != null)
            {
                for (int corner = 0; corner < 4; corner++)
                {
                    corners[corner][3] = anchors[face][0];
                    corners[corner][4] = anchors[face][1];
                }
            }

            at = writeFace(corners, normal, rects[face], plainUv, face, exact, vertices, normals, texCoords, sides, at);

            if (exact && walls[face] != null)
            {
                emitWalls(cube, face, walls[face], (cube.inflate + inflate) / 2F / 16F, exactBounds, matrix, anchors[face], ownQuad, plainUv, wallMesh);
            }
        }

        return at;
    }

    /**
     * The walls of a flat bone along its contour, each a quad that stands on the plane and reaches {@code half} to each side of it, made twice: the inner surface (seen from the other side of
     * the part, with the side the wall is on) and the outer one (seen from outside, with the side across), as the walls of the flat parts of a mob are in the Faces mode.
     */
    private static void emitWalls(ModelCube cube, int face, float[][] walls, float half, float[][] bounds, Matrix4f matrix, float[] anchor, ModelQuad shown, boolean plainUv, WallMesh mesh)
    {
        Vector3f origin = new Vector3f();
        Vector3f first = new Vector3f();
        Vector3f second = new Vector3f();
        Vector3f across = new Vector3f();
        Vector3f outward = new Vector3f();
        Vector3f cross = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f lift = new Vector3f(NORMALS[face][0], NORMALS[face][1], NORMALS[face][2]).mul(half);
        float[] c0 = corner(bounds, face, 0);
        float[] c1 = corner(bounds, face, 1);
        float[] c3 = corner(bounds, face, 3);

        origin.set(c0[0], c0[1], c0[2]);
        first.set(c1[0] - c0[0], c1[1] - c0[1], c1[2] - c0[2]);
        second.set(c3[0] - c0[0], c3[1] - c0[1], c3[2] - c0[2]);

        /* The plane of the face of the shell these walls follow, in the space of the group: the walls are seen from the side across it */
        Vector3f planeNormal = matrix.transformDirection(new Vector3f(NORMALS[face][0], NORMALS[face][1], NORMALS[face][2])).normalize();
        float planeD = planeNormal.dot(matrix.transformPosition(new Vector3f(origin)));

        /* The UV the face has at its corners, which goes on past its edge: the walls have the UV of the place of the face they stand on, so the glint (which reads the UV as the coordinate of its
         * pattern under a pack) is the one of the face, not one color */
        float[][] uvCorners = new float[4][5];

        if (shown != null && shown.vertices.size() == 4)
        {
            for (int corner = 0; corner < 4; corner++)
            {
                uvCorners[corner][3] = shown.vertices.get(corner).uv.x;
                uvCorners[corner][4] = shown.vertices.get(corner).uv.y;
            }
        }

        int setStart = mesh.at;

        for (float[] wall : walls)
        {
            Vector3f a = new Vector3f(origin).fma(wall[0], first).fma(wall[1], second);
            Vector3f b = new Vector3f(origin).fma(wall[2], first).fma(wall[3], second);

            outward.set(first).mul(wall[4]).fma(wall[5], second);

            if (outward.lengthSquared() <= 0F)
            {
                continue;
            }

            outward.normalize();

            /* The side the wall is on: the axis the outward direction goes along most, with its sign */
            int side = sideOfDirection(outward);

            float[][] quad = new float[4][5];
            Vector3f[] points = {new Vector3f(a).sub(lift), new Vector3f(b).sub(lift), new Vector3f(b).add(lift), new Vector3f(a).add(lift)};
            float[][] uvs = {
                {bilerp(uvCorners, 3, wall[0], wall[1]), bilerp(uvCorners, 4, wall[0], wall[1])},
                {bilerp(uvCorners, 3, wall[2], wall[3]), bilerp(uvCorners, 4, wall[2], wall[3])},
                {bilerp(uvCorners, 3, wall[2], wall[3]), bilerp(uvCorners, 4, wall[2], wall[3])},
                {bilerp(uvCorners, 3, wall[0], wall[1]), bilerp(uvCorners, 4, wall[0], wall[1])}
            };

            /* The corners go around the quad counterclockwise seen from outside, as the faces of a cube do: if they go the other way they are turned */
            across.set(points[1]).sub(points[0]);
            cross.set(across).cross(new Vector3f(points[3]).sub(points[0]));

            boolean turned = cross.dot(outward) < 0F;

            for (int surface = 0; surface < 2; surface++)
            {
                for (int corner = 0; corner < 4; corner++)
                {
                    /* The outer surface is the inner one with its corners the other way round */
                    int pick = (surface == 0) != turned ? corner : 3 - corner;
                    Vector3f point = new Vector3f(points[pick]);

                    matrix.transformPosition(point);
                    quad[corner][0] = point.x;
                    quad[corner][1] = point.y;
                    quad[corner][2] = point.z;
                    /* The color under a pack has the UV of an opaque texel (its program cuts by the texture); the glint has the UV of the place of the face */
                    quad[corner][3] = !plainUv ? 0F : anchor != null ? anchor[0] : uvs[pick][0];
                    quad[corner][4] = !plainUv ? 0F : anchor != null ? anchor[1] : uvs[pick][1];
                }

                /* The normal that is stored points into the box: across the wall for the inner surface, out of it for the outer one */
                normal.set(outward).mul(surface == 0 ? -1F : 1F);
                matrix.transformDirection(normal);

                mesh.at = writeFace(quad, normal, null, plainUv, surface == 0 ? side : OPPOSITE[side], true, mesh.vertices, mesh.normals, mesh.texCoords, mesh.sides, mesh.at);
            }
        }

        if (mesh.at > setStart)
        {
            mesh.pieces.add(new float[] {setStart, mesh.at - setStart, planeNormal.x, planeNormal.y, planeNormal.z, planeD});
        }
    }

    /** @return the point of a corner of a face in the box, in blocks */
    private static float[] corner(float[][] bounds, int face, int corner)
    {
        int[] pick = CORNERS[face][corner];

        return new float[] {bounds[pick[0]][0], bounds[pick[1]][1], bounds[pick[2]][2]};
    }

    /** @return the face whose outward normal a direction goes along most */
    private static int sideOfDirection(Vector3f direction)
    {
        float x = Math.abs(direction.x);
        float y = Math.abs(direction.y);
        float z = Math.abs(direction.z);

        if (x >= y && x >= z)
        {
            return direction.x > 0F ? 1 : 3;
        }

        return y >= z ? (direction.y > 0F ? 4 : 5) : (direction.z > 0F ? 2 : 0);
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
        return writeFace(corners, normal, parts, plainUv, face, false, vertices, normals, texCoords, sides, at);
    }

    /** @param exact whether the face is made exactly over the edge of the texels (a flat bone): its code carries 8 more, which the program reads as "the texture neither cuts nor colors it" */
    static int writeFace(float[][] corners, Vector3f normal, float[][] parts, boolean plainUv, int face, boolean exact, float[] vertices, float[] normals, float[] texCoords, byte[] sides, int at)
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
                texCoords[at * 2] = plainUv ? u : u + 2F * (face + (exact ? 8 : 0));
                texCoords[at * 2 + 1] = bilerp(corners, 4, s, t);
                sides[at] = (byte) face;
                at += 1;
            }
        }

        return at;
    }
}
