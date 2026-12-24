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
    private final Map<GeometryPiece.Part, Float> known = new IdentityHashMap<>();

    public MotionPace(MotionPath path, MotionTolerance tolerance)
    {
        this.path = path;
        this.tolerance = tolerance;
    }

    /** @return how much the motion of the one that goes the fastest counts, by the tolerance, 0 to 1 */
    public float factor(Iterable<GeometryPiece.Part> parts)
    {
        float most = 0F;

        for (GeometryPiece.Part part : parts)
        {
            Float factor = this.known.get(part);

            if (factor == null)
            {
                factor = this.path.isStill(part.bone()) ? 0F : this.measure(part);
                this.known.put(part, factor);
            }

            most = Math.max(most, factor);
        }

        return most;
    }

    private float measure(GeometryPiece.Part part)
    {
        Vector3f corner = new Vector3f();
        Vector3f from = new Vector3f();
        Vector3f to = new Vector3f();
        float speed = 0F;

        for (int i = 0; i < 8; i++)
        {
            part.corner(i, corner);
            to.set(corner);

            for (int step = 1; step <= this.path.end(); step++)
            {
                this.path.at(part.bone(), corner, step, from);

                float move = this.path.blocks(to.sub(from));
                float time = this.path.age(step) - this.path.age(step - 1);

                speed = time > 0F ? Math.max(speed, move / time) : speed;
                to.set(from);
            }
        }

        return this.tolerance.factor(speed, this.tolerance.looksAtTurn() ? this.turn(part.bone()) : 0F);
    }

    /** The most a bone turned, in degrees per tick. */
    private float turn(String bone)
    {
        float most = 0F;

        for (int step = 1; step <= this.path.end(); step++)
        {
            float time = this.path.age(step) - this.path.age(step - 1);

            most = time > 0F ? Math.max(most, this.path.turnOf(bone, step) / time) : most;
        }

        return most;
    }
}
