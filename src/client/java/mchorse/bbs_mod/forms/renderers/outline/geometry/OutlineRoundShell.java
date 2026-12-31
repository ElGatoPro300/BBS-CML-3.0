package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.round.CubeRounding;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Rounds the shells of the cubes that have rounded edges, around them, so the outline is as wide in the corners as on the sides. */
final class OutlineRoundShell
{
    /** The side of the box ({@link CubeRounding}) of each face of a shell. */
    private static final int[] SIDES = {2, 3, 5, 0, 4, 1};

    /** The triangles of a shell, one corner after the other. */
    record Shell(float[] vertices, float[] normals, float[] texCoords, byte[] sides)
    {}

    /** A corner in the space of its cube. */
    private record Corner(Vector3f point, float u, float v)
    {
        private Corner to(Corner other, int axis, float cut)
        {
            float part = (cut - this.point.get(axis)) / (other.point.get(axis) - this.point.get(axis));

            return new Corner(new Vector3f(this.point).lerp(other.point, part).setComponent(axis, cut), this.u + (other.u - this.u) * part, this.v + (other.v - this.v) * part);
        }
    }

    private float[] vertices;
    private float[] normals;
    private float[] texCoords;
    private byte[] sides;
    private int count;

    /**
     * @param cubes the ones it is made of, in the order they are in it
     * @param ends  after which corner each one ends
     * @param width how far it is from the cubes, in blocks
     */
    static Shell of(Shell shell, List<ModelCube> cubes, int[] ends, float width)
    {
        if (cubes.stream().allMatch((cube) -> cube.getRounding() == null))
        {
            return shell;
        }

        OutlineRoundShell rounded = new OutlineRoundShell(shell.sides.length);
        int from = 0;

        for (int i = 0; i < ends.length; i++)
        {
            CubeRounding rounding = cubes.get(i).getRounding();

            if (rounding == null)
            {
                rounded.copy(shell, from, ends[i]);
            }
            else
            {
                rounded.round(shell, from, ends[i], OutlineShellBuilder.cubeMatrix(cubes.get(i)), rounding.grown(width));
            }

            from = ends[i];
        }

        return new Shell(
            Arrays.copyOf(rounded.vertices, rounded.count * 3), Arrays.copyOf(rounded.normals, rounded.count * 3), Arrays.copyOf(rounded.texCoords, rounded.count * 2), Arrays.copyOf(rounded.sides, rounded.count)
        );
    }

    /** The part of a face on one side of a cut; none when it only touches it. */
    private static List<Corner> keep(List<Corner> face, int axis, float cut, boolean above)
    {
        List<Corner> kept = new ArrayList<>();

        for (int i = 0; i < face.size(); i++)
        {
            Corner corner = face.get(i);
            Corner next = face.get((i + 1) % face.size());
            float here = above ? corner.point.get(axis) - cut : cut - corner.point.get(axis);
            float there = above ? next.point.get(axis) - cut : cut - next.point.get(axis);

            if (here >= 0F)
            {
                kept.add(corner);
            }

            if (here < 0F && there > 0F || here > 0F && there < 0F)
            {
                kept.add(corner.to(next, axis, cut));
            }
        }

        return kept.size() < 3 ? List.of() : kept;
    }

    private OutlineRoundShell(int size)
    {
        this.vertices = new float[size * 3];
        this.normals = new float[size * 3];
        this.texCoords = new float[size * 2];
        this.sides = new byte[size];
    }

    private void copy(Shell shell, int from, int to)
    {
        for (int i = from; i < to; i++)
        {
            this.add(
                shell.vertices[i * 3], shell.vertices[i * 3 + 1], shell.vertices[i * 3 + 2], new Vector3f(shell.normals[i * 3], shell.normals[i * 3 + 1], shell.normals[i * 3 + 2]),
                shell.texCoords[i * 2], shell.texCoords[i * 2 + 1], shell.sides[i]
            );
        }
    }

    private void round(Shell shell, int from, int to, Matrix4f matrix, CubeRounding rounding)
    {
        Matrix4f back = new Matrix4f(matrix).invert();

        for (int i = from; i < to; i += 3)
        {
            int side = SIDES[shell.sides[i]];
            int axis = side % 3;
            float[] planes = rounding.cuts(axis);
            List<Corner> face = new ArrayList<>();

            for (int corner = i; corner < i + 3; corner++)
            {
                Vector3f point = back.transformPosition(new Vector3f(shell.vertices[corner * 3], shell.vertices[corner * 3 + 1], shell.vertices[corner * 3 + 2]));

                point.setComponent(axis, side < 3 ? planes[0] : planes[planes.length - 1]);
                face.add(new Corner(point, shell.texCoords[corner * 2], shell.texCoords[corner * 2 + 1]));
            }

            for (List<Corner> strip : this.cut(List.of(face), (axis + 1) % 3, rounding))
            {
                for (List<Corner> cell : this.cut(List.of(strip), (axis + 2) % 3, rounding))
                {
                    this.add(cell, side, shell.sides[i], matrix, rounding);
                }
            }
        }
    }

    private List<List<Corner>> cut(List<List<Corner>> faces, int axis, CubeRounding rounding)
    {
        float[] cuts = rounding.cuts(axis);
        List<List<Corner>> parts = new ArrayList<>();

        for (List<Corner> face : faces)
        {
            List<Corner> rest = face;

            /* What is past the first and the last one goes with them */
            for (int i = 1; i < cuts.length - 1 && !rest.isEmpty(); i++)
            {
                parts.add(keep(rest, axis, cuts[i], false));
                rest = keep(rest, axis, cuts[i], true);
            }

            parts.add(rest);
        }

        parts.removeIf(List::isEmpty);

        return parts;
    }

    private void add(List<Corner> cell, int side, byte face, Matrix4f matrix, CubeRounding rounding)
    {
        List<Vector3f> points = new ArrayList<>();
        List<Vector3f> normals = new ArrayList<>();

        for (Corner corner : cell)
        {
            Vector3f point = new Vector3f(corner.point);
            Vector3f normal = new Vector3f();

            rounding.round(point, side, normal);
            points.add(matrix.transformPosition(point));
            /* The normals of a shell point into it */
            normals.add(matrix.transformDirection(normal).negate());
        }

        for (int i = 1; i < cell.size() - 1; i++)
        {
            for (int corner : new int[] {0, i, i + 1})
            {
                Vector3f point = points.get(corner);

                this.add(point.x, point.y, point.z, normals.get(corner), cell.get(corner).u, cell.get(corner).v, face);
            }
        }
    }

    private void add(float x, float y, float z, Vector3f normal, float u, float v, byte side)
    {
        if (this.count == this.sides.length)
        {
            int size = this.count * 2;

            this.vertices = Arrays.copyOf(this.vertices, size * 3);
            this.normals = Arrays.copyOf(this.normals, size * 3);
            this.texCoords = Arrays.copyOf(this.texCoords, size * 2);
            this.sides = Arrays.copyOf(this.sides, size);
        }

        this.vertices[this.count * 3] = x;
        this.vertices[this.count * 3 + 1] = y;
        this.vertices[this.count * 3 + 2] = z;
        this.normals[this.count * 3] = normal.x;
        this.normals[this.count * 3 + 1] = normal.y;
        this.normals[this.count * 3 + 2] = normal.z;
        this.texCoords[this.count * 2] = u;
        this.texCoords[this.count * 2 + 1] = v;
        this.sides[this.count] = side;
        this.count += 1;
    }
}
