package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * How fast what is drawn with some bones goes. It is the speed of the fastest moment of the window and not the mean of all of it: something that starts at
 * once is as fast in its first frame as later, so what follows it neither waits for the window to fill up nor comes in all in one go. Zero-UI.
 */
public final class MotionPace
{
    private final MotionPath path;
    private final MotionTolerance tolerance;
    /** How much the motion of each step counts. */
    private final Map<GeometryPiece.Part, float[]> known = new IdentityHashMap<>();
    /** How fast it goes in each step, in blocks per tick. */
    private final Map<GeometryPiece.Part, float[]> speeds = new IdentityHashMap<>();

    public MotionPace(MotionPath path, MotionTolerance tolerance)
    {
        this.path = path;
        this.tolerance = tolerance;
    }

    /**
     * @param from the step the part of the way that is looked at starts at, and the one it ends at
     * @return how much the motion of the one that goes the fastest counts, by the tolerance, 0 to 1
     */
    public float factor(Iterable<GeometryPiece.Part> parts, int from, int to)
    {
        float most = 0F;

        for (GeometryPiece.Part part : parts)
        {
            float[] factors = this.known.computeIfAbsent(part, this::measure);

            for (int step = from + 1; step <= to; step++)
            {
                most = Math.max(most, factors[step]);
            }
        }

        return most;
    }

    /** @return how fast the one that goes the fastest is in a step, in blocks per tick */
    float speed(Iterable<GeometryPiece.Part> parts, int step)
    {
        float most = 0F;

        for (GeometryPiece.Part part : parts)
        {
            this.known.computeIfAbsent(part, this::measure);
            most = Math.max(most, this.speeds.get(part)[step]);
        }

        return most;
    }

    private float[] measure(GeometryPiece.Part part)
    {
        float[] factors = new float[this.path.end() + 1];
        float[] speeds = new float[factors.length];

        this.speeds.put(part, speeds);

        if (this.path.isStill(part.bone()))
        {
            return factors;
        }

        Vector3f corner = new Vector3f();
        Vector3f from = new Vector3f();
        Vector3f to = new Vector3f();

        for (int step = 1; step < factors.length; step++)
        {
            float time = this.path.age(step) - this.path.age(step - 1);
            float move = 0F;

            for (int i = 0; time > 0F && i < 8; i++)
            {
                part.corner(i, corner);
                this.path.at(part.bone(), corner, step - 1, to);
                this.path.at(part.bone(), corner, step, from);
                move = Math.max(move, this.path.blocks(to.sub(from)));
            }

            speeds[step] = move > 0F ? move / time : 0F;
            factors[step] = move > 0F ? this.tolerance.factor(move / time, this.tolerance.looksAtTurn() ? this.path.turnOf(part.bone(), step) / time : 0F) : 0F;
        }

        return factors;
    }
}
