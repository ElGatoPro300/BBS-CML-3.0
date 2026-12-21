package mchorse.bbs_mod.cubic.bend;

import org.joml.Vector3f;

/**
 * How a bone bends at a joint inside its own geometry. It belongs to the model; the angle of the moment comes from the
 * pose. Lengths are in pixels from the pivot of the bone, angles in degrees.
 */
public final class BoneBend
{
    public static final float DEFAULT_SIZE = 4F;
    public static final float MIN_SIZE = 0.001F;

    /** The axis along the limb, which the joint cuts: 0 is X, 1 is Y, 2 is Z. */
    public int axis = 1;
    /** Whether the half that moves is the one toward the positive end of {@link #axis}. */
    public boolean positive;
    /** The position of the joint along {@link #axis}. */
    public float offset;
    /** The length of the zone that curves, centered at the joint. */
    public float size = DEFAULT_SIZE;

    /** The angle of the limb when the pose adds nothing. */
    public final Vector3f rest = new Vector3f();
    public final Vector3f min = new Vector3f(-180F);
    public final Vector3f max = new Vector3f(180F);

    private final boolean[] enabled = new boolean[3];
    private final boolean[] inverted = new boolean[3];

    /** Whether the limb can turn around a component (0 to 2). */
    public boolean isEnabled(int component)
    {
        return this.enabled[component];
    }

    public void setEnabled(int component, boolean enabled)
    {
        this.enabled[component] = enabled;
    }

    /** Whether the angle of a component (0 to 2) changes its sign, after the limits. */
    public boolean isInverted(int component)
    {
        return this.inverted[component];
    }

    public void setInverted(int component, boolean inverted)
    {
        this.inverted[component] = inverted;
    }

    public float getSize()
    {
        return Math.max(MIN_SIZE, Math.abs(this.size));
    }

    /** The angle that is applied for an angle asked by the pose: within the limits, with its sign. */
    public float limit(int component, float angle)
    {
        float limited = Math.max(this.min.get(component), Math.min(this.max.get(component), angle));

        return this.inverted[component] ? limited * -1F : limited;
    }
}
