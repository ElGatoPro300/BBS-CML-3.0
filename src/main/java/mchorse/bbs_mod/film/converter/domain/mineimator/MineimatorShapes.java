package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The shapes that Mine-imator makes by itself (cube, sphere...), as the text of an OBJ model. */
public final class MineimatorShapes
{
    /** The parts of a side of the ground, the blocks of each and how much it is over the one of the world. */
    private static final int GROUND_PARTS = 48;
    private static final double GROUND_PART = 16D;
    private static final double GROUND_HEIGHT = 0.01D;
    private static final Set<String> KINDS = Set.of("cube", "cone", "cylinder", "sphere", "torus", "surface");
    private static final double RADIUS = 8D;
    private static final double UNITS = 16D;

    /** In the axes of the project (X, depth, height). */
    record Vertex(Vector3d place, Vector3d normal, double u, double v)
    {}

    /** Places a point of a sphere or a torus, and says where it looks at. */
    private interface Grid
    {
        Vertex get(double ring, double around, double u, double v);
    }

    private final JsonObject shape;
    private final boolean invert;
    private final boolean smooth;
    private final boolean closed;
    private final boolean mapped;
    private final int detail;
    private final double mirrorX;
    private final double mirrorY;
    /** The corners of the part of the texture it shows. */
    private double u1;
    private double v1;
    private double u2;
    private double v2;
    private final List<Vertex[]> triangles = new ArrayList<>();

    public static boolean isShape(String type)
    {
        return KINDS.contains(type);
    }

    /** The model of a shape in blocks, in the axes of the models of this mod. Two shapes that look the same have the same text. */
    public static String createObj(String type, JsonObject shape)
    {
        MineimatorShapes shapes = new MineimatorShapes(shape);

        switch (type)
        {
            case "cube" -> shapes.addCube();
            case "cone" -> shapes.addRound(true);
            case "cylinder" -> shapes.addRound(false);
            case "sphere" -> shapes.addSphere();
            case "torus" -> shapes.addTorus();
            default -> shapes.addSurface();
        }

        return shapes.write(type);
    }

    /**
     * A wide plane where every block repeats a whole texture, in parts as the fog of the game is measured at the corners.
     *
     * @param direction the turn of the texture in degrees
     */
    public static String createGround(double direction)
    {
        StringBuilder text = new StringBuilder();
        StringBuilder faces = new StringBuilder("g ground\n");
        double turn = Math.toRadians(90D - direction);
        double cosine = Math.cos(turn);
        double sine = Math.sin(turn);
        int index = 0;

        append(text, "vn", 0D, 1D, 0D);

        for (int i = 0; i <= GROUND_PARTS; i++)
        {
            for (int j = 0; j <= GROUND_PARTS; j++)
            {
                double x = (i - GROUND_PARTS / 2D) * GROUND_PART;
                double y = (j - GROUND_PARTS / 2D) * GROUND_PART;

                append(text, "v", -(x * cosine + y * sine), GROUND_HEIGHT, x * sine - y * cosine);
                append(text, "vt", x, 1D - y);
                index += 1;

                if (i > 0 && j > 0)
                {
                    int left = index - GROUND_PARTS - 1;

                    faces.append(String.format(Locale.ROOT, "f %1$d/%1$d/1 %2$d/%2$d/1 %3$d/%3$d/1 %4$d/%4$d/1\n", left - 1, left, index, index - 1));
                }
            }
        }

        return text.append(faces).toString();
    }

    MineimatorShapes(JsonObject shape)
    {
        this.shape = shape;
        this.invert = MineimatorProjectReader.flag(shape, "invert", false);
        this.smooth = MineimatorProjectReader.flag(shape, "smooth", true);
        this.closed = MineimatorProjectReader.flag(shape, "closed", true);
        this.mapped = MineimatorProjectReader.flag(shape, "tex_mapped", false);
        this.detail = getDetail(shape, "detail");
        this.mirrorX = MineimatorProjectReader.flag(shape, "tex_hmirror", false) != this.invert ? -1D : 1D;
        this.mirrorY = MineimatorProjectReader.flag(shape, "tex_vmirror", false) ? -1D : 1D;
        this.u1 = MineimatorProjectReader.number(shape, "tex_hoffset", 0D);
        this.v1 = MineimatorProjectReader.number(shape, "tex_voffset", 0D);
        this.u2 = this.u1 + MineimatorProjectReader.number(shape, "tex_hrepeat", 1D);
        this.v2 = this.v1 + MineimatorProjectReader.number(shape, "tex_vrepeat", 1D);

        if (this.mirrorX < 0D)
        {
            this.u1 = 1D - this.u1;
            this.u2 = 1D - this.u2;
        }

        if (this.mirrorY < 0D)
        {
            this.v1 = 1D - this.v1;
            this.v2 = 1D - this.v2;
        }
    }

    private static int getDetail(JsonObject shape, String key)
    {
        return (int) Math.max(3D, Math.min(128D, MineimatorProjectReader.number(shape, key, 32D)));
    }

    private void addSurface()
    {
        this.addFace(new Vector3d(0D, 0D, 0D), new Vector3d(1D, 0D, 0D), new Vector3d(0D, 0D, 1D), new Vector3d(0D, 1D, 0D));
    }

    private void addCube()
    {
        Vector3d up = new Vector3d(0D, 0D, 1D);

        /* The place of each face in a texture with the six of them. The ones of the sides are swapped when it is seen from inside */
        this.addSide(this.invert ? 1 : 2, 0, new Vector3d(0D, -1D, 0D), up, new Vector3d(1D, 0D, 0D));
        this.addSide(this.invert ? 2 : 1, 0, new Vector3d(0D, 1D, 0D), up, new Vector3d(-1D, 0D, 0D));
        this.addSide(0, 0, new Vector3d(1D, 0D, 0D), up, new Vector3d(0D, 1D, 0D));
        this.addSide(0, 1, new Vector3d(-1D, 0D, 0D), up, new Vector3d(0D, -1D, 0D));
        this.addSide(1, 1, new Vector3d(1D, 0D, 0D), new Vector3d(0D, -1D, 0D), new Vector3d(0D, 0D, 1D));
        this.addSide(2, 1, new Vector3d(1D, 0D, 0D), new Vector3d(0D, 1D, 0D), new Vector3d(0D, 0D, -1D));
    }

    private void addSide(int column, int row, Vector3d right, Vector3d up, Vector3d normal)
    {
        if (this.mapped)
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

        this.add(a, b, c);
        this.add(a, c, d);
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

        if (this.mapped)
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

        for (int i = 0; i < this.detail; i++)
        {
            double from = i / (double) this.detail;
            double to = (i + 1D) / this.detail;
            Vector3d a = getAround(from);
            Vector3d b = getAround(to);
            Vector3d flat = new Vector3d(a).add(b).normalize();
            /* The light of a cone comes from above on its flat sides and on its tip */
            Vector3d side = cone ? new Vector3d(flat).add(0D, 0D, 1D).normalize() : flat;
            Vector3d normalA = this.smooth ? a : side;
            Vector3d normalB = this.smooth ? b : side;
            Vertex bottomA = new Vertex(at(a, -RADIUS), normalA, left + width * from, top + height);
            Vertex bottomB = new Vertex(at(b, -RADIUS), normalB, left + width * to, top + height);

            if (cone)
            {
                this.add(new Vertex(new Vector3d(0D, 0D, RADIUS), this.smooth ? new Vector3d(0D, 0D, 1D) : side, left + width * to, top), bottomB, bottomA);
            }
            else
            {
                Vertex topA = new Vertex(at(a, RADIUS), normalA, left + width * from, top);
                Vertex topB = new Vertex(at(b, RADIUS), normalB, left + width * to, top);

                this.add(bottomA, topA, topB);
                this.add(topB, bottomB, bottomA);
            }

            if (this.closed)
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

    private static Vector3d getAround(double turn)
    {
        return new Vector3d(Math.sin(turn * Math.PI * 2D), Math.cos(turn * Math.PI * 2D), 0D);
    }

    private static Vector3d at(Vector3d around, double height)
    {
        return new Vector3d(around.x * RADIUS, around.y * RADIUS, height);
    }

    private void addSphere()
    {
        this.addGrid(Math.PI, (ring, around, u, v) ->
        {
            Vector3d normal = new Vector3d(Math.sin(ring) * Math.sin(around), Math.sin(ring) * Math.cos(around), Math.cos(ring));

            return new Vertex(new Vector3d(normal).mul(RADIUS), normal, u, v);
        });
    }

    private void addTorus()
    {
        double inside = MineimatorProjectReader.number(this.shape, "interior_radius", 0.5D) * RADIUS;
        double major = (RADIUS + inside) / 2D;
        double minor = (RADIUS - inside) / 2D;

        this.addGrid(Math.PI * 2D, (ring, around, u, v) ->
        {
            double far = major + minor * Math.cos(ring);
            Vector3d normal = new Vector3d(Math.cos(ring) * Math.sin(around), Math.cos(ring) * Math.cos(around), -Math.sin(ring));

            return new Vertex(new Vector3d(far * Math.sin(around), far * Math.cos(around), -minor * Math.sin(ring)), normal, u, v);
        });
    }

    private void addGrid(double turn, Grid grid)
    {
        int rings = getDetail(this.shape, "ring_detail");

        for (int i = 0; i < this.detail; i++)
        {
            for (int j = 0; j < rings; j++)
            {
                Vertex a = this.getPoint(grid, turn, i, j, rings);
                Vertex b = this.getPoint(grid, turn, i + 1, j, rings);
                Vertex c = this.getPoint(grid, turn, i + 1, j + 1, rings);
                Vertex d = this.getPoint(grid, turn, i, j + 1, rings);

                if (!this.smooth)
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
        double x = i / (double) this.detail;
        double y = j / (double) rings;

        return grid.get(y * turn, x * Math.PI * 2D, this.u1 + (this.u2 - this.u1) * x, this.v1 + (this.v2 - this.v1) * y);
    }

    /** The normals say which side is the front, so the order of the points does not matter. */
    void add(Vertex a, Vertex b, Vertex c)
    {
        Vector3d front = new Vector3d(b.place).sub(a.place).cross(new Vector3d(c.place).sub(a.place));

        /* The tip of a sphere has triangles without a size */
        if (front.lengthSquared() < 0.000001D)
        {
            return;
        }

        /* The axes of the models of this mod are mirrored, which turns the order around */
        boolean ordered = front.dot(new Vector3d(a.normal).add(b.normal).add(c.normal)) < 0D != this.invert;

        this.triangles.add(ordered ? new Vertex[] {a, b, c} : new Vertex[] {a, c, b});
    }

    String write(String name)
    {
        StringBuilder places = new StringBuilder("o " + name + "\n");
        StringBuilder faces = new StringBuilder();
        double side = this.invert ? -1D : 1D;
        int index = 0;

        for (Vertex[] triangle : this.triangles)
        {
            faces.append('f');

            for (Vertex vertex : triangle)
            {
                index += 1;
                append(places, "v", -vertex.place.x / UNITS, vertex.place.z / UNITS, -vertex.place.y / UNITS);
                append(places, "vt", vertex.u, 1D - vertex.v);
                append(places, "vn", -vertex.normal.x * side, vertex.normal.z * side, -vertex.normal.y * side);
                faces.append(' ').append(index).append('/').append(index).append('/').append(index);
            }

            faces.append('\n');
        }

        return places.append(faces).toString();
    }

    private static void append(StringBuilder builder, String key, double... values)
    {
        builder.append(key);

        for (double value : values)
        {
            /* The sum takes the sign away from a zero */
            builder.append(' ').append(String.format(Locale.ROOT, "%.6f", value + 0D));
        }

        builder.append('\n');
    }
}
