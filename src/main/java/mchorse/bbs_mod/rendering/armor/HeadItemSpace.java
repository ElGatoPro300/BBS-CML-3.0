package mchorse.bbs_mod.rendering.armor;

/**
 * Numbers of the vanilla head-slot placement (the head feature of a living
 * entity renderer), which the model form head bone reproduces. Pure Java;
 * the head slot renderer applies them to its matrix stack.
 */
public final class HeadItemSpace
{
    /** Uniform scale of any item worn on the head. */
    public static final float ITEM_SCALE = 0.625F;
    /** Items sit a quarter block above the neck pivot. */
    public static final float ITEM_LIFT = -0.25F;
    /** Uniform scale of a skull worn on the head. */
    public static final float SKULL_SCALE = 1.1875F;
    /** A skull model is centered on its block, so it is moved back by half a block on X and Z. */
    public static final float SKULL_OFFSET = -0.5F;
    /** Yaw the skull renderer receives for an entity head (the bone already faces the entity). */
    public static final float SKULL_YAW = 180F;

    /** Neck pivot to the eye line (3 px minus a quarter px): the spyglass sits at the eye, not above the head. */
    public static final float SPYGLASS_EYE_Y = 2.75F / 16F;
    /** Sideways bias of the spyglass toward the arm that holds it. */
    public static final float SPYGLASS_ARM_BIAS = 2.5F / 16F;
    /** Vertical bias after the item scale. */
    public static final float SPYGLASS_LIFT = -1F / 16F;
    /** The vanilla limits of the look pitch the spyglass follows, in degrees. */
    public static final float SPYGLASS_PITCH_MIN = -30F;
    public static final float SPYGLASS_PITCH_MAX = 90F;

    private HeadItemSpace()
    {}

    public static float clampSpyglassPitch(float pitch)
    {
        return Math.max(SPYGLASS_PITCH_MIN, Math.min(SPYGLASS_PITCH_MAX, pitch));
    }
}
