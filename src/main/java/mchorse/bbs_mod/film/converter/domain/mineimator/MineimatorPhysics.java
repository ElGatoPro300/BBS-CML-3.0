package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Vector3d;

/**
 * The spring of an object with physics: it goes after the place its keyframes give it. Mine-imator moves it with the clock, and here a
 * second of the project is always a second.
 */
final class MineimatorPhysics
{
    private static final double GRAVITY = 156.8D;
    private static final double STIFFNESS = 100D;
    private static final double DAMPING = 20D;
    private static final double STEP = 1D / 90D;
    private static final int MAX_STEPS = 16;
    /** With more seconds than these in between, it starts again. */
    private static final double MAX_GAP = 0.25D;

    final Vector3d velocity = new Vector3d();

    private final Vector3d position = new Vector3d();
    /** When it was last moved, and since when it does. */
    private double last = Double.NaN;
    private double start;

    /**
     * How far from its place it is, in the axes of the world. It moves once for each time, however many times it is asked.
     *
     * @param anchor where its keyframes put it
     */
    Vector3d update(MineimatorNode node, Vector3d anchor, double seconds)
    {
        double gap = seconds - this.last;

        if (Double.isNaN(gap) || gap < 0D || gap > MAX_GAP)
        {
            this.start = seconds;
        }

        if (this.start == seconds)
        {
            this.position.set(anchor);
            this.velocity.set(0D);
        }
        else if (gap > 0D)
        {
            this.move(node, anchor, gap);
        }

        this.last = seconds;

        return new Vector3d(this.position).sub(anchor);
    }

    private void move(MineimatorNode node, Vector3d anchor, double seconds)
    {
        Vector3d stiffness = node.vector(MineimatorValue.MODIFIER_PHYSICS_STIFFNESS_X).mul(STIFFNESS);
        Vector3d damping = node.vector(MineimatorValue.MODIFIER_PHYSICS_DAMPING_X).mul(DAMPING);
        Vector3d gravity = node.vector(MineimatorValue.MODIFIER_PHYSICS_GRAVITY_X).mul(GRAVITY);
        int steps = Math.min(MAX_STEPS, Math.max(1, (int) Math.ceil(seconds / STEP)));
        double step = seconds / steps;

        for (int i = 0; i < steps; i++)
        {
            Vector3d push = new Vector3d(anchor).sub(this.position).mul(stiffness).sub(new Vector3d(this.velocity).mul(damping)).add(gravity);

            this.velocity.add(push.mul(step));
            this.position.add(new Vector3d(this.velocity).mul(step));
        }
    }
}
