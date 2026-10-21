package mchorse.bbs_mod.modifiers.trail;

/**
 * What decides how a vanilla mob looks at one moment, apart from where it is: the walk cycle (position and speed of the
 * limb animator), the swing of the arm, its age (idle animations), where the head looks, and whether it sneaks or has
 * another pose. A Trail copy of a mob form shows the state of the time it represents, so the copies do not all move
 * like the live mob does. Pure Java: the adapter reads and writes the entity.
 *
 * @param pose the ordinal of the entity pose
 */
public record MobAnimationState(
    float limbPos,
    float limbSpeed,
    float limbPrevSpeed,
    float handSwing,
    float lastHandSwing,
    float age,
    float headYaw,
    float prevHeadYaw,
    float pitch,
    float prevPitch,
    boolean sneaking,
    int pose
)
{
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
            lerp(a.limbPrevSpeed, b.limbPrevSpeed, x),
            swing(a.handSwing, b.handSwing, x, nearer.handSwing),
            swing(a.lastHandSwing, b.lastHandSwing, x, nearer.lastHandSwing),
            lerp(a.age, b.age, x),
            lerpAngle(a.headYaw, b.headYaw, x),
            lerpAngle(a.prevHeadYaw, b.prevHeadYaw, x),
            lerp(a.pitch, b.pitch, x),
            lerp(a.prevPitch, b.prevPitch, x),
            nearer.sneaking,
            nearer.pose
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
