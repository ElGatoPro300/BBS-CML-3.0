package mchorse.bbs_mod.cubic.animation;

/**
 * Arm angles of the vanilla third-person item-use poses, for procedural models.
 * Pure Java: the adapter reads the entity and hands plain values in. Angles are
 * in degrees, positive X is the arm going forward.
 */
public final class ItemUsePoses
{
    private ItemUsePoses()
    {}

    /** The arms of a model, in whatever unit and type the model keeps them. */
    public interface ArmRotations
    {
        /** Sets X and Y and adds Z: the roll of the walk idle stays. */
        void set(float xDeg, float yDeg, float zDeg);

        /** Replaces all three angles. */
        void lock(float xDeg, float yDeg, float zDeg);
    }

    public enum Kind
    {
        BOW, CROSSBOW_CHARGE, CROSSBOW_HOLD, SPEAR, SPYGLASS, HORN, BRUSH, CONSUME
    }

    /**
     * @param rightHand whether the item is in the right hand
     * @param pitchDeg  look pitch
     * @param yawDeg    head yaw relative to the body
     * @param age       entity age in ticks plus the transition (drives the idle sway)
     * @param pull      crossbow charge progress, 0 to 1
     * @param elapsed   ticks the item has been in use plus the transition (brush stroke, chewing)
     * @param sneaking  whether the entity sneaks (spyglass)
     */
    public static void apply(Kind kind, ArmRotations left, ArmRotations right, boolean rightHand, float pitchDeg, float yawDeg, float age, float pull, float elapsed, boolean sneaking)
    {
        ArmRotations active = rightHand ? right : left;

        switch (kind)
        {
            case BOW -> bow(left, right, rightHand, pitchDeg, yawDeg, age);
            case CROSSBOW_HOLD -> crossbowHold(left, right, rightHand, pitchDeg, yawDeg);
            case CROSSBOW_CHARGE -> crossbowCharge(left, right, rightHand, pull);
            case SPEAR -> active.set(180F + idlePitch(rightHand, age), 0F, 0F);
            case SPYGLASS -> spyglass(active, rightHand, pitchDeg, yawDeg, sneaking);
            case HORN -> horn(active, rightHand, pitchDeg, yawDeg);
            case BRUSH -> brush(active, rightHand, elapsed);
            case CONSUME -> consume(active, rightHand, elapsed);
        }
    }

    private static void bow(ArmRotations left, ArmRotations right, boolean rightHand, float pitchDeg, float yawDeg, float age)
    {
        float pitch = 90F - pitchDeg;
        float pull = rightHand ? 22.918F : 0F;
        float other = rightHand ? 0F : 22.918F;

        /* The vanilla arm swing runs after the bow pose on both arms: pitch and roll. */
        right.set(pitch + idlePitch(true, age), 5.73F - yawDeg + other, 0F);
        left.set(pitch + idlePitch(false, age), -5.73F - yawDeg - pull, 0F);
    }

    private static void crossbowHold(ArmRotations left, ArmRotations right, boolean rightHand, float pitchDeg, float yawDeg)
    {
        float holdingYaw = (rightHand ? 17.189F : -17.189F) - yawDeg;
        float otherYaw = (rightHand ? -34.377F : 34.377F) - yawDeg;
        float holdingPitch = 90F - pitchDeg - 5.73F;
        float otherPitch = 85.944F - pitchDeg;

        (rightHand ? right : left).set(holdingPitch, holdingYaw, 0F);
        (rightHand ? left : right).set(otherPitch, otherYaw, 0F);
    }

    private static void crossbowCharge(ArmRotations left, ArmRotations right, boolean rightHand, float pull)
    {
        float holdingPitch = 55.62F;
        float holdingYaw = rightHand ? 45.837F : -45.837F;
        float pullingYaw = lerp(pull, 22.918F, 48.701F) * (rightHand ? -1F : 1F);
        float pullingPitch = lerp(pull, holdingPitch, 90F);

        (rightHand ? right : left).set(holdingPitch, holdingYaw, 0F);
        (rightHand ? left : right).set(pullingPitch, pullingYaw, 0F);
    }

    /**
     * Vanilla: arm pitch = clamp(head pitch - 110 degrees - 15 when sneaking, -137.5, 189), yaw = head yaw
     * offset by 15. The model arm X runs opposite to the vanilla pitch, and the spyglass pose skips the
     * swing, so the arm is locked with no idle.
     */
    private static void spyglass(ArmRotations arm, boolean rightHand, float pitchDeg, float yawDeg, boolean sneaking)
    {
        float vanillaPitch = Math.max(-137.5F, Math.min(189F, pitchDeg - 110F - (sneaking ? 15F : 0F)));

        arm.lock(-vanillaPitch, (rightHand ? 15F : -15F) - yawDeg, 0F);
    }

    private static void horn(ArmRotations arm, boolean rightHand, float pitchDeg, float yawDeg)
    {
        float pitch = 85F - Math.max(-68.75F, Math.min(68.75F, pitchDeg));

        arm.set(pitch, (rightHand ? 30F : -30F) - yawDeg, 0F);
    }

    private static void brush(ArmRotations arm, boolean rightHand, float elapsed)
    {
        float stroke = (float) Math.sin(elapsed * 1.2F) * 22F;

        arm.set(36F + stroke, rightHand ? 10F : -10F, rightHand ? 25F : -25F);
    }

    /** Eating and drinking: the holding arm goes up to the mouth and bobs. */
    private static void consume(ArmRotations arm, boolean rightHand, float elapsed)
    {
        float chew = (float) Math.sin(elapsed * 1.8F) * 8F;

        arm.set(72F + chew, rightHand ? 22F : -22F, rightHand ? 40F : -40F);
    }

    private static float idlePitch(boolean rightHand, float age)
    {
        float sigma = rightHand ? 1F : -1F;

        return (float) Math.toDegrees(sigma * Math.sin(-age * 0.067F) * 0.05F);
    }

    private static float lerp(float t, float a, float b)
    {
        return a + (b - a) * t;
    }
}
