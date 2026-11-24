package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.modifiers.trail.CopyHost;

/**
 * What the planner needs from the host that evaluates the Array: what every generator needs
 * ({@link CopyHost}), the size of the form and the object offset.
 */
public interface ArrayHost extends CopyHost
{
    /** Size of the form in blocks (X, Y, Z) for the relative offset: 1 block when the form has no clear size. */
    default double[] formSize()
    {
        return new double[] {1D, 1D, 1D};
    }

    /**
     * The transform of the offset object relative to the form that carries the Array at a time, or
     * {@code null} when there is none (a missing object gives no step).
     */
    default ArrayTransform objectOffset(double time)
    {
        return null;
    }
}
