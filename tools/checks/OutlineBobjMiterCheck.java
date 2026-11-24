import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBobjMiter;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks the directions the hull of a BOBJ mesh grows along, without a graphics context: a box keeps its corners sharp and its faces at the
 * distance asked, a sheet gets a rim all around it, and a sheet with two sides grows each side away from the other.
 */
public class OutlineBobjMiterCheck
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

    /** The triangles and the vertex normals of a mesh, built face by face. */
    private static class Mesh
    {
        final List<float[]> positions = new ArrayList<>();
        final List<float[]> normals = new ArrayList<>();

        /** A quad given in any order around it; its winding is turned to look at {@code outward}. */
        void quad(float[] a, float[] b, float[] c, float[] d, float[] outward)
        {
            float[] u = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            float[] v = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
            float[] cross = {u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]};
            boolean flip = cross[0] * outward[0] + cross[1] * outward[1] + cross[2] * outward[2] < 0F;
            float[][] corners = flip ? new float[][] {a, c, b, a, d, c} : new float[][] {a, b, c, a, c, d};

            for (float[] corner : corners)
            {
                this.positions.add(corner);
                this.normals.add(outward);
            }
        }

        float[] positions()
        {
            float[] out = new float[this.positions.size() * 3];

            for (int i = 0; i < this.positions.size(); i++)
            {
                System.arraycopy(this.positions.get(i), 0, out, i * 3, 3);
            }

            return out;
        }

        float[] normals()
        {
            float[] out = new float[this.normals.size() * 3];

            for (int i = 0; i < this.normals.size(); i++)
            {
                System.arraycopy(this.normals.get(i), 0, out, i * 3, 3);
            }

            return out;
        }
    }

    private static float[] p(float x, float y, float z)
    {
        return new float[] {x, y, z};
    }

    private static Mesh box()
    {
        Mesh mesh = new Mesh();

        mesh.quad(p(1, 0, 0), p(1, 1, 0), p(1, 1, 1), p(1, 0, 1), p(1, 0, 0));
        mesh.quad(p(0, 0, 0), p(0, 1, 0), p(0, 1, 1), p(0, 0, 1), p(-1, 0, 0));
        mesh.quad(p(0, 1, 0), p(1, 1, 0), p(1, 1, 1), p(0, 1, 1), p(0, 1, 0));
        mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 0, 1), p(0, 0, 1), p(0, -1, 0));
        mesh.quad(p(0, 0, 1), p(1, 0, 1), p(1, 1, 1), p(0, 1, 1), p(0, 0, 1));
        mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 1, 0), p(0, 1, 0), p(0, 0, -1));

        return mesh;
    }

    private static void checkBox()
    {
        Mesh mesh = box();
        float[] rest = mesh.positions();
        OutlineBobjMiter miter = new OutlineBobjMiter(rest, mesh.normals());
        float[] out = new float[rest.length];

        miter.directions(rest, out, new float[0]);
        check(miter.backs().length == 0, "a closed box has no open edge");

        boolean sharp = true;
        boolean distance = true;

        for (int v = 0; v < rest.length / 3; v++)
        {
            /* A corner of the box goes by one width along each of the three axes, away from the box */
            sharp &= near(Math.abs(out[v * 3]), 1F) && near(Math.abs(out[v * 3 + 1]), 1F) && near(Math.abs(out[v * 3 + 2]), 1F);
            sharp &= (rest[v * 3] > 0.5F) == (out[v * 3] > 0F) && (rest[v * 3 + 1] > 0.5F) == (out[v * 3 + 1] > 0F) && (rest[v * 3 + 2] > 0.5F) == (out[v * 3 + 2] > 0F);

            /* The vertex stands one width from the plane of the face it belongs to */
            float[] n = mesh.normals.get(v);

            distance &= near(out[v * 3] * n[0] + out[v * 3 + 1] * n[1] + out[v * 3 + 2] * n[2], 1F);
        }

        check(sharp, "the corners of a box grow along the diagonal, by one width on each axis");
        check(distance, "every vertex of a box is one width from its own face");
    }

    private static void checkBoxPosed()
    {
        /* The box turned a quarter turn around Y and stretched: the directions follow the pose, not the rest */
        Mesh mesh = box();
        float[] rest = mesh.positions();
        float[] posed = new float[rest.length];

        for (int v = 0; v < rest.length / 3; v++)
        {
            posed[v * 3] = rest[v * 3 + 2] * 3F;
            posed[v * 3 + 1] = rest[v * 3 + 1];
            posed[v * 3 + 2] = -rest[v * 3] * 0.5F;
        }

        OutlineBobjMiter miter = new OutlineBobjMiter(rest, mesh.normals());
        float[] out = new float[rest.length];

        miter.directions(posed, out, new float[0]);

        boolean along = true;

        for (int v = 0; v < rest.length / 3; v++)
        {
            along &= near(Math.abs(out[v * 3]), 1F) && near(Math.abs(out[v * 3 + 1]), 1F) && near(Math.abs(out[v * 3 + 2]), 1F);
        }

        check(along, "a posed box keeps its corners sharp (the directions come from the pose)");
    }

    /** The faces of a box that stands at an offset, as a mesh. */
    private static void addBox(Mesh mesh, float x)
    {
        mesh.quad(p(x + 1, 0, 0), p(x + 1, 1, 0), p(x + 1, 1, 1), p(x + 1, 0, 1), p(1, 0, 0));
        mesh.quad(p(x, 0, 0), p(x, 1, 0), p(x, 1, 1), p(x, 0, 1), p(-1, 0, 0));
        mesh.quad(p(x, 1, 0), p(x + 1, 1, 0), p(x + 1, 1, 1), p(x, 1, 1), p(0, 1, 0));
        mesh.quad(p(x, 0, 0), p(x + 1, 0, 0), p(x + 1, 0, 1), p(x, 0, 1), p(0, -1, 0));
        mesh.quad(p(x, 0, 1), p(x + 1, 0, 1), p(x + 1, 1, 1), p(x, 1, 1), p(0, 0, 1));
        mesh.quad(p(x, 0, 0), p(x + 1, 0, 0), p(x + 1, 1, 0), p(x, 1, 0), p(0, 0, -1));
    }

    /** An arm against a body: two boxes that touch at rest, the second turned around the edge they share when posed. */
    private static void checkTouchingParts()
    {
        Mesh mesh = new Mesh();

        addBox(mesh, 0F);
        addBox(mesh, 1F);

        float[] rest = mesh.positions();
        int count = rest.length / 3;
        int[] bones = new int[count * 4];
        float[] weights = new float[count * 4];

        for (int v = 0; v < count; v++)
        {
            bones[v * 4] = v < count / 2 ? 0 : 1;
            weights[v * 4] = 1F;
        }

        double angle = Math.toRadians(40D);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float[] posed = new float[rest.length];

        for (int v = 0; v < count; v++)
        {
            float x = rest[v * 3];
            float y = rest[v * 3 + 1];

            if (v >= count / 2)
            {
                /* Turned around the line x = 1, y = 0 (along Z) */
                float dx = x - 1F;

                posed[v * 3] = 1F + dx * cos - y * sin;
                posed[v * 3 + 1] = dx * sin + y * cos;
            }
            else
            {
                posed[v * 3] = x;
                posed[v * 3 + 1] = y;
            }

            posed[v * 3 + 2] = rest[v * 3 + 2];
        }

        OutlineBobjMiter skinned = new OutlineBobjMiter(rest, mesh.normals(), bones, weights);
        float[] out = new float[rest.length];

        skinned.directions(posed, out, new float[0]);

        boolean exact = true;

        for (int v = 0; v < count; v++)
        {
            float[] n = mesh.normals.get(v);
            boolean second = v >= count / 2;
            float nx = second ? n[0] * cos - n[1] * sin : n[0];
            float ny = second ? n[0] * sin + n[1] * cos : n[1];

            /* One width from the plane of the face it belongs to, and no more than one along each of the three planes of the corner */
            exact &= near(out[v * 3] * nx + out[v * 3 + 1] * ny + out[v * 3 + 2] * n[2], 1F);
            exact &= near(Math.abs(out[v * 3 + 2]), 1F);
        }

        check(exact, "two parts that touch at rest keep their own corners when posed apart");
    }

    private static void checkSheet(boolean twoSides)
    {
        Mesh mesh = new Mesh();

        mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 1, 0), p(0, 1, 0), p(0, 0, 1));

        if (twoSides)
        {
            mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 1, 0), p(0, 1, 0), p(0, 0, -1));
        }

        float[] rest = mesh.positions();
        OutlineBobjMiter miter = new OutlineBobjMiter(rest, mesh.normals());
        int backs = miter.backs().length;
        float[] out = new float[rest.length];
        float[] back = new float[backs * 9];

        miter.directions(rest, out, back);
        check(backs == rest.length / 9, "every face of a sheet gets a copy: " + backs);

        boolean rim = true;
        boolean across = true;

        for (int v = 0; v < rest.length / 3; v++)
        {
            float[] n = mesh.normals.get(v);

            /* The corner of the sheet leaves it in both directions of its plane, by one width each, and one width across it */
            rim &= near(Math.abs(out[v * 3]), 1F) && near(Math.abs(out[v * 3 + 1]), 1F);
            rim &= (rest[v * 3] > 0.5F) == (out[v * 3] > 0F) && (rest[v * 3 + 1] > 0.5F) == (out[v * 3 + 1] > 0F);
            across &= near(out[v * 3 + 2] * n[2], 1F);
        }

        check(rim, "the border of a sheet grows in its own plane" + (twoSides ? " (two sides)" : ""));
        check(across, "a side of a sheet grows away from it" + (twoSides ? " (two sides)" : ""));

        boolean reversed = true;

        for (int i = 0; i < backs; i++)
        {
            int t = miter.backs()[i];

            for (int c = 0; c < 3; c++)
            {
                float z = back[(i * 3 + c) * 3 + 2];
                float side = mesh.normals.get(t * 3)[2];

                /* The copy pushes the other way across the plane */
                reversed &= near(z * side, -1F);
            }
        }

        check(reversed, "the copy of a sheet grows the other way across it" + (twoSides ? " (two sides)" : ""));
    }

    /** The walls on the open edges of a sheet: one for each edge of its border (the two sides of a sheet share them), closing the gap between the two copies of its hull, wound toward the outside. */
    private static void checkWalls(boolean twoSides)
    {
        Mesh mesh = new Mesh();

        mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 1, 0), p(0, 1, 0), p(0, 0, 1));

        if (twoSides)
        {
            mesh.quad(p(0, 0, 0), p(1, 0, 0), p(1, 1, 0), p(0, 1, 0), p(0, 0, -1));
        }

        float[] rest = mesh.positions();
        OutlineBobjMiter miter = new OutlineBobjMiter(rest, mesh.normals());
        float[] dirs = new float[rest.length];

        miter.directions(rest, dirs, new float[miter.backs().length * 9]);

        int walls = miter.wallEdges().length;
        float[] corners = new float[walls * 12];
        float[] inward = new float[walls * 3];

        miter.walls(rest, dirs, corners, inward);
        check(walls == 4, "a sheet has a wall on each edge of its border, the two sides sharing them: " + walls);

        boolean closes = true;
        boolean outside = true;

        for (int w = 0; w < walls; w++)
        {
            int t = miter.wallEdges()[w] / 3;
            int e = miter.wallEdges()[w] % 3;
            float[][] corner = new float[4][3];

            for (int k = 0; k < 4; k++)
            {
                int source = t * 3 + (k == 0 || k == 3 ? e : (e + 1) % 3);

                for (int axis = 0; axis < 3; axis++)
                {
                    corner[k][axis] = rest[source * 3 + axis] + corners[(w * 4 + k) * 3 + axis];
                }
            }

            /* The top and the bottom of a corner are one width on each side of the plane of the sheet and at the same place along it */
            closes &= near(corner[0][2] - corner[3][2], 2F) && near(corner[1][2] - corner[2][2], 2F) && near(corner[0][0], corner[3][0]) && near(corner[0][1], corner[3][1]);

            /* The faces of the wall (in the order the hull uses) look away from the middle of the sheet */
            int[] order = miter.wallFlipped(w) ? new int[] {0, 1, 2, 0, 2, 3} : new int[] {0, 2, 1, 0, 3, 2};

            for (int v = 0; v < 6; v += 3)
            {
                float[] a = corner[order[v]];
                float[] b = corner[order[v + 1]];
                float[] c = corner[order[v + 2]];
                float[] u = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
                float[] q = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
                float[] normal = {u[1] * q[2] - u[2] * q[1], u[2] * q[0] - u[0] * q[2], u[0] * q[1] - u[1] * q[0]};
                float away = normal[0] * (a[0] - 0.5F) + normal[1] * (a[1] - 0.5F);

                outside &= away > 0F;
            }
        }

        check(closes, "the corners of a wall are a width above and below the sheet" + (twoSides ? " (two sides)" : ""));
        check(outside, "the faces of a wall look toward the outside" + (twoSides ? " (two sides)" : ""));
    }

    private static void checkSharpLimit()
    {
        /* Two faces that meet in a very sharp edge: the push is no longer than the limit */
        Mesh mesh = new Mesh();
        float[] a = p(0, 0, 0);
        float[] b = p(1, 0, 0);

        mesh.quad(a, b, p(1, 1, 0.05F), p(0, 1, 0.05F), p(0, 0.05F, 1));
        mesh.quad(a, b, p(1, 1, -0.05F), p(0, 1, -0.05F), p(0, 0.05F, -1));

        float[] rest = mesh.positions();
        OutlineBobjMiter miter = new OutlineBobjMiter(rest, mesh.normals());
        float[] out = new float[rest.length];

        miter.directions(rest, out, new float[miter.backs().length * 9]);

        boolean limited = true;

        for (int v = 0; v < rest.length / 3; v++)
        {
            float length = (float) Math.sqrt(out[v * 3] * out[v * 3] + out[v * 3 + 1] * out[v * 3 + 1] + out[v * 3 + 2] * out[v * 3 + 2]);

            limited &= length <= OutlineBobjMiter.MITER_LIMIT + 0.001F;
        }

        check(limited, "the push of a sharp corner is limited");
    }

    public static void main(String[] args)
    {
        checkBox();
        checkBoxPosed();
        checkTouchingParts();
        checkSheet(false);
        checkSheet(true);
        checkWalls(false);
        checkWalls(true);
        checkSharpLimit();

        if (failures > 0)
        {
            System.out.println(failures + " failures");
            System.exit(1);
        }

        System.out.println("OutlineBobjMiterCheck ok");
    }
}
