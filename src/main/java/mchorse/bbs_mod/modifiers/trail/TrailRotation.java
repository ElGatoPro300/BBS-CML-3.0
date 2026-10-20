package mchorse.bbs_mod.modifiers.trail;

/**
 * Rotation of a copy (degrees, applied X then Y then Z) around a pivot point of
 * the form, next to the translation and scale of {@link TrailInstance}.
 */
public record TrailRotation(double x, double y, double z, double pivotX, double pivotY, double pivotZ)
{
    public static final TrailRotation NONE = new TrailRotation(0D, 0D, 0D, 0D, 0D, 0D);

    public boolean isRotated()
    {
        return this.x != 0D || this.y != 0D || this.z != 0D;
    }

    public boolean hasPivot()
    {
        return this.pivotX != 0D || this.pivotY != 0D || this.pivotZ != 0D;
    }
}
