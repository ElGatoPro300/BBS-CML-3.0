package mchorse.bbs_mod.forms.shape;

import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.round.CubeRounding;

import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The triangles of a shape, or of anything that is put together in the same axes: X, depth and height, in pixels. Zero-UI. */
public final class ShapeMesh
{
    private static final double RADIUS = 8D;

    /** How it is looked at from inside or not is up to the mesh: the normal always goes out. */
    public record Vertex(Vector3d place, Vector3d normal, double u, double v)
    {}

    /** Places a point of a sphere or a ring, and says where it looks at. */
    private interface Grid
    {
        Vertex get(double ring, double around, double u, double v);
    }

    private final ShapeSpec spec;
    private final boolean inside;
    /** How the edges of a cube are rounded, or {@code null}. */
    private final CubeRounding rounding;
    /** The corners of the part of the texture it shows. */
    private double u1;
    private double v1;
    private double u2;
    private double v2;
    private double mirrorX = 1D;
    private double mirrorY = 1D;
    private final List<Vertex[]> triangles = new ArrayList<>();

    private static Vector3d getAround(double turn)
    {
        return new Vector3d(Math.sin(turn * Math.PI * 2D), Math.cos(turn * Math.PI * 2D), 0D);
    }

    private static Vector3d at(Vector3d around, double height)
    {
        return new Vector3d(around.x * RADIUS, around.y * RADIUS, height);
    }

    private static Vector3d getFront(Vertex a, Vertex b, Vertex c)
    {
        return new Vector3d(b.place).sub(a.place).cross(new Vector3d(c.place).sub(a.place));
    }

    /** @param inside whether what is added is seen from inside */
    public ShapeMesh(boolean inside)
    {
        this.spec = null;
        this.inside = inside;
        this.rounding = null;
    }

    public ShapeMesh(ShapeSpec spec)
    {
        this.spec = spec;
        this.inside = spec.inside();
        this.rounding = CubeRounding.of(new Vector3f((float) -RADIUS), new Vector3f((float) RADIUS), spec.round(), spec.segments(), new boolean[6]);
        this.mirrorX = Math.copySign(1D, spec.repeatX());
        this.mirrorY = Math.copySign(1D, spec.repeatY());
        this.u1 = spec.offsetX();
        this.v1 = spec.offsetY();
        this.u2 = this.u1 + spec.repeatX();
        this.v2 = this.v1 + spec.repeatY();

        switch (spec.kind())
        {
            case CUBE -> this.addCube();
            case CONE -> this.addRound(true);
            case CYLINDER -> this.addRound(false);
            case SPHERE -> this.addSphere();
            case RING -> this.addRing();
            case PLANE -> this.addPlane();
        }
    }

    private void addPlane()
    {
        this.addFace(new Vector3d(0D, 0D, 0D), new Vector3d(1D, 0D, 0D), new Vector3d(0D, 0D, 1D), new Vector3d(0D, 1D, 0D));
    }

    private void addCube()
    {
        Vector3d up = new Vector3d(0D, 0D, 1D);

        /* The place of each face in a texture with the six of them. The ones of the sides are swapped when it is seen from inside */
        this.addSide(this.spec.inside() ? 1 : 2, 0, new Vector3d(0D, -1D, 0D), up, new Vector3d(1D, 0D, 0D));
        this.addSide(this.spec.inside() ? 2 : 1, 0, new Vector3d(0D, 1D, 0D), up, new Vector3d(-1D, 0D, 0D));
        this.addSide(0, 0, new Vector3d(1D, 0D, 0D), up, new Vector3d(0D, 1D, 0D));
        this.addSide(0, 1, new Vector3d(-1D, 0D, 0D), up, new Vector3d(0D, -1D, 0D));
        this.addSide(1, 1, new Vector3d(1D, 0D, 0D), new Vector3d(0D, -1D, 0D), new Vector3d(0D, 0D, 1D));
        this.addSide(2, 1, new Vector3d(1D, 0D, 0D), new Vector3d(0D, 1D, 0D), new Vector3d(0D, 0D, -1D));
    }

    private void addSide(int column, int row, Vector3d right, Vector3d up, Vector3d normal)
    {
        if (this.spec.mapped())
        {
            this.u1 = (column + (this.mirrorX < 0D ? 1D : 0D)) / 3D;
            this.u2 = (column + (this.mirrorX < 0D ? 0D : 1D)) / 3D;
            this.v1 = (row + (this.mirrorY < 0D ? 1D : 0D)) / 2D;
            this.v2 = (row + (this.mirrorY < 0D ? 0D : 1D)) / 2D;
        }

        this.addFace(new Vector3d(normal).mul(RADIUS), right, up, normal);
    }

    /** @param right where the right side of the texture is, when its front is seen */
    private void addFace(Vector3d center, Vector3d right, Vector3d up, Vector3d normal)
    {
        Vector3d x = new Vector3d(right).mul(RADIUS);
        Vector3d y = new Vector3d(up).mul(RADIUS);
        Vertex a = new Vertex(new Vector3d(center).sub(x).add(y), normal, this.u1, this.v1);
        Vertex b = new Vertex(new Vector3d(center).add(x).add(y), normal, this.u2, this.v1);
        Vertex c = new Vertex(new Vector3d(center).add(x).sub(y), normal, this.u2, this.v2);
        Vertex d = new Vertex(new Vector3d(center).sub(x).sub(y), normal, this.u1, this.v2);

        if (this.rounding != null)
        {
            this.addRounded(a, b, d, normal);

            return;
        }

        this.add(a, b, c);
        this.add(a, c, d);
    }

    private void addRounded(Vertex a, Vertex b, Vertex d, Vector3d normal)
    {
        int axis = normal.maxComponent();

        for (CubeRounding.Point[] face : this.rounding.face(a.place.get(new Vector3f()), b.place.get(new Vector3f()), d.place.get(new Vector3f()), normal.get(axis) < 0D ? axis : axis + 3))
        {
            Vertex[] corners = new Vertex[face.length];

            for (int i = 0; i < corners.length; i++)
            {
                CubeRounding.Point point = face[i];

                corners[i] = new Vertex(
                    new Vector3d(point.position()), new Vector3d(point.normal()), this.u1 + (this.u2 - this.u1) * point.along(), this.v1 + (this.v2 - this.v1) * point.across()
                );
            }

            /* The smallest corners also count: without them there would be holes */
            this.put(corners[0], corners[1], corners[2], getFront(corners[0], corners[1], corners[2]));
            this.put(corners[0], corners[2], corners[3], getFront(corners[0], corners[2], corners[3]));
        }
    }

    /** @param cone whether its sides meet at the top */
    private void addRound(boolean cone)
    {
        double left = this.u1;
        double top = this.v1;
        double width = this.u2 - this.u1;
        double height = this.v2 - this.v1;
        double bottomX = left + width / 2D;
        double topX = bottomX;
        double middle = top + height / 2D;

        if (this.spec.mapped())
        {
            /* The sides, and then the ends as circles beside them */
            double part = cone ? 0.5D : 1D / 3D;

            width = part * this.mirrorX;
            height = this.mirrorY;
            left = this.mirrorX < 0D ? part : 0D;
            top = this.mirrorY < 0D ? 1D : 0D;
            middle = height / 2D;
            bottomX = cone ? 0.75D : 5D / 6D;
            topX = 0.5D;
        }

        for (int i = 0; i < this.spec.detail(); i++)
        {
            double from = i / (double) this.spec.detail();
            double to = (i + 1D) / this.spec.detail();
            Vector3d a = getAround(from);
            Vector3d b = getAround(to);
            Vector3d flat = new Vector3d(a).add(b).normalize();
            /* The light of a cone comes from above on its flat sides and on its tip */
            Vector3d side = cone ? new Vector3d(flat).add(0D, 0D, 1D).normalize() : flat;
            Vector3d normalA = this.spec.smooth() ? a : side;
            Vector3d normalB = this.spec.smooth() ? b : side;
            Vertex bottomA = new Vertex(at(a, -RADIUS), normalA, left + width * from, top + height);
            Vertex bottomB = new Vertex(at(b, -RADIUS), normalB, left + width * to, top + height);

            if (cone)
            {
                this.add(new Vertex(new Vector3d(0D, 0D, RADIUS), this.spec.smooth() ? new Vector3d(0D, 0D, 1D) : side, left + width * to, top), bottomB, bottomA);
            }
            else
            {
                Vertex topA = new Vertex(at(a, RADIUS), normalA, left + width * from, top);
                Vertex topB = new Vertex(at(b, RADIUS), normalB, left + width * to, top);

                this.add(bottomA, topA, topB);
                this.add(topB, bottomB, bottomA);
            }

            if (this.spec.closed())
            {
                this.addEnd(a, b, -1D, bottomX, middle, width, -height);

                if (!cone)
                {
                    this.addEnd(a, b, 1D, topX, middle, width, height);
                }
            }
        }
    }

    private void addEnd(Vector3d a, Vector3d b, double side, double u, double v, double width, double height)
    {
        Vector3d normal = new Vector3d(0D, 0D, side);

        this.add(
            new Vertex(new Vector3d(0D, 0D, side * RADIUS), normal, u, v),
            new Vertex(at(a, side * RADIUS), normal, u + a.x * width / 2D, v + a.y * height / 2D),
            new Vertex(at(b, side * RADIUS), normal, u + b.x * width / 2D, v + b.y * height / 2D)
        );
    }

    private void addSphere()
    {
        this.addGrid(Math.PI, (ring, around, u, v) ->
        {
            Vector3d normal = new Vector3d(Math.sin(ring) * Math.sin(around), Math.sin(ring) * Math.cos(around), Math.cos(ring));

            return new Vertex(new Vector3d(normal).mul(RADIUS), normal, u, v);
        });
    }

    private void addRing()
    {
        double hole = this.spec.inner() * RADIUS;
        double major = (RADIUS + hole) / 2D;
        double minor = (RADIUS - hole) / 2D;

        this.addGrid(Math.PI * 2D, (ring, around, u, v) ->
        {
            double far = major + minor * Math.cos(ring);
            Vector3d normal = new Vector3d(Math.cos(ring) * Math.sin(around), Math.cos(ring) * Math.cos(around), -Math.sin(ring));

            return new Vertex(new Vector3d(far * Math.sin(around), far * Math.cos(around), -minor * Math.sin(ring)), normal, u, v);
        });
    }

    private void addGrid(double turn, Grid grid)
    {
        int rings = this.spec.rings();

        for (int i = 0; i < this.spec.detail(); i++)
        {
            for (int j = 0; j < rings; j++)
            {
                Vertex a = this.getPoint(grid, turn, i, j, rings);
                Vertex b = this.getPoint(grid, turn, i + 1, j, rings);
                Vertex c = this.getPoint(grid, turn, i + 1, j + 1, rings);
                Vertex d = this.getPoint(grid, turn, i, j + 1, rings);

                if (!this.spec.smooth())
                {
                    Vector3d normal = new Vector3d(a.normal).add(b.normal).add(c.normal).add(d.normal).normalize();

                    a = new Vertex(a.place, normal, a.u, a.v);
                    b = new Vertex(b.place, normal, b.u, b.v);
                    c = new Vertex(c.place, normal, c.u, c.v);
                    d = new Vertex(d.place, normal, d.u, d.v);
                }

                this.add(a, b, c);
                this.add(a, c, d);
            }
        }
    }

    private Vertex getPoint(Grid grid, double turn, int i, int j, int rings)
    {
        double x = i / (double) this.spec.detail();
        double y = j / (double) rings;

        return grid.get(y * turn, x * Math.PI * 2D, this.u1 + (this.u2 - this.u1) * x, this.v1 + (this.v2 - this.v1) * y);
    }

    /** The normals say which side is the front, so the order of the points does not matter. */
    public void add(Vertex a, Vertex b, Vertex c)
    {
        Vector3d front = getFront(a, b, c);

        /* The tip of a sphere has triangles without a size */
        if (front.lengthSquared() < 0.000001D)
        {
            return;
        }

        this.put(a, b, c, front);
    }

    private void put(Vertex a, Vertex b, Vertex c, Vector3d front)
    {
        /* The axes of the models of this mod are mirrored, which turns the order around */
        boolean ordered = front.dot(new Vector3d(a.normal).add(b.normal).add(c.normal)) < 0D != this.inside;

        this.triangles.add(ordered ? new Vertex[] {a, b, c} : new Vertex[] {a, c, b});
    }

    /** The corners of the triangles, three by three. */
    public List<Vertex[]> getTriangles()
    {
        return this.triangles;
    }

    /** Which way the normals go. */
    public double getSide()
    {
        return this.inside ? -1D : 1D;
    }

    /** Adds it to the faces of a model whose picture measures 1, in the axes of the models. */
    public void fill(ModelData data)
    {
        float side = (float) this.getSide();

        for (Vertex[] triangle : this.triangles)
        {
            for (Vertex vertex : triangle)
            {
                data.vertices.add(new Vector3f((float) -vertex.place.x, (float) vertex.place.z, (float) -vertex.place.y));
                data.normals.add(new Vector3f((float) -vertex.normal.x, (float) vertex.normal.z, (float) -vertex.normal.y).mul(side));
                data.uvs.add(new Vector2f((float) vertex.u, (float) vertex.v));
            }
        }
    }
}
