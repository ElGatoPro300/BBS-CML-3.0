package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryGrain;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryPoints;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * The Curved smear: each point is left behind along the way it came. In a turn, what is far from the joint is left behind the most, so the limb bends: it is as
 * rings around it that get apart from each other, and are never narrower than the limb is ({@link SmearRings}). What goes straight is left behind from its
 * leading side to the trailing one, as in {@link SmearDeform}. Zero-UI.
 */
public final class SmearCurve implements MeshDeform
{
    /** Places of the way that are worked out; between two of them it is straight. */
    private static final int STEPS = 16;
    /** How far from the curve an edge may be, in blocks: a sixth of a texel. */
    private static final float TOLERANCE = 0.01F;
    /** A way shorter than this, in the units of the root, is none. */
    private static final float STILL = 1.0E-7F;
    /** Numbers of a matrix that moves points. */
    private static final int SIZE = 12;

    /** The way of each motion, from the one of the limb itself to the one of what everything hangs from. */
    private final Way[] ways;
    private final float lead;
    private final float squash;
    private final SmearNoise noise;
    /** The end of the smear when it dissolves, or {@code null}. */
    private final SmearTip tip;
    private final Matrix4f nearest;
    private final Map<GeometryPiece.Part, SmearRings> rings = new IdentityHashMap<>();
    private GeometryKey key;

    private static final class Way
    {
        private final SmearPull pull;
        private final SmearSpan span;
        private final int steps;
        /** Where a point was at each place of the way: one matrix after the other. */
        private final float[] places;
        /** How many parts a unit of an edge needs, along where it goes and along the limb. */
        private final float along;
        private final float across;

        private Way(SmearPull pull)
        {
            this.pull = pull;
            /* In a turn a ring goes whole */
            this.span = new SmearSpan(pull, pull.turn().turns());
            this.steps = pull.curve().isLine() ? 1 : STEPS;
            this.places = new float[(this.steps + 1) * SIZE];

            for (int i = 0; i <= this.steps; i++)
            {
                write(pull.curve().at(pull.part() * i / this.steps), this.places, i * SIZE);
            }

            /* An edge strays from its curve by an eighth of the way for each radian it turns */
            float parts = this.steps == 1 ? 0F : (float) Math.sqrt(pull.curve().bend() * pull.part() * pull.length() * pull.unit() / (8F * TOLERANCE));

            this.along = parts * this.span.sides() / this.span.width();
            this.across = parts * pull.turn().rate();
        }

        /** How long all the way of a point is: straight to its middle, and from there to its end. */
        private float length(Vector3f point, Vector3f middle, Vector3f end)
        {
            this.at(this.steps / 2, point, middle);
            this.at(this.steps, point, end);

            return point.distance(middle) + middle.distance(end);
        }

        private void at(int step, Vector3f point, Vector3f dest)
        {
            int at = step * SIZE;

            dest.set(
                along(this.places, at, point.x, point.y, point.z),
                along(this.places, at + 1, point.x, point.y, point.z),
                along(this.places, at + 2, point.x, point.y, point.z)
            );
        }
    }

    /** Moves points one by one. */
    private static final class Mover
    {
        private final Way[] ways;
        private final float lead;
        private final Vector3f goes = new Vector3f();
        private final Vector3f spare = new Vector3f();
        private final Vector3f other = new Vector3f();

        private Mover(Way[] ways, float lead)
        {
            this.ways = ways;
            this.lead = lead;
        }

        private void move(Vector3f point, float keep, float squash)
        {
            /* A limb bends, and then it is what it hangs from that takes it along as it is */
            for (Way way : this.ways)
            {
                float goes = way.pull.turn().goes(point, this.goes).length();

                /* The pivot of a turn stays */
                if (goes > STILL)
                {
                    this.pull(way, point, way.span.back(point, goes) * keep - this.lead, squash);
                }
            }
        }

        /** @param back how much of the way the point goes back; under 0 it goes on instead */
        private void pull(Way way, Vector3f point, float back, float squash)
        {
            float length = back < 0F || squash > 0F ? way.length(point, this.spare, this.other) : 0F;

            if (squash > 0F)
            {
                /* Across the way it goes, to the middle; it gets as thin as its own way is long, so nothing changes near the pivot of a turn */
                way.pull.piece().centre(this.spare).sub(point);
                this.spare.sub(this.goes.set(way.span.goes()).mul(this.spare.dot(way.span.goes())));
                point.add(this.spare.mul((1F - (float) (1D / Math.sqrt(1F + length / way.span.width()))) * squash));
            }

            if (back < 0F)
            {
                /* In front it goes on straight: what comes next is not known */
                if (way.pull.turn().goes(point, this.goes).length() > STILL)
                {
                    point.add(this.goes.normalize().mul(-back * length));
                }

                return;
            }

            float step = back * way.steps;
            int from = Math.min(way.steps - 1, (int) step);

            way.at(from, point, this.spare);
            way.at(from + 1, point, this.other);
            point.set(this.spare).lerp(this.other, step - from);
        }
    }

    private static void write(Matrix4f matrix, float[] out, int at)
    {
        for (int i = 0; i < SIZE; i++)
        {
            out[at + i] = matrix.get(i / 3, i % 3);
        }
    }

    private static float along(float[] matrix, int at, float x, float y, float z)
    {
        return matrix[at] * x + matrix[at + 3] * y + matrix[at + 6] * z + matrix[at + 9];
    }

    /**
     * @param pulls    what each motion does, from the one of the limb itself to the one of what everything hangs from
     * @param lead     how much of the smear goes in front instead, 0 to 1
     * @param squash   how much it gets thinner to keep its volume, 0 to 1
     * @param dissolve what is left out of its end
     * @param nearest  the matrix that is the most alike, for what cannot move its points
     */
    public SmearCurve(List<SmearPull> pulls, float lead, float squash, SmearNoise noise, SmearDissolve dissolve, Matrix4f nearest)
    {
        this.ways = pulls.stream().map(Way::new).toArray(Way[]::new);
        this.lead = lead;
        this.squash = squash;
        this.noise = noise;
        this.tip = dissolve.isNone() ? null : new SmearTip(dissolve, pulls, Arrays.stream(this.ways).map((way) -> way.span).toList());
        this.nearest = nearest;
    }

    private SmearCurve(SmearCurve curve, SmearNoise noise)
    {
        this.ways = curve.ways;
        this.lead = curve.lead;
        this.squash = curve.squash;
        this.noise = noise;
        this.tip = curve.tip;
        this.nearest = curve.nearest;
    }

    @Override
    public GeometryDeform grained(DoubleSupplier grain)
    {
        SmearNoise noise = this.noise.isNone() ? this.noise : this.noise.atLeast((float) grain.getAsDouble());

        return noise == this.noise ? this : new SmearCurve(this, noise);
    }

    @Override
    public Matrix4f nearest()
    {
        return this.nearest;
    }

    @Override
    public int cuts(GeometryEdge edge, BoneDeform bone)
    {
        Vector3f side = new Vector3f(edge.b()).sub(edge.a());

        /* As long as it is at rest */
        side.mul(edge.length() / Math.max(side.length(), Float.MIN_NORMAL));
        bone.toRoot().transformDirection(side);

        float length = side.length();
        float parts = 1F;

        for (Way way : this.ways)
        {
            parts = Math.max(parts, Math.max(Math.abs(side.dot(way.span.goes())) * way.along, length * way.across));
        }

        /* What is almost a whole number is that number */
        int cuts = (int) Math.min(GeometryMesh.MAX_PARTS, Math.ceil(parts - 0.01F));

        return this.noise.isNone() ? cuts : Math.max(cuts, GeometryGrain.parts(edge.length(), this.noise.size()));
    }

    @Override
    public boolean choosesBlocks()
    {
        return this.tip != null;
    }

    @Override
    public int blocks(GeometryEdge edge)
    {
        return this.tip.blocks(edge);
    }

    @Override
    public boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        return this.tip.keeps(block, bone);
    }

    @Override
    public void move(GeometryPoints points)
    {
        Mover mover = new Mover(this.ways, this.lead);
        SmearRings rings = this.rings.computeIfAbsent(points.body(), (body) -> this.rings(body, mover));
        float[] positions = points.positions();
        Vector3f point = new Vector3f();
        Vector3f missing = new Vector3f();

        for (int i = 0; i < positions.length; i += 3)
        {
            point.set(positions[i], positions[i + 1], positions[i + 2]);

            float keep = this.noise.isNone() ? 1F : this.keep(points.rest(i / 3, missing.set(point)));

            rings.missing(point, missing).mul(keep);
            mover.move(point, keep, this.squash);
            point.add(missing);

            positions[i] = point.x;
            positions[i + 1] = point.y;
            positions[i + 2] = point.z;
        }
    }

    /** The middle line of a limb, or of what it holds, goes along the longest side of its box. */
    private SmearRings rings(GeometryPiece.Part body, Mover mover)
    {
        AABB box = body.box();
        Vector3f half = new Vector3f((float) box.w, (float) box.h, (float) box.d).mul(0.5F);
        Vector3f middle = new Vector3f((float) box.x, (float) box.y, (float) box.z).add(half);
        int longest = half.maxComponent();
        Vector3f along = new Vector3f().setComponent(longest, half.get(longest));

        return new SmearRings(
            body.matrix().transformPosition(new Vector3f(middle).sub(along)), body.matrix().transformPosition(middle.add(along)),
            (point) -> mover.move(point, 1F, 0F)
        );
    }

    /** How much of its way a point keeps, by its place on the limb at rest. */
    private float keep(Vector3f rest)
    {
        return this.noise.keep(rest.x, rest.y, rest.z);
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
                way.pull.key(own);
                way.span.key(own);
            }

            if (this.tip != null)
            {
                this.tip.dissolve().key(own);
            }

            this.key = own;
        }

        key.add(this.key);
    }
}
