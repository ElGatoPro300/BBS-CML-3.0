import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatQuad;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedMesh;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineCornerRecorder;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineWeld;

import java.util.Random;

/**
 * Checks the hull of a recorded mesh (a block, an item, a structure), without a graphics context: a cube grows by one width on each axis, a slab gets a rim and walls, a closed mesh made of
 * two blocks (the face between them left out, as the game does) grows as one piece, the welding by packed keys gives the same groups as the position rounded, and the part of the recorder
 * of the vertex consumer that does not need the game keeps the quads as the triangles the game splits them into.
 */
public class OutlineRecordedHullCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.01F;
    }

    private static float[] corner(float x, float y, float z, float[] normal, float u, float v)
    {
        return new float[] {x, y, z, normal[0], normal[1], normal[2], u, v};
    }

    /** A quad of four corners (any order around it), wound to look at {@code outward}. */
    private static void quad(OutlineRecordedMesh mesh, float[] a, float[] b, float[] c, float[] d, float[] outward)
    {
        float[] u = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float[] v = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
        float dot = (u[1] * v[2] - u[2] * v[1]) * outward[0] + (u[2] * v[0] - u[0] * v[2]) * outward[1] + (u[0] * v[1] - u[1] * v[0]) * outward[2];
        float[][] order = dot < 0F ? new float[][] {a, d, c, b} : new float[][] {a, b, c, d};
        float[] corners = new float[OutlineRecordedMesh.CORNER * 4];

        for (int i = 0; i < 4; i++)
        {
            System.arraycopy(corner(order[i][0], order[i][1], order[i][2], outward, i % 2, i / 2), 0, corners, i * OutlineRecordedMesh.CORNER, OutlineRecordedMesh.CORNER);
        }

        mesh.quad(corners);
    }

    private static float[] p(float x, float y, float z)
    {
        return new float[] {x, y, z};
    }

    /** A box from the origin to the size, each face written unless it is turned off. */
    private static void box(OutlineRecordedMesh mesh, float x, float sx, float sy, float sz, boolean west, boolean east)
    {
        if (east)
        {
            quad(mesh, p(x + sx, 0, 0), p(x + sx, sy, 0), p(x + sx, sy, sz), p(x + sx, 0, sz), p(1, 0, 0));
        }

        if (west)
        {
            quad(mesh, p(x, 0, 0), p(x, sy, 0), p(x, sy, sz), p(x, 0, sz), p(-1, 0, 0));
        }

        quad(mesh, p(x, sy, 0), p(x + sx, sy, 0), p(x + sx, sy, sz), p(x, sy, sz), p(0, 1, 0));
        quad(mesh, p(x, 0, 0), p(x + sx, 0, 0), p(x + sx, 0, sz), p(x, 0, sz), p(0, -1, 0));
        quad(mesh, p(x, 0, sz), p(x + sx, 0, sz), p(x + sx, sy, sz), p(x, sy, sz), p(0, 0, 1));
        quad(mesh, p(x, 0, 0), p(x + sx, 0, 0), p(x + sx, sy, 0), p(x, sy, 0), p(0, 0, -1));
    }

    private static void checkCube()
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();

        box(mesh, 0F, 1F, 1F, 1F, true, true);

        OutlineRecordedHull hull = new OutlineRecordedHull(mesh);

        check(mesh.vertexCount() == 36, "a cube is twelve triangles");
        check(hull.vertexCount() == 36 && hull.firstWall() == 36, "a closed cube has no copy and no wall");

        float[] out = hull.extrude(0.1F);
        float[] rest = mesh.positions();
        boolean sharp = true;

        for (int v = 0; v < 36; v++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                float push = out[v * 3 + axis] - rest[v * 3 + axis];

                sharp &= near(Math.abs(push), 0.1F) && (rest[v * 3 + axis] > 0.5F) == (push > 0F);
            }
        }

        check(sharp, "every corner of a cube grows by the distance on each axis, away from the cube");

        float[] inward = hull.inward();
        float[] normals = mesh.normals();
        boolean light = true;

        for (int v = 0; v < 36; v++)
        {
            float length = (float) Math.sqrt(inward[v * 3] * inward[v * 3] + inward[v * 3 + 1] * inward[v * 3 + 1] + inward[v * 3 + 2] * inward[v * 3 + 2]);
            float along = inward[v * 3] * normals[v * 3] + inward[v * 3 + 1] * normals[v * 3 + 1] + inward[v * 3 + 2] * normals[v * 3 + 2];

            /* The average of the normals at a corner (weighted by how many triangles use each face), turned into the cube: unit, and against the normal of the face */
            light &= near(length, 1F) && along < -0.3F;
        }

        check(light, "the normals for the light of a cube are unit and point into it");
    }

    private static void checkSlab()
    {
        /* A slab with its two big faces only, like the plane of a flat item or a carpet's top and bottom with no sides: it has a rim */
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();

        quad(mesh, p(0, 0, 0), p(1, 0, 0), p(1, 0, 1), p(0, 0, 1), p(0, 1, 0));

        OutlineRecordedHull hull = new OutlineRecordedHull(mesh);

        check(hull.vertexCount() > mesh.vertexCount(), "a sheet gets a second copy and walls on its open edges");
        check(hull.firstWall() == mesh.vertexCount() + 6, "a sheet of two triangles has a copy of each, six vertices");
        check((hull.vertexCount() - hull.firstWall()) % 6 == 0 && hull.vertexCount() > hull.firstWall(), "the walls are six vertices an open edge");

        float[] out = hull.extrude(0.25F);
        boolean above = true;
        boolean below = true;

        for (int v = 0; v < 6; v++)
        {
            above &= near(out[v * 3 + 1], 0.25F);
        }

        for (int v = 6; v < 12; v++)
        {
            below &= near(out[v * 3 + 1], -0.25F);
        }

        check(above, "the sheet itself grows to the side it looks at");
        check(below, "the copy of the sheet grows to the other side");
    }

    private static void checkClosedPair()
    {
        /* Two blocks side by side with the face between them left out: it grows as one box of the two, with no copy and no wall */
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();

        box(mesh, 0F, 1F, 1F, 1F, true, false);
        box(mesh, 1F, 1F, 1F, 1F, false, true);

        OutlineRecordedHull hull = new OutlineRecordedHull(mesh);

        check(hull.vertexCount() == mesh.vertexCount(), "the outer surface of two blocks is closed: no copy, no wall");

        float[] out = hull.extrude(0.2F);
        float[] rest = mesh.positions();
        boolean smooth = true;

        for (int v = 0; v < mesh.vertexCount(); v++)
        {
            /* The vertices on the top at x = 1 are on a flat face of the two: they only go up, not sideways */
            if (near(rest[v * 3], 1F) && near(rest[v * 3 + 1], 1F) && (near(rest[v * 3 + 2], 0F) || near(rest[v * 3 + 2], 1F)))
            {
                smooth &= near(out[v * 3], 1F);
            }
        }

        check(smooth, "a corner on the line where two faces of a surface join stays on that line");
    }

    private static void checkSharedFaces()
    {
        /* Two blocks side by side with every face written (leaves are not culled against each other): the faces they share are not on the surface of the whole */
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();

        box(mesh, 0F, 1F, 1F, 1F, true, true);
        box(mesh, 1F, 1F, 1F, 1F, true, true);

        OutlineRecordedMesh surface = mesh.withoutSharedFaces();

        check(mesh.vertexCount() == 72, "two blocks with all their faces are twelve quads");
        check(surface.vertexCount() == 60, "the two faces they share are left out: ten quads");

        OutlineRecordedHull hull = new OutlineRecordedHull(surface);

        check(hull.vertexCount() == surface.vertexCount(), "the surface of the pair is closed: no copy, no wall");

        OutlineRecordedMesh single = new OutlineRecordedMesh();

        box(single, 0F, 1F, 1F, 1F, true, true);
        check(single.withoutSharedFaces() == single, "a block alone keeps its faces");

        OutlineRecordedMesh apart = new OutlineRecordedMesh();

        box(apart, 0F, 1F, 1F, 1F, true, true);
        box(apart, 3F, 1F, 1F, 1F, true, true);
        check(apart.withoutSharedFaces().vertexCount() == 72, "two blocks that do not touch keep all their faces");
    }

    private static void checkWelding()
    {
        Random random = new Random(7L);
        int count = 30000;
        float[] positions = new float[count * 3];
        float[] normals = new float[count * 3];

        for (int i = 0; i < count; i++)
        {
            /* Every position is used by three vertices, with their own normals */
            int place = i / 3;

            positions[i * 3] = (place % 40) * 0.5F;
            positions[i * 3 + 1] = (place / 40 % 40) * 0.5F;
            positions[i * 3 + 2] = (place / 1600) * 0.5F;
            normals[i * 3 + i % 3] = 1F;
        }

        int[] numbers = OutlineWeld.number(positions, null, count);
        boolean grouped = true;

        for (int i = 0; i < count; i++)
        {
            grouped &= numbers[i] == i / 3;
        }

        check(grouped, "the vertices at one position share a number, in the order they are found");

        float[] smooth = OutlineWeld.smooth(positions, normals);
        float expected = (float) (1D / Math.sqrt(3D));

        check(near(smooth[0], expected) && near(smooth[1], expected) && near(smooth[2], expected), "the normals at one position are averaged");

        int[] owners = new int[count];

        for (int i = 0; i < count; i++)
        {
            owners[i] = i % 3;
        }

        int[] byOwner = OutlineWeld.number(positions, owners, count);
        boolean apart = byOwner[0] != byOwner[1] && byOwner[1] != byOwner[2] && byOwner[0] != byOwner[2];

        check(apart, "the vertices of different owners at one position are not one place");

        check(OutlineWeld.key(new float[] {-1.5F, 2F, 0.00001F}, 0) == OutlineWeld.key(new float[] {-1.5F, 2F, 0F}, 0), "a position is rounded to a ten thousandth");
        check(OutlineWeld.key(new float[] {-1.5F, 2F, 0F}, 0) != OutlineWeld.key(new float[] {1.5F, 2F, 0F}, 0), "a negative coordinate is not a positive one");

        /* A big mesh: a million vertices welded in a blink, with no object made for each */
        int big = 1000000;
        float[] bigPositions = new float[big * 3];
        float[] bigNormals = new float[big * 3];

        for (int i = 0; i < big; i++)
        {
            bigPositions[i * 3] = random.nextInt(60) * 0.25F;
            bigPositions[i * 3 + 1] = random.nextInt(60) * 0.25F;
            bigPositions[i * 3 + 2] = random.nextInt(60) * 0.25F;
            bigNormals[i * 3 + 1] = 1F;
        }

        long start = System.nanoTime();

        OutlineWeld.smooth(bigPositions, bigNormals);

        long millis = (System.nanoTime() - start) / 1000000L;

        System.out.println("welding of a million vertices: " + millis + " ms");
        check(millis < 3000L, "a million vertices are welded in under three seconds");
    }

    private static void checkRecorder()
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineCornerRecorder recorder = new OutlineCornerRecorder(mesh, true);

        for (int quad = 0; quad < 2; quad++)
        {
            for (int c = 0; c < 4; c++)
            {
                recorder.vertex(c, quad, 0F);
                recorder.texture(c * 0.25F, 0.5F);
                recorder.normal(0F, 0F, 1F);
            }
        }

        recorder.finish();
        check(mesh.vertexCount() == 12, "two quads are twelve vertices (four triangles)");

        float[] positions = mesh.positions();
        float[] tex = mesh.texCoords();
        float[] normals = mesh.normals();

        check(positions[3] == 1F && positions[6] == 2F && positions[9] == 0F && positions[12] == 2F && positions[15] == 3F, "a quad is split into the corners 0, 1, 2 and 0, 2, 3");
        check(tex[2] == 0.25F && tex[4] == 0.5F && tex[5] == 0.5F, "the UV of each corner is kept");
        check(normals[2] == 1F && normals[17] == 1F, "the normal of each corner is kept");
        check(positions[18 + 1] == 1F, "the second quad is kept after the first");

        OutlineRecordedMesh triangles = new OutlineRecordedMesh();
        OutlineCornerRecorder flat = new OutlineCornerRecorder(triangles, false);

        for (int c = 0; c < 3; c++)
        {
            flat.vertex(c, 0F, 0F);
            flat.normal(0F, 1F, 0F);
        }

        flat.finish();
        flat.finish();
        check(triangles.vertexCount() == 3, "a triangle is kept once, however many times the draw is finished");
    }

    /** A rectangle of the sprite, wound as the game winds the front (+z) or the back (-z) of a generated item, at a depth. */
    private static void sprite(OutlineRecordedMesh mesh, float width, float height, float z, boolean front, float u0, float v0, float u1, float v1)
    {
        float[] n = {0F, 0F, front ? 1F : -1F};
        float[][] c = front
            ? new float[][] {corner(0, height, z, n, u0, v0), corner(0, 0, z, n, u0, v1), corner(width, 0, z, n, u1, v1), corner(width, height, z, n, u1, v0)}
            : new float[][] {corner(0, height, z, n, u0, v0), corner(width, height, z, n, u1, v0), corner(width, 0, z, n, u1, v1), corner(0, 0, z, n, u0, v1)};
        float[] corners = new float[OutlineRecordedMesh.CORNER * 4];

        for (int i = 0; i < 4; i++)
        {
            System.arraycopy(c[i], 0, corners, i * OutlineRecordedMesh.CORNER, OutlineRecordedMesh.CORNER);
        }

        mesh.quad(corners);
    }

    private static void checkFlatSprite()
    {
        /* A generated item: the sprite on the front and the back of a slab a sixteenth thick, and a strip on one edge */
        OutlineRecordedMesh slab = new OutlineRecordedMesh();

        sprite(slab, 1F, 1F, 0.53125F, true, 0.25F, 0.5F, 0.3125F, 0.5625F);
        sprite(slab, 1F, 1F, 0.46875F, false, 0.25F, 0.5F, 0.3125F, 0.5625F);
        quad(slab, p(0, 0, 0.46875F), p(0, 0, 0.53125F), p(0, 1, 0.53125F), p(0, 1, 0.46875F), p(-1, 0, 0));

        OutlineFlatQuad flat = OutlineFlatQuad.of(slab);

        check(flat != null, "a thin slab with a rectangle on each side is a flat sprite");

        if (flat != null)
        {
            float[] xy = flat.quadXY();
            float[] uv = flat.uvXY();
            float[] plane = flat.plane();

            check(near(xy[0], 0F) && near(xy[1], 1F) && near(xy[2], 1F) && near(xy[3], 1F) && near(xy[4], 0F) && near(xy[5], 0F) && near(xy[6], 1F) && near(xy[7], 0F), "the rectangle is one block, top left first");
            check(near(uv[0], 0.25F) && near(uv[1], 0.5F) && near(uv[2], 0.3125F) && near(uv[3], 0.5F) && near(uv[4], 0.25F) && near(uv[5], 0.5625F) && near(uv[6], 0.3125F) && near(uv[7], 0.5625F), "the UV follow the corners: the top of the sprite is the lowest v");
            check(near(plane[0], 1F) && near(plane[5], 1F) && near(Math.abs(plane[10]), 1F), "the plane takes x along the right edge, y along the up edge and z along the normal");
            check(near(plane[14], 0.5F), "the plane is in the middle of the thickness");
        }

        OutlineRecordedMesh cube = new OutlineRecordedMesh();

        box(cube, 0F, 1F, 1F, 1F, true, true);
        check(OutlineFlatQuad.of(cube) == null, "a cube is not a flat sprite");

        OutlineRecordedMesh sheet = new OutlineRecordedMesh();

        sprite(sheet, 1F, 1F, 0F, true, 0F, 0F, 1F, 1F);
        check(OutlineFlatQuad.of(sheet) == null, "a sheet with no back is not a slab");
        check(OutlineFlatQuad.of(new OutlineRecordedMesh()) == null, "an empty mesh is not a sprite");
    }

    public static void main(String[] args)
    {
        checkCube();
        checkSlab();
        checkClosedPair();
        checkSharedFaces();
        checkWelding();
        checkRecorder();
        checkFlatSprite();

        if (failures > 0)
        {
            System.out.println(failures + " checks failed");
            System.exit(1);
        }

        System.out.println("outline recorded hull: all checks passed");
    }
}
