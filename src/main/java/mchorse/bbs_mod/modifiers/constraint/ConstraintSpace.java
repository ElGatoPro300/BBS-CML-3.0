package mchorse.bbs_mod.modifiers.constraint;

import org.joml.Matrix4f;

/**
 * The two spaces a constraint can read its target and what it is on in.
 *
 * @param world the axes of the scene
 * @param base  what the constrained thing hangs from, which its own numbers are measured from
 * @param seen  where the target is
 * @param local what the target is by itself
 */
public record ConstraintSpace(ConstraintFrame world, ConstraintFrame base, ConstraintPose seen, ConstraintFrame local)
{
    /** @param reading {@code null} when nothing is known but where the target is */
    public static ConstraintSpace of(ConstraintFrame world, ConstraintFrame base, Matrix4f target, ConstraintReading reading)
    {
        ConstraintPose seen = ConstraintPose.of(target);

        if (reading != null)
        {
            seen.turn().mul(ConstraintPose.mirror(reading.front(), seen.size()));
        }

        return new ConstraintSpace(world, base, seen, reading == null || reading.local() == null ? world.toLocal(seen) : reading.local());
    }
}
