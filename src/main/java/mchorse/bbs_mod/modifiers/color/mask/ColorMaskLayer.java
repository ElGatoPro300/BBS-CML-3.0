package mchorse.bbs_mod.modifiers.color.mask;

/**
 * One mask in the list of masks of an effect: a volume, how it combines with the masks before it, whether its weight is
 * inverted and how much it counts.
 *
 * @param strength 0 to 1, multiplies the weight (after the inversion)
 */
public record ColorMaskLayer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength)
{
    public ColorMaskLayer
    {
        volume = volume == null ? ColorMaskVolume.WHOLE_FORM : volume;
        op = op == null ? ColorMaskOp.UNION : op;
        strength = Float.isFinite(strength) ? Math.max(0F, Math.min(1F, strength)) : 1F;
    }

    /**
     * Whether the layer can have any weight inside a region (conservative: true when unsure). An inverted layer is
     * weighted outside its volume, so it only drops out with no strength.
     */
    public boolean canCover(ColorBounds bounds, ColorBounds region, double margin)
    {
        return this.strength > 0F && (this.invert || this.volume.mayMeet(bounds, region, margin));
    }

    public float weight(double x, double y, double z, ColorBounds bounds)
    {
        float weight = this.volume.weight(x, y, z, bounds);

        return (this.invert ? 1F - weight : weight) * this.strength;
    }
}
