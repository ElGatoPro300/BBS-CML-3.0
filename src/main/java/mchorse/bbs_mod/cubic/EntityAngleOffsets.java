package mchorse.bbs_mod.cubic;

/**
 * What the modifiers of a film (the Replay Shake and its rules) add to the angles of the entity in one draw, in degrees: the body
 * yaw (turns the whole model), the head yaw and the pitch (turn the head of a model that follows them). A baked pose remembers the
 * ones of the draw it comes from; a Trail copy corrects its head by the difference to its own.
 */
public record EntityAngleOffsets(float bodyYaw, float headYaw, float pitch)
{
    public static final EntityAngleOffsets NONE = new EntityAngleOffsets(0F, 0F, 0F);

    /** What this copy has more than {@code baked} had. */
    public EntityAngleOffsets minus(EntityAngleOffsets baked)
    {
        return new EntityAngleOffsets(this.bodyYaw - baked.bodyYaw, this.headYaw - baked.headYaw, this.pitch - baked.pitch);
    }

    public boolean isNone()
    {
        return this.bodyYaw == 0F && this.headYaw == 0F && this.pitch == 0F;
    }

    public static EntityAngleOffsets lerp(EntityAngleOffsets a, EntityAngleOffsets b, float t)
    {
        return new EntityAngleOffsets(
            a.bodyYaw + (b.bodyYaw - a.bodyYaw) * t,
            a.headYaw + (b.headYaw - a.headYaw) * t,
            a.pitch + (b.pitch - a.pitch) * t
        );
    }
}
