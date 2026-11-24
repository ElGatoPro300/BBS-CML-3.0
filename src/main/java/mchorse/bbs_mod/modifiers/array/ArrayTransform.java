package mchorse.bbs_mod.modifiers.array;

/**
 * A translation, rotation (degrees, applied X then Y then Z) and scale: the step of an Array and the place of
 * each copy. The object offset of the host is one of these too.
 */
public record ArrayTransform(
    double tx, double ty, double tz,
    double rx, double ry, double rz,
    double sx, double sy, double sz
)
{
    public static final ArrayTransform IDENTITY = new ArrayTransform(0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D);
}
