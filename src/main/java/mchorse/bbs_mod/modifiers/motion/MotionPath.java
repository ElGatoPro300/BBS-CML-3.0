package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The way every point of a form came to where it is, step by step from the present back, in the space the root of the form has <em>now</em>. Step 0 is
 * the present. Zero-UI.
 */
public final class MotionPath
{
    /** A matrix that squeezes space more than this cannot be undone (a form or a bone with no size). */
    private static final float FLAT = 1.0E-12F;
    private static final Matrix4f HERE = new Matrix4f();
    /** How little the numbers of a matrix change in something that does not move. */
    private static final float SAME = 1.0E-5F;

    /** Finds out from where a bone is now to where it was, for each step. */
    private final Function<String, Matrix4f[]> known;
    private final Map<String, Matrix4f[]> bones = new HashMap<>();
    /** How long ago each step was, in ticks. */
    private final float[] ages;
    private final Map<String, MotionPath> within = new HashMap<>();
    /** The bones as they are now. */
    private final Map<String, Matrix4f> present;
    private final Matrix4f world;
    /** Where the actor is, which the matrix does not have. */
    private final Vector3d position;
    private final int end;

    /**
     * @param samples     from the present back, at least the present
     * @param cutDistance a step longer than this (blocks in a tick) is a teleport or a film cut, and the path ends before it; at most 0 disables the check
     */
    MotionPath(List<MotionSample> samples, MotionFrame frame, float cutDistance)
    {
        this(samples, frame, cutDistance, false);
    }

    /** @param facing whether the form always stands as it does now, whatever it turned */
    MotionPath(List<MotionSample> samples, MotionFrame frame, float cutDistance, boolean facing)
    {
        MotionSample now = samples.get(0);
        Matrix4f place = frame.place(now, now);

        this.present = now.bones();
        this.position = now.position();
        this.world = new Matrix4f(now.actor()).mul(now.carrier()).mul(now.own());
        this.end = isFlat(place) ? 0 : beforeCut(samples, cutDistance);
        this.ages = new float[this.end + 1];

        Matrix4f[] form = new Matrix4f[this.end + 1];
        Matrix4f back = this.end == 0 ? null : new Matrix4f(place).invert();

        for (int step = 1; step <= this.end; step++)
        {
            Matrix4f then = frame.place(samples.get(step), now);

            form[step] = new Matrix4f(back).mul(facing ? then.set3x3(place) : then);
            this.ages[step] = samples.get(step).age();
        }

        this.known = (bone) -> stepsOf(samples, form, bone);
    }

    /** The same way looked at in another manner. */
    private MotionPath(MotionPath path, float[] ages, Function<String, Matrix4f[]> known)
    {
        this.present = path.present;
        this.world = path.world;
        this.position = path.position;
        this.end = ages.length - 1;
        this.ages = ages;
        this.known = known;
    }

    private static Matrix4f[] stepsOf(List<MotionSample> samples, Matrix4f[] form, String bone)
    {
        Matrix4f now = samples.get(0).bones().get(bone);

        if (now == null || isFlat(now))
        {
            return form;
        }

        Matrix4f back = new Matrix4f(now).invert();
        Matrix4f[] steps = new Matrix4f[form.length];

        for (int step = 1; step < steps.length; step++)
        {
            Matrix4f then = samples.get(step).bones().get(bone);

            steps[step] = then == null ? form[step] : new Matrix4f(form[step]).mul(then).mul(back);
        }

        return steps;
    }

    /** Leaves one motion out of another; what was flattened then has no way back, and nothing is left out. */
    private static Matrix4f without(Matrix4f motion, Matrix4f other)
    {
        Matrix4f back = new Matrix4f(other).invert();

        return back.isFinite() ? back.mul(motion) : motion;
    }

    private static boolean isFlat(Matrix4f matrix)
    {
        return !(Math.abs(matrix.determinant3x3()) > FLAT);
    }

    /** The last step before a cut. The travel of the actor tells it, also when that motion does not count. */
    private static int beforeCut(List<MotionSample> samples, float cutDistance)
    {
        for (int step = 1; cutDistance > 0F && step < samples.size(); step++)
        {
            MotionSample to = samples.get(step - 1);
            MotionSample from = samples.get(step);

            if (from.position().distance(to.position()) > cutDistance * Math.max(1F, from.age() - to.age()))
            {
                return step - 1;
            }
        }

        return samples.size() - 1;
    }

    /** The last step; 0 when there is no past to follow. */
    public int end()
    {
        return this.end;
    }

    /**
     * The same way without what a bone does: where each point was next to it, seen from where the bone is now. What only goes along with it stands still.
     *
     * @param bone one the past does not know is the form
     */
    public MotionPath within(String bone)
    {
        return this.within.computeIfAbsent(bone, (name) -> new MotionPath(this, this.ages, (other) ->
        {
            Matrix4f[] steps = new Matrix4f[this.end + 1];

            for (int step = 1; step <= this.end; step++)
            {
                steps[step] = without(this.step(other, step), this.step(name, step));
            }

            return steps;
        }));
    }

    /** What came before a step, as if each bone had gone on together with it since then: where it was, seen from where it is now. */
    public MotionPath before(int step)
    {
        float[] ages = new float[this.end - step + 1];

        for (int i = 1; i < ages.length; i++)
        {
            ages[i] = this.ages[step + i] - this.ages[step];
        }

        return new MotionPath(this, ages, (bone) ->
        {
            Matrix4f[] steps = new Matrix4f[ages.length];

            for (int i = 1; i < steps.length; i++)
            {
                steps[i] = without(this.step(bone, step + i), this.step(bone, step));
            }

            return steps;
        });
    }

    /** Whether a bone is where it was all the time. */
    public boolean isStill(String bone)
    {
        for (int step = 1; step <= this.end; step++)
        {
            if (!this.step(bone, step).equals(HERE, SAME))
            {
                return false;
            }
        }

        return true;
    }

    /** How long ago a step was, in ticks. */
    public float age(int step)
    {
        return this.ages[step];
    }

    /**
     * Where a point was.
     *
     * @param bone  the bone it moves with; one the past does not know moves with the form
     * @param point the place it has now, in the space of the root
     */
    public Vector3f at(String bone, Vector3f point, int step, Vector3f dest)
    {
        return step == 0 ? dest.set(point) : this.bone(bone)[step].transformPosition(point, dest);
    }

    /** @return from where a bone is now to where it was, in the space of the root. It is read and never changed */
    Matrix4f step(String bone, int step)
    {
        return step == 0 ? HERE : this.bone(bone)[step];
    }

    /** @return where a bone is, in the space of the root; the identity for the form, and for one the past does not know. It is read and never changed */
    public Matrix4f now(String bone)
    {
        Matrix4f now = this.present.get(bone);

        return now == null || isFlat(now) ? HERE : now;
    }

    /** Where a bone was, next to where it is ({@link #now}). */
    public Matrix4f then(String bone, int step)
    {
        return new Matrix4f(this.step(bone, step)).mul(this.now(bone));
    }

    /** How a bone was turned in the middle of a step, from how it is now. */
    Quaternionf facing(String bone, int step)
    {
        Quaternionf after = this.step(bone, step - 1).getNormalizedRotation(new Quaternionf());

        return after.slerp(this.step(bone, step).getNormalizedRotation(new Quaternionf()), 0.5F);
    }

    /** How much a bone turned from a step to the one after it, in degrees. */
    float turnOf(String bone, int step)
    {
        Quaternionf after = this.step(bone, step - 1).getNormalizedRotation(new Quaternionf());
        Quaternionf turn = after.conjugate().mul(this.step(bone, step).getNormalizedRotation(new Quaternionf()));

        return (float) Math.toDegrees(2D * Math.atan2(Math.sqrt(turn.x * turn.x + turn.y * turn.y + turn.z * turn.z), Math.abs(turn.w)));
    }

    /** How much a bone turned from a step to the present, in degrees, adding up every step. */
    float turn(String bone, int end)
    {
        float turned = 0F;

        for (int step = 1; step <= end; step++)
        {
            turned += this.turnOf(bone, step);
        }

        return turned;
    }

    /** The length in blocks of a vector of the space of the root: a form may be drawn bigger or smaller than it is. */
    public float blocks(Vector3f vector)
    {
        return this.world.transformDirection(vector, new Vector3f()).length();
    }

    /** The place in the world of a point of the space of the root. */
    public Vector3d place(Vector3f point)
    {
        return new Vector3d(this.world.transformPosition(point, new Vector3f())).add(this.position);
    }

    /** Takes a vector of the world to the space of the root, or gives {@code null} for a form with no size. */
    public Vector3f fromWorld(Vector3f vector)
    {
        return isFlat(this.world) ? null : new Matrix4f(this.world).invert().transformDirection(vector, new Vector3f());
    }

    private Matrix4f[] bone(String bone)
    {
        return this.bones.computeIfAbsent(bone, this.known);
    }
}
