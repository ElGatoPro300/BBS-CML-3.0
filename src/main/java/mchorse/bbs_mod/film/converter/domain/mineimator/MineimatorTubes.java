package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

/** The tube or the band that a path shows along its curve. */
final class MineimatorTubes
{
    static final String TUBE = "tube";
    static final String BAND = "flat";

    private final MineimatorPath path;
    private final MineimatorShapes shapes;
    private final boolean band;
    private final boolean mapped;
    private final boolean fixed;
    private final boolean mirrorX;
    private final boolean mirrorY;
    private final boolean smoothLength;
    private final boolean smoothRing;
    private final int detail;
    private final double radius;
    private final double offsetX;
    private final double offsetY;
    private final double repeatX;
    private final double repeatY;
    private final double length;

    /** What a path shows: {@link #TUBE}, {@link #BAND} or {@code ""}. */
    static String getKind(JsonObject settings)
    {
        String kind = MineimatorProjectReader.string(settings, "shape", "");

        return kind.equals(TUBE) || kind.equals(BAND) ? kind : "";
    }

    /** The text of an OBJ model, as the ones of {@link MineimatorShapes}. */
    static String createObj(MineimatorPath path, JsonObject settings)
    {
        MineimatorTubes tubes = new MineimatorTubes(path, settings);
        double along = 0D;

        for (int i = 0; i < path.getSize() - 1; i++)
        {
            double next = along + path.getPlace(i).distance(path.getPlace(i + 1));

            tubes.add(i, along, next);
            along = next;
        }

        return tubes.shapes.write(getKind(settings));
    }

    private MineimatorTubes(MineimatorPath path, JsonObject settings)
    {
        JsonObject options = new JsonObject();

        options.addProperty("invert", MineimatorProjectReader.flag(settings, "shape_invert", false));

        this.path = path;
        this.shapes = new MineimatorShapes(options);
        this.band = getKind(settings).equals(BAND);
        this.mapped = MineimatorProjectReader.flag(settings, "shape_tex_mapped", false);
        this.fixed = MineimatorProjectReader.flag(settings, "shape_tex_fixed", true);
        this.mirrorX = MineimatorProjectReader.flag(settings, "shape_tex_hmirror", false);
        this.mirrorY = MineimatorProjectReader.flag(settings, "shape_tex_vmirror", false);
        this.smoothLength = MineimatorProjectReader.flag(settings, "shape_smooth_segments", true);
        this.smoothRing = MineimatorProjectReader.flag(settings, "shape_smooth_ring", false);
        this.detail = (int) Math.max(3D, Math.min(128D, MineimatorProjectReader.number(settings, "shape_detail", 6D)));
        this.radius = MineimatorProjectReader.number(settings, "shape_radius", 8D);
        this.offsetX = MineimatorProjectReader.number(settings, "shape_tex_hoffset", 0D);
        this.offsetY = MineimatorProjectReader.number(settings, "shape_tex_voffset", 0D);
        this.repeatX = MineimatorProjectReader.number(settings, "shape_tex_hrepeat", 1D);
        this.repeatY = MineimatorProjectReader.number(settings, "shape_tex_vrepeat", 1D);

        double total = 0D;

        for (int i = 0; i < path.getSize() - 1; i++)
        {
            total += path.getPlace(i).distance(path.getPlace(i + 1));
        }

        this.length = Math.max(0.001D, this.fixed ? MineimatorProjectReader.number(settings, "shape_tex_length", 16D) : total);
    }

    /** One piece of the path, from a point to the next one. */
    private void add(int point, double from, double to)
    {
        double v1 = from / this.length;
        double v2 = to / this.length;

        if (this.band)
        {
            Vector3d up = this.path.getNormal(point);
            Vector3d nextUp = this.path.getNormal(point + 1);

            this.addQuad(
                this.at(point, this.path.getSide(point).negate()), this.at(point, this.path.getSide(point)),
                this.at(point + 1, this.path.getSide(point + 1).negate()), this.at(point + 1, this.path.getSide(point + 1)),
                new Vector3d[] {up, up, nextUp, nextUp}, new double[] {0D, 1D}, new double[] {v1, v2}
            );

            return;
        }

        for (int i = 0; i < this.detail; i++)
        {
            double u1 = i / (double) this.detail;
            double u2 = (i + 1D) / this.detail;
            Vector3d[] normals = {this.getAround(point, u1), this.getAround(point, u2), this.getAround(point + 1, u1), this.getAround(point + 1, u2)};
            Vector3d a = this.at(point, normals[0]);
            Vector3d b = this.at(point, normals[1]);
            Vector3d c = this.at(point + 1, normals[2]);
            Vector3d d = this.at(point + 1, normals[3]);

            this.addQuad(a, b, c, d, this.soften(normals), new double[] {u1, u2}, new double[] {v1, v2});

            if (!this.path.isClosed())
            {
                if (point == 0)
                {
                    this.addEnd(point, a, b, u1, u2, false);
                }

                if (point == this.path.getSize() - 2)
                {
                    this.addEnd(point + 1, c, d, u1, u2, true);
                }
            }
        }
    }

    private Vector3d getAround(int point, double turn)
    {
        return this.path.getSide(point).mul(Math.sin(turn * Math.PI * 2D)).add(this.path.getNormal(point).mul(Math.cos(turn * Math.PI * 2D))).normalize();
    }

    private Vector3d at(int point, Vector3d direction)
    {
        return this.path.getPlace(point).add(new Vector3d(direction).mul(this.radius * this.path.getScale(point)));
    }

    private Vector3d[] soften(Vector3d[] normals)
    {
        if (this.smoothLength && this.smoothRing)
        {
            return normals;
        }

        if (this.smoothLength)
        {
            Vector3d start = join(normals[0], normals[1]);
            Vector3d end = join(normals[2], normals[3]);

            return new Vector3d[] {start, start, end, end};
        }

        if (this.smoothRing)
        {
            Vector3d left = join(normals[0], normals[2]);
            Vector3d right = join(normals[1], normals[3]);

            return new Vector3d[] {left, right, left, right};
        }

        Vector3d all = join(normals);

        return new Vector3d[] {all, all, all, all};
    }

    private static Vector3d join(Vector3d... normals)
    {
        Vector3d sum = new Vector3d();

        for (Vector3d normal : normals)
        {
            sum.add(normal);
        }

        return sum.normalize();
    }

    private void addQuad(Vector3d a, Vector3d b, Vector3d c, Vector3d d, Vector3d[] normals, double[] u, double[] v)
    {
        MineimatorShapes.Vertex first = this.createSide(a, normals[0], u[0], v[0]);
        MineimatorShapes.Vertex second = this.createSide(b, normals[1], u[1], v[0]);
        MineimatorShapes.Vertex third = this.createSide(c, normals[2], u[0], v[1]);
        MineimatorShapes.Vertex fourth = this.createSide(d, normals[3], u[1], v[1]);

        this.shapes.add(fourth, first, second);
        this.shapes.add(fourth, third, first);
    }

    private MineimatorShapes.Vertex createSide(Vector3d place, Vector3d normal, double u, double v)
    {
        /* The sides and the two ends share a mapped picture, a third for each */
        double x = this.mapped ? u / 3D : u;
        double y = this.mirrorY ? 1D - v : v;

        x = this.mirrorX ? 1D - x : x;

        if (this.mapped)
        {
            x -= this.mirrorX ? 2D / 3D : 0D;
        }
        else
        {
            x = (x + this.offsetX) * this.repeatX;
            y = (y + this.offsetY) * (this.fixed ? 1D : this.repeatY);
        }

        return new MineimatorShapes.Vertex(place, normal, x, y);
    }

    private void addEnd(int point, Vector3d a, Vector3d b, double from, double to, boolean last)
    {
        Vector3d normal = this.path.getTangent(point).mul(last ? 1D : -1D);

        this.shapes.add(this.createEnd(a, normal, getEdge(from), last), this.createEnd(this.path.getPlace(point), normal, new double[] {0.5D, 0.5D}, last), this.createEnd(b, normal, getEdge(to), last));
    }

    private static double[] getEdge(double turn)
    {
        double angle = (turn + 0.25D) * Math.PI * 2D;

        return new double[] {(Math.cos(angle) + 1D) / 2D, (Math.sin(angle) + 1D) / 2D};
    }

    private MineimatorShapes.Vertex createEnd(Vector3d place, Vector3d normal, double[] at, boolean last)
    {
        double x = this.mapped ? at[0] / 3D + 1D / 3D : (at[0] - this.offsetX) * this.repeatX;
        double y = this.mapped ? at[1] : (at[1] + this.offsetY) * this.repeatY;

        x = this.mirrorX ? x : 1D - x;
        y = this.mirrorY ? 1D - y : y;

        if (last)
        {
            x += this.mapped ? 1D / 3D : 0D;
            y = 1D - (this.mapped ? y : y - this.offsetY * 2D);
        }

        return new MineimatorShapes.Vertex(place, normal, x, y);
    }
}
