package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.cubic.round.CubeRounding;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.mixin.client.ModelPartCuboidAccessor;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.platform.CuboidFaces;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A cuboid with the matrix of the part that drew it, its box in the units of the model (sixteenths of a block) and the UV of the four corners of each of the six faces of the
 * shell, as the shell shows them (those of the opposite face), or {@code null} when the cuboid has no quads to read.
 */
final class OutlineMobCuboid
{
    /** The ones of the holes of the flat ones. */
    private static final HolePictures PICTURES = new HolePictures(64);

    final Matrix4f matrix;
    final float[] box;
    final float[][][] uv;
    /** Whether every corner of every face has a UV: a cuboid that has not is drawn with no texture (a made-up UV would clip the outline at random). */
    final boolean uvComplete;
    /** The rectangles of a cuboid with no thickness along an axis (a tail, a sheet), one for each of its two faces; empty for any other cuboid. */
    final List<FlatFace> flat;
    final RenderType layer;
    /** The bone of the mob the cuboid belongs to, or {@code null} for a part that is no bone. */
    final String bone;

    /** What a geometry modifier did to the cuboid, which the matrix has too, or {@code null}. */
    private final Matrix4f stretch;
    /** What a geometry modifier does to the points of the cuboid, in its space (in blocks), or {@code null}. */
    final BoneDeform deform;
    /** How its edges are rounded, in its space (in blocks), or {@code null}. */
    final CubeRounding rounding;
    private final Map<FlatFace, FlatMesh> surfaces;

    private OutlineMobCuboid(Matrix4f matrix, float[] box, float[][][] uv, boolean uvComplete, List<FlatFace> flat, RenderType layer, String bone, Matrix4f stretch, BoneDeform deform, CubeRounding rounding)
    {
        this.rounding = rounding;
        this.matrix = matrix;
        this.box = box;
        this.uv = uv;
        this.uvComplete = uvComplete;
        this.flat = flat;
        this.layer = layer;
        this.bone = bone;
        this.stretch = stretch;
        this.deform = deform;
        this.surfaces = flat.isEmpty() ? Map.of() : new IdentityHashMap<>(flat.size());
    }

    AABB bounds()
    {
        return AABB.fromTwoPoints(this.box[0] / 16F, this.box[1] / 16F, this.box[2] / 16F, this.box[3] / 16F, this.box[4] / 16F, this.box[5] / 16F);
    }

    /** @return the matrix a face of a flat cuboid is drawn with */
    Matrix4f flatMatrix(FlatFace face)
    {
        return new Matrix4f(this.matrix).mul(face.plane());
    }

    /** @return the face of a flat cuboid as it is drawn, with what a geometry modifier does to its points */
    FlatMesh surface(FlatFace face)
    {
        return this.surfaces.computeIfAbsent(face, (key) ->
        {
            BoneDeform own = this.deform == null ? null : BoneDeform.of(this.deform.chain(), new Matrix4f(this.deform.toRoot()).mul(face.plane()), this.deform.body());

            return FlatMesh.moved(this.flatMatrix(face), this.stretch, own, face.quadXY(), face.uvXY(), null, true, face.behind(), PICTURES).outlined();
        });
    }

    /** @return the matrix for a shell at a distance (in blocks) from the cuboid: as thick as if the cuboid had not been stretched */
    Matrix4f around(float distance)
    {
        if (this.stretch == null)
        {
            return this.matrix;
        }

        Matrix4f posed = new Matrix4f(this.stretch).invert().mul(this.matrix);
        GroupShape shape = new GroupShape(new Matrix4f(posed).invert().mul(this.matrix), null);
        Matrix4f shell = posed.mul(shape.around(this.bounds(), distance).position());

        return shell.isFinite() ? shell : this.matrix;
    }

    /** The faces of the shell as {@code OutlineShellBuilder} orders them: the axis their normal is along and whether they stand at the maximum. */
    private static final int[][] FACES = {{2, 0}, {0, 1}, {2, 1}, {0, 0}, {1, 1}, {1, 0}};
    private static final float EPSILON = 1.0E-3F;

    /**
     * @param stretch what a geometry modifier did to it, which the matrix has too, or {@code null}
     * @param deform  what one does to its points besides, or {@code null}
     * @param edges   how much its edges are rounded, or {@code null}
     */
    static OutlineMobCuboid of(ModelPart.Cube cuboid, Matrix4f matrix, RenderType layer, String bone, Matrix4f stretch, BoneDeform deform, EdgeAmount edges)
    {
        ModelPart.Polygon[] quads = ((ModelPartCuboidAccessor) cuboid).bbs$sides();
        float[] box = {cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ};

        if (quads == null || quads.length == 0)
        {
            return new OutlineMobCuboid(matrix, box, null, false, List.of(), layer, bone, stretch, deform, null);
        }

        /* The vertices include the dilation of the cuboid (armor, outer layers), which the fields of the box do not */
        box = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        for (ModelPart.Polygon quad : quads)
        {
            for (ModelPart.Vertex vertex : CuboidFaces.corners(quad))
            {
                box[0] = Math.min(box[0], CuboidFaces.x(vertex));
                box[1] = Math.min(box[1], CuboidFaces.y(vertex));
                box[2] = Math.min(box[2], CuboidFaces.z(vertex));
                box[3] = Math.max(box[3], CuboidFaces.x(vertex));
                box[4] = Math.max(box[4], CuboidFaces.y(vertex));
                box[5] = Math.max(box[5], CuboidFaces.z(vertex));
            }
        }

        /* The quad of each face, found by where its vertices stand: all on the minimum or the maximum of one axis. A cuboid with no thickness along an axis (a tail, a
         * sheet) has both of its quads on both sides, so there the direction the game gives the quad (its sign along the axis) says which face it is */
        ModelPart.Polygon[] byFace = new ModelPart.Polygon[FACES.length];

        for (ModelPart.Polygon quad : quads)
        {
            int axis = Math.abs(CuboidFaces.normal(quad).x()) >= Math.abs(CuboidFaces.normal(quad).y()) && Math.abs(CuboidFaces.normal(quad).x()) >= Math.abs(CuboidFaces.normal(quad).z()) ? 0 : Math.abs(CuboidFaces.normal(quad).y()) >= Math.abs(CuboidFaces.normal(quad).z()) ? 1 : 2;
            boolean flat = box[3 + axis] - box[axis] < EPSILON;
            boolean max;

            if (flat)
            {
                max = component(CuboidFaces.normal(quad), axis) > 0F;
            }
            else
            {
                float at = 0F;

                for (ModelPart.Vertex vertex : CuboidFaces.corners(quad))
                {
                    at += component(vertex, axis) / CuboidFaces.corners(quad).length;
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
            ModelPart.Polygon own = byFace[face];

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
                for (ModelPart.Vertex vertex : CuboidFaces.corners(own))
                {
                    boolean same = true;

                    for (int axis = 0; axis < 3; axis++)
                    {
                        if (axis != FACES[face][0])
                        {
                            same &= Math.abs(component(vertex, axis) - (pick[axis] == 0 ? box[axis] : box[3 + axis])) < EPSILON;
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
                    uv[face][corner][0] = CuboidFaces.u(match);
                    uv[face][corner][1] = CuboidFaces.v(match);
                }
            }
        }

        return new OutlineMobCuboid(matrix, box, uv, complete, flatFaces(quads, box), layer, bone, stretch, deform, edges == null ? null : roundingOf(edges, matrix, box, byFace));
    }

    private static CubeRounding roundingOf(EdgeAmount edges, Matrix4f matrix, float[] box, ModelPart.Polygon[] byFace)
    {
        boolean[] sharp = new boolean[6];

        for (int face = 0; face < FACES.length; face++)
        {
            sharp[sideOf(face)] = byFace[face] == null;
        }

        return edges.of(new Vector3f(box[0], box[1], box[2]).div(16F), new Vector3f(box[3], box[4], box[5]).div(16F), matrix, sharp);
    }

    /** @return the side of the box ({@link CubeRounding}) of a face of the shell */
    static int sideOf(int face)
    {
        return FACES[face][0] + FACES[face][1] * 3;
    }

    /**
     * A face of a flat cuboid as a rectangle: its corners (top left, top right, bottom left, bottom right) and their UV as the flat forms take them, with the matrix
     * that takes the rectangle (in blocks, on the plane of the cuboid) to the space of the cuboid. The rectangle is laid out so that its first edge is the one the u of the texture runs along.
     *
     * @param behind whether it looks to the other side of the plane
     */
    record FlatFace(float[] quadXY, float[] uvXY, Matrix4f plane, boolean behind)
    {}

    /** @return the faces of the cuboid as rectangles when it is flat along exactly one axis, or none */
    private static List<FlatFace> flatFaces(ModelPart.Polygon[] quads, float[] box)
    {
        int flat = -1;

        for (int axis = 0; axis < 3; axis++)
        {
            if (box[3 + axis] - box[axis] < EPSILON)
            {
                if (flat >= 0)
                {
                    return List.of();
                }

                flat = axis;
            }
        }

        if (flat < 0)
        {
            return List.of();
        }

        int b = flat == 0 ? 1 : 0;
        int c = flat == 2 ? 1 : 2;
        List<FlatFace> faces = new ArrayList<>();

        for (ModelPart.Polygon quad : quads)
        {
            float dx = Math.abs(CuboidFaces.normal(quad).x());
            float dy = Math.abs(CuboidFaces.normal(quad).y());
            float dz = Math.abs(CuboidFaces.normal(quad).z());
            int axis = dx >= dy && dx >= dz ? 0 : dy >= dz ? 1 : 2;

            if (axis != flat)
            {
                continue;
            }

            /* The axis the u of the texture runs along is the first one of the rectangle */
            ModelPart.Vertex low = vertexAt(quad, b, box[b], c, box[c]);
            ModelPart.Vertex high = vertexAt(quad, b, box[3 + b], c, box[c]);

            if (low == null || high == null)
            {
                continue;
            }

            int x = Math.abs(CuboidFaces.u(high) - CuboidFaces.u(low)) > 1.0E-6F ? b : c;
            int y = x == b ? c : b;
            ModelPart.Vertex[] corners = {
                vertexAt(quad, x, box[x], y, box[3 + y]), vertexAt(quad, x, box[3 + x], y, box[3 + y]),
                vertexAt(quad, x, box[x], y, box[y]), vertexAt(quad, x, box[3 + x], y, box[y])
            };

            if (corners[0] == null || corners[1] == null || corners[2] == null || corners[3] == null)
            {
                continue;
            }

            float[] quadXY = {box[x] / 16F, box[3 + y] / 16F, box[3 + x] / 16F, box[3 + y] / 16F, box[x] / 16F, box[y] / 16F, box[3 + x] / 16F, box[y] / 16F};
            float[] uvXY = new float[8];

            for (int i = 0; i < 4; i++)
            {
                uvXY[i * 2] = CuboidFaces.u(corners[i]);
                uvXY[i * 2 + 1] = CuboidFaces.v(corners[i]);
            }

            /* Column by column: the x of the rectangle along its axis, the y along the other, the z along the thickness, on the plane of the cuboid */
            float[] columns = new float[16];

            columns[x] = 1F;
            columns[4 + y] = 1F;
            columns[8 + flat] = 1F;
            columns[12 + flat] = box[flat] / 16F;
            columns[15] = 1F;

            faces.add(new FlatFace(quadXY, uvXY, new Matrix4f().set(columns), component(CuboidFaces.normal(quad), flat) < 0F));
        }

        return faces;
    }

    /** @return the vertex of a quad at these two coordinates (on the two axes), or {@code null} */
    private static ModelPart.Vertex vertexAt(ModelPart.Polygon quad, int axisA, float a, int axisB, float b)
    {
        for (ModelPart.Vertex vertex : CuboidFaces.corners(quad))
        {
            if (Math.abs(component(vertex, axisA) - a) < EPSILON && Math.abs(component(vertex, axisB) - b) < EPSILON)
            {
                return vertex;
            }
        }

        return null;
    }

    private static float component(Vector3fc vector, int axis)
    {
        return axis == 0 ? vector.x() : axis == 1 ? vector.y() : vector.z();
    }

    private static float component(ModelPart.Vertex corner, int axis)
    {
        return axis == 0 ? CuboidFaces.x(corner) : axis == 1 ? CuboidFaces.y(corner) : CuboidFaces.z(corner);
    }
}
