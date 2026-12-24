package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryPoints;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Curved smear: what trails is left behind along the way it came, and what leads stays where it is, so a limb gets longer and never thinner than it is.
 * Each point tells it by itself, from the way it goes and the box of what it is part of: how much of the box there is in front of it and how much behind.
 * Zero-UI.
 */
public final class SmearCurve implements MeshDeform
{
    /** Places of the way that are worked out; between two of them it is straight. */
    private static final int STEPS = 16;
    /** The most parts an edge is cut into in something that turns in place, where every edge is. */
    private static final int MAX_SPIN_PARTS = 8;
    /** How many times fewer parts an edge across the way needs. */
    private static final float ACROSS = 0.125F;
    /** The parts of what goes from the leading side to the trailing one: they are not left behind evenly. */
    private static final int SIDES = 4;
    /** How far from the curve an edge may be, in blocks: a sixth of a texel. */
    private static final float TOLERANCE = 0.01F;
    /** The part of the way that tells where a point goes now. */
    private static final float NOW = 1F / 256F;
    /** A way shorter than this, in the units of the root, is none. */
    private static final float STILL = 1.0E-7F;
    /** How much bigger the box is taken, so a side that only just looks ahead does not turn from trailing to leading at once. */
    private static final float SOFT = 0.6F;
    /** The part of the way through the box, from the leading side, that stays; and the one at the trailing side that is all the way back. */
    private static final float LEADS = 0.4F;
    private static final float TRAILS = SOFT / (2F + 2F * SOFT);
    /** Something thinner than this has no sides to tell apart (blocks). */
    private static final float FLAT = 1.0E-3F;
    /** The centre of something that turns in place moves less than this next to its corners. */
    private static final float SPIN = 0.3F;
    /** Numbers of a matrix that moves points. */
    private static final int SIZE = 12;

    /** The way of each motion, from the one of the limb itself to the one of what everything hangs from. */
    private final Way[] ways;
    private final float lead;
    private final float squash;
    private final SmearNoise noise;
    private final Matrix4f nearest;
    private final Map<GeometryPiece.Part, Look> looks = new IdentityHashMap<>();
    private GeometryKey key;

    private static final class Way
    {
        private final SmearPull pull;
        private final int steps;
        /** Where a point was just before now, and at each place of the way: one matrix after the other. */
        private final float[] now = new float[SIZE];
        private final float[] places;

        private Way(SmearPull pull)
        {
            this.pull = pull;
            this.steps = pull.curve().isLine() ? 1 : STEPS;
            this.places = new float[(this.steps + 1) * SIZE];

            write(pull.curve().at(NOW), this.now, 0);

            for (int i = 0; i <= this.steps; i++)
            {
                write(pull.curve().at(pull.part() * i / this.steps), this.places, i * SIZE);
            }
        }

        /** Where a point goes now, not of length 1. */
        private Vector3f goes(Vector3f point, Vector3f dest)
        {
            return dest.set(
                point.x - along(this.now, 0, 0, point.x, point.y, point.z),
                point.y - along(this.now, 0, 1, point.x, point.y, point.z),
                point.z - along(this.now, 0, 2, point.x, point.y, point.z)
            );
        }

        /** How long all the way of a point is: straight to its middle, and from there to its end. */
        private float length(Vector3f point, Vector3f middle, Vector3f end)
        {
            this.at(this.steps / 2, point, middle);
            this.at(this.steps, point, end);

            return point.distance(middle) + middle.distance(end);
        }

        private Vector3f at(int step, Vector3f point, Vector3f dest)
        {
            int at = step * SIZE;

            return dest.set(
                along(this.places, at, 0, point.x, point.y, point.z),
                along(this.places, at, 1, point.x, point.y, point.z),
                along(this.places, at, 2, point.x, point.y, point.z)
            );
        }
    }

    /** What the points are part of, as each motion sees it. */
    private static final class Look
    {
        private final Matrix4f toBox;
        private final Vector3f centre;
        private final Vector3f half;
        private final boolean flatX;
        private final boolean flatY;
        private final boolean flatZ;
        /** The middle in the space of the root, the way it goes, and how much it measures along it. */
        private final Vector3f middle;
        private final Vector3f[] goes;
        private final float[] widths;
        /** Whether it turns in place, so its middle does not tell where it goes. */
        private final boolean[] spins;
        /** How many parts a unit of an edge along each way needs. */
        private final float[] densities;

        private Look(GeometryPiece.Part body, Way[] ways)
        {
            AABB box = body.box();

            this.toBox = new Matrix4f(body.matrix()).invert();
            this.half = new Vector3f((float) box.w, (float) box.h, (float) box.d).mul(0.5F);
            this.centre = new Vector3f((float) box.x, (float) box.y, (float) box.z).add(this.half);
            this.flatX = this.half.x < FLAT;
            this.flatY = this.half.y < FLAT;
            this.flatZ = this.half.z < FLAT;
            this.half.max(new Vector3f(FLAT));
            this.middle = body.centre(new Vector3f());
            this.goes = new Vector3f[ways.length];
            this.widths = new float[ways.length];
            this.spins = new boolean[ways.length];
            this.densities = new float[ways.length];

            for (int i = 0; i < ways.length; i++)
            {
                this.see(body, ways[i], i);
            }
        }

        private void see(GeometryPiece.Part body, Way way, int index)
        {
            Vector3f corner = new Vector3f();
            Vector3f goes = way.goes(this.middle, new Vector3f());
            Vector3f other = new Vector3f();
            float middle = goes.length();
            float most = 0F;
            float widest = 0F;

            for (int i = 0; i < 8; i++)
            {
                float move = way.goes(body.corner(i, corner), other).length();

                if (move > most)
                {
                    most = move;

                    if (middle < SPIN * move)
                    {
                        goes.set(other);
                    }
                }

                widest = Math.max(widest, corner.distance(this.middle) * 2F);
            }

            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;

            goes.normalize();

            for (int i = 0; i < 8; i++)
            {
                float place = body.corner(i, corner).dot(goes);

                min = Math.min(min, place);
                max = Math.max(max, place);
            }

            this.goes[index] = goes;
            this.spins[index] = middle < SPIN * most;
            this.widths[index] = Math.max(this.spins[index] ? widest : max - min, FLAT);

            /* An edge strays by an eighth of the way for each radian it turns, and only what is between the two sides is left along the way. In something that
             * turns in place the edges turn too, by a quarter of themselves */
            float turn = way.steps == 1 ? 0F : way.pull.curve().bend() * way.pull.part();
            float strays = turn * (way.pull.length() + (this.spins[index] ? 2F * this.widths[index] : 0F)) * way.pull.unit() / (8F * TOLERANCE);
            float parts = (float) Math.sqrt(strays) / (1F - LEADS - TRAILS);

            this.densities[index] = Math.max(SIDES, parts) / this.widths[index];
        }

        /** @param edge an edge, in the space of the root */
        private float parts(Vector3f edge)
        {
            float length = edge.length();
            float most = 0F;

            for (int i = 0; i < this.goes.length; i++)
            {
                float parts = this.spins[i] ? Math.min(MAX_SPIN_PARTS, length * this.densities[i]) : Math.max(Math.abs(edge.dot(this.goes[i])), length * ACROSS) * this.densities[i];

                most = Math.max(most, parts);
            }

            return most;
        }

        /** @return how much of its way a point is left behind, by its place and the way it goes (both are changed): 0 for what leads, 1 for what trails */
        private float trails(Vector3f point, Vector3f goes)
        {
            this.toBox.transformPosition(point).sub(this.centre).div(this.half);
            this.toBox.transformDirection(goes).div(this.half);

            float ahead = Math.min(ahead(point.x, goes.x, this.flatX), Math.min(ahead(point.y, goes.y, this.flatY), ahead(point.z, goes.z, this.flatZ)));
            float behind = Math.min(ahead(point.x, -goes.x, false), Math.min(ahead(point.y, -goes.y, false), ahead(point.z, -goes.z, false)));
            float part = (ahead / (ahead + behind) - LEADS) / (1F - TRAILS - LEADS);

            return part > 0F ? Math.min(part, 1F) : 0F;
        }

        /** How far the side of the box in front of a place is, along one axis. Both sides of a sheet are the one in front. */
        private static float ahead(float place, float goes, boolean flat)
        {
            float speed = Math.abs(goes);

            if (!(speed > 0F))
            {
                return Float.MAX_VALUE * 0.25F;
            }

            float at = flat ? 1F : Math.max(-1F, Math.min(1F, goes > 0F ? place : -place));

            return Math.min((1F + SOFT - at) / speed, Float.MAX_VALUE * 0.25F);
        }
    }

    private static void write(Matrix4f matrix, float[] out, int at)
    {
        for (int i = 0; i < SIZE; i++)
        {
            out[at + i] = matrix.get(i / 3, i % 3);
        }
    }

    private static float along(float[] matrix, int at, int axis, float x, float y, float z)
    {
        return matrix[at + axis] * x + matrix[at + 3 + axis] * y + matrix[at + 6 + axis] * z + matrix[at + 9 + axis];
    }

    /**
     * @param pulls   what each motion does, from the one of the limb itself to the one of what everything hangs from
     * @param lead    how much of the smear goes in front instead, 0 to 1
     * @param squash  how much it gets thinner to keep its volume, 0 to 1
     * @param nearest the matrix that is the most alike, for what cannot move its points
     */
    public SmearCurve(List<SmearPull> pulls, float lead, float squash, SmearNoise noise, Matrix4f nearest)
    {
        this.ways = pulls.stream().map(Way::new).toArray(Way[]::new);
        this.lead = lead;
        this.squash = squash;
        this.noise = noise;
        this.nearest = nearest;
    }

    @Override
    public Matrix4f nearest()
    {
        return this.nearest;
    }

    private Look look(GeometryPiece.Part body)
    {
        return this.looks.computeIfAbsent(body, (key) -> new Look(key, this.ways));
    }

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        Look look = this.look(bone.body());
        Vector3f way = new Vector3f(edge.b()).sub(edge.a());

        /* As long as it is at rest */
        way.mul(edge.length() / Math.max(way.length(), Float.MIN_NORMAL));
        bone.toRoot().transformDirection(way);

        /* What is almost a whole number is that number: the edges of a box are as long as its sides */
        int cuts = (int) Math.min(GeometryMesh.MAX_PARTS, Math.ceil(look.parts(way) - 0.01F));

        return this.noise.isNone() ? cuts : Math.max(cuts, (int) Math.ceil(edge.length() / this.noise.size()));
    }

    @Override
    public void move(GeometryPoints points)
    {
        Look look = this.look(points.body());

        /* What is flattened has no sides */
        if (!look.toBox.isFinite())
        {
            return;
        }

        float[] positions = points.positions();
        float[] back = new float[this.ways.length];
        Vector3f point = new Vector3f();
        Vector3f goes = new Vector3f();
        Vector3f spare = new Vector3f();
        Vector3f other = new Vector3f();

        for (int i = 0; i < positions.length; i += 3)
        {
            point.set(positions[i], positions[i + 1], positions[i + 2]);

            float keep = this.noise.isNone() ? 1F : this.keep(points.toFaces().transformPosition(point, spare));

            /* All of them are asked about where the point is, and not about where another one left it */
            for (int way = 0; way < back.length; way++)
            {
                back[way] = this.ways[way].goes(point, goes).length() > STILL ? look.trails(spare.set(point), goes) * keep - this.lead : Float.NaN;
            }

            for (int way = 0; way < back.length; way++)
            {
                if (!Float.isNaN(back[way]))
                {
                    this.pull(this.ways[way], look, way, point, back[way], goes, spare, other);
                }
            }

            positions[i] = point.x;
            positions[i + 1] = point.y;
            positions[i + 2] = point.z;
        }
    }

    private float keep(Vector3f rest)
    {
        return this.noise.keep(rest.x, rest.y, rest.z);
    }

    /** @param back how much of the way the point goes back; under 0 it goes on instead */
    private void pull(Way way, Look look, int index, Vector3f point, float back, Vector3f goes, Vector3f spare, Vector3f other)
    {
        float length = back < 0F || this.squash > 0F ? way.length(point, spare, other) : 0F;

        if (length > 0F && this.squash > 0F && way.goes(point, goes).length() > STILL)
        {
            goes.normalize();
            /* Across the way it goes, to the middle of the limb; it gets as thin as its own way is long, so nothing changes near the pivot of a turn */
            spare.set(look.middle).sub(point);
            spare.sub(goes.mul(spare.dot(goes)));
            point.add(spare.mul((1F - (float) (1D / Math.sqrt(1F + length / look.widths[index]))) * this.squash));
        }

        if (back < 0F)
        {
            /* In front it goes on straight: what comes next is not known */
            if (way.goes(point, goes).length() > STILL)
            {
                point.add(goes.normalize().mul(-back * length));
            }

            return;
        }

        float step = back * way.steps;
        int from = Math.min(way.steps - 1, (int) step);

        way.at(from, point, spare);
        way.at(from + 1, point, other);
        point.set(spare).lerp(other, step - from);
    }

    @Override
    public void key(GeometryKey key)
    {
        if (this.key == null)
        {
            GeometryKey own = new GeometryKey().add(this.lead).add(this.squash).add(this.ways.length);

            this.noise.key(own);

            for (Way way : this.ways)
            {
                own.add(way.pull.part()).add(way.pull.length());
                way.pull.curve().key(own);
            }

            this.key = own;
        }

        key.add(this.key);
    }
}
