package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The way every point of a form came to where it is, step by step from the present back, in the space the root of the form has <em>now</em>. Step 0 is
 * the present. Zero-UI.
 */
public final class MotionPath
{
    /** A matrix that squeezes space more than this cannot be undone (a form or a bone with no size). */
    private static final float FLAT = 1.0E-12F;
    private static final Matrix4f HERE = new Matrix4f();

    private final List<MotionSample> samples;
    /** From where the form is now to where it was, for each step. */
    private final Matrix4f[] form;
    private final Map<String, Matrix4f[]> bones = new HashMap<>();
    private final Matrix4f world;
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

        this.samples = samples;
        this.world = new Matrix4f(now.actor()).mul(now.carrier()).mul(now.own());
        this.end = isFlat(place) ? 0 : beforeCut(samples, cutDistance);
        this.form = new Matrix4f[this.end + 1];

        Matrix4f back = this.end == 0 ? null : new Matrix4f(place).invert();

        for (int step = 1; step <= this.end; step++)
        {
            Matrix4f then = frame.place(samples.get(step), now);

            this.form[step] = new Matrix4f(back).mul(facing ? then.set3x3(place) : then);
        }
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

    /** How long ago a step was, in ticks. */
    public float age(int step)
    {
        return this.samples.get(step).age();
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

    /** How much a bone turned from a step to the present, in degrees, adding up every step. */
    float turn(String bone, int end)
    {
        Matrix4f[] steps = this.bone(bone);
        Quaternionf after = new Quaternionf();
        Quaternionf before = new Quaternionf();
        double turned = 0D;

        for (int step = 1; step <= end; step++)
        {
            steps[step].getNormalizedRotation(before);
            after.conjugate().mul(before);
            turned += 2D * Math.atan2(Math.sqrt(after.x * after.x + after.y * after.y + after.z * after.z), Math.abs(after.w));
            after.set(before);
        }

        return (float) Math.toDegrees(turned);
    }

    /** The length in blocks of a vector of the space of the root: a form may be drawn bigger or smaller than it is. */
    public float blocks(Vector3f vector)
    {
        return this.world.transformDirection(vector, new Vector3f()).length();
    }

    /** Takes a vector of the world to the space of the root, or gives {@code null} for a form with no size. */
    Vector3f fromWorld(Vector3f vector)
    {
        return isFlat(this.world) ? null : new Matrix4f(this.world).invert().transformDirection(vector, new Vector3f());
    }

    private Matrix4f[] bone(String bone)
    {
        return this.bones.computeIfAbsent(bone, (name) ->
        {
            Matrix4f now = this.samples.get(0).bones().get(name);

            if (now == null || isFlat(now))
            {
                return this.form;
            }

            Matrix4f back = new Matrix4f(now).invert();
            Matrix4f[] steps = new Matrix4f[this.end + 1];

            for (int step = 1; step <= this.end; step++)
            {
                Matrix4f then = this.samples.get(step).bones().get(name);

                steps[step] = then == null ? this.form[step] : new Matrix4f(this.form[step]).mul(then).mul(back);
            }

            return steps;
        });
    }
}
