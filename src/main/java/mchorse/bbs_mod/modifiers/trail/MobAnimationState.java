package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;

/**
 * What decides how a vanilla mob looks at one moment, apart from where it is: the walk cycle (position and speed of the
 * limb animator), the swing of the arm, its age (idle animations), where the head looks, and whether it sneaks or has
 * another pose. A Trail copy of a mob form shows the state of the time it represents, so the copies do not all move
 * like the live mob does. Pure Java: the adapter reads and writes the entity.
 *
 * <p>The values are the ones the mob showed in that frame, with the partial tick of the frame already applied (the
 * limb position and speed, the swing, the head and the age are interpolated between two ticks when drawn). The copy is
 * drawn with a partial tick of its own, so the adapter writes the entity so that this delta cancels out instead of
 * applying a second one on top.</p>
 *
 * @param age  the age in ticks, fraction included
 * @param pose the ordinal of the entity pose
 */
public record MobAnimationState(
    float limbPos,
    float limbSpeed,
    float handSwing,
    float age,
    float headYaw,
    float pitch,
    boolean sneaking,
    int pose,
    EntityAngleOffsets offsets
)
{
    /**
     * The same state for a draw whose angles have other Replay offsets: the head yaw is relative to the body, so it turns with the head
     * yaw offset and against the body yaw one, and the pitch follows its own.
     */
    public MobAnimationState withOffsets(EntityAngleOffsets other)
    {
        EntityAngleOffsets delta = other.minus(this.offsets);

        return new MobAnimationState(
            this.limbPos, this.limbSpeed, this.handSwing, this.age, this.headYaw + delta.headYaw() - delta.bodyYaw(), this.pitch + delta.pitch(), this.sneaking, this.pose, other
        );
    }

    /** The same state with its animations at another age, as the clock of a replay with its own speed has them. */
    public MobAnimationState withAge(float other)
    {
        return new MobAnimationState(
            this.limbPos, this.limbSpeed, this.handSwing, other, this.headYaw, this.pitch, this.sneaking, this.pose, this.offsets
        );
    }

    /** The whole ticks of the age: what the entity holds. */
    public int wholeAge()
    {
        return (int) Math.floor(this.age);
    }

    /** The partial tick the copy is drawn with: with the whole age it makes the age of the state. */
    public float delta()
    {
        return this.age - (float) Math.floor(this.age);
    }

    /** Interpolation between two states; what cannot be interpolated (the pose, sneaking) comes from the nearer one. */
    public static MobAnimationState blend(MobAnimationState a, MobAnimationState b, double t)
    {
        if (t <= 0D)
        {
            return a;
        }

        if (t >= 1D)
        {
            return b;
        }

        float x = (float) t;
        MobAnimationState nearer = t < 0.5D ? a : b;

        return new MobAnimationState(
            lerp(a.limbPos, b.limbPos, x),
            lerp(a.limbSpeed, b.limbSpeed, x),
            swing(a.handSwing, b.handSwing, x, nearer.handSwing),
            lerp(a.age, b.age, x),
            lerpAngle(a.headYaw, b.headYaw, x),
            lerp(a.pitch, b.pitch, x),
            nearer.sneaking,
            nearer.pose,
            EntityAngleOffsets.lerp(a.offsets, b.offsets, x)
        );
    }

    private static float lerp(float a, float b, float t)
    {
        return a + (b - a) * t;
    }

    /** The shortest way round, so a head that turns past 180 degrees does not spin back. */
    private static float lerpAngle(float a, float b, float t)
    {
        float difference = ((b - a + 180F) % 360F + 360F) % 360F - 180F;

        return a + difference * t;
    }

    /** The progress of a swing runs from 0 to 1 and starts over: a jump back is not interpolated. */
    private static float swing(float a, float b, float t, float nearer)
    {
        return Math.abs(b - a) > 0.5F ? nearer : lerp(a, b, t);
    }
}
