package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionSample;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;

/**
 * How far some bones travelled in the world, for the minimum travel of a Trail: an arm that moves leaves copies behind although the form stays in its place. It
 * is known from the present back, so its values are 0 now and lower before; only how much there is from one time to another says something. Zero-UI.
 */
public final class TrailLimbTravel implements TrailAxis
{
    /** The longest it looks back, in ticks. A copy that is older counts what moved since then. */
    public static final double MAX_WINDOW = 100D;
    /** How much more than the oldest copy has to be known, in ticks: the threshold also looks at what there was a moment before. */
    public static final double MARGIN = 0.5D;

    /** Everything went further than any minimum: with it the copies are planned to know which moments may be needed. */
    public static final TrailAxis FAR = TrailAxis.scaled(1.0E9D);

    /** Blocks from the joint of a bone to the places that are looked at: at the joint itself a turn is not seen. */
    private static final float REACH = 0.5F;
    /** A matrix that squeezes space more than this cannot be undone. */
    private static final float FLAT = 1.0E-12F;

    private final double now;
    private final double[] ages;
    /** The way of the bone that travelled the most from each moment to the present. */
    private final double[] travels;

    /**
     * @param samples     from the present back
     * @param frame       which motion counts
     * @param now         the time the present is, on the clock of the copies
     * @param cutDistance a step of the actor longer than this (blocks in a tick) is a teleport or a film cut, and not travel; at most 0 disables the check
     * @return {@code null} when none of the bones is known
     */
    public static TrailLimbTravel of(List<MotionSample> samples, Collection<String> bones, MotionFrame frame, double now, double cutDistance)
    {
        double[] ages = new double[samples.size()];
        double[] travels = new double[samples.size()];
        boolean known = false;

        for (int i = 0; i < ages.length; i++)
        {
            ages[i] = samples.get(i).age();
        }

        for (String bone : bones)
        {
            known |= add(samples, bone, frame, cutDistance, travels);
        }

        return known ? new TrailLimbTravel(now, ages, travels) : null;
    }

    /** @return the way of the one that travelled the most of some, or {@code null} when there is none */
    public static TrailAxis furthest(List<TrailAxis> travels)
    {
        if (travels.size() < 2)
        {
            return travels.isEmpty() ? null : travels.get(0);
        }

        return new TrailAxis()
        {
            @Override
            public double value(double time)
            {
                return travels.stream().mapToDouble((travel) -> travel.value(time)).min().orElse(0D);
            }

            @Override
            public double timeAt(double value, double notBefore, double now)
            {
                return Double.NaN;
            }
        };
    }

    /** @return whether the bone is known */
    private static boolean add(List<MotionSample> samples, String bone, MotionFrame frame, double cutDistance, double[] travels)
    {
        /* The form itself, by its root */
        Matrix4f present = bone.equals(PieceReach.FORM) ? new Matrix4f() : samples.get(0).bones().get(bone);

        if (present == null)
        {
            return false;
        }

        /* One with no size is not seen, and does not travel */
        if (!(Math.abs(present.determinant3x3()) > FLAT))
        {
            return true;
        }

        Matrix4f back = new Matrix4f(present).invert();
        Vector3f joint = present.getTranslation(new Vector3f());
        Vector3f point = new Vector3f();
        Vector3f[] places = new Vector3f[4];
        double travel = 0D;

        for (int i = 0; i < samples.size(); i++)
        {
            MotionSample sample = samples.get(i);
            Matrix4f matrix = frame.place(sample, samples.get(0)).mul(sample.bones().getOrDefault(bone, present)).mul(back);
            double step = 0D;

            for (int k = 0; k < places.length; k++)
            {
                matrix.transformPosition(point.set(joint).add(k == 1 ? REACH : 0F, k == 2 ? REACH : 0F, k == 3 ? REACH : 0F));

                Vector3f place = new Vector3f(point);

                step = places[k] == null ? 0D : Math.max(step, place.distance(places[k]));
                places[k] = place;
            }

            travel += i > 0 && !isCut(samples.get(i - 1), sample, cutDistance) ? step : 0D;
            travels[i] = Math.max(travels[i], travel);
        }

        return true;
    }

    private static boolean isCut(MotionSample to, MotionSample from, double cutDistance)
    {
        return cutDistance > 0D && from.position().distance(to.position()) > cutDistance * Math.max(1D, from.age() - to.age());
    }

    private TrailLimbTravel(double now, double[] ages, double[] travels)
    {
        this.now = now;
        this.ages = ages;
        this.travels = travels;
    }

    @Override
    public double value(double time)
    {
        double age = this.now - time;

        if (!(age > 0D))
        {
            return 0D;
        }

        for (int i = 1; i < this.ages.length; i++)
        {
            if (age < this.ages[i])
            {
                return -(this.travels[i - 1] + (this.travels[i] - this.travels[i - 1]) * (age - this.ages[i - 1]) / (this.ages[i] - this.ages[i - 1]));
            }
        }

        return -this.travels[this.travels.length - 1];
    }

    /** No copy is spaced on it. */
    @Override
    public double timeAt(double value, double notBefore, double now)
    {
        return Double.NaN;
    }
}
