package mchorse.bbs_mod.modifiers.trail;

/**
 * Translation of a copy in the local frame of the form (blocks): it turns with the form, unlike the translation of
 * {@link TrailInstance}, which is in the world. It is applied before the rotation and the scale of the copy.
 */
public record TrailLocalOffset(double x, double y, double z)
{
    public static final TrailLocalOffset NONE = new TrailLocalOffset(0D, 0D, 0D);

    public boolean isMoved()
    {
        return this.x != 0D || this.y != 0D || this.z != 0D;
    }

    public TrailLocalOffset plus(TrailLocalOffset other)
    {
        return new TrailLocalOffset(this.x + other.x, this.y + other.y, this.z + other.z);
    }
}
