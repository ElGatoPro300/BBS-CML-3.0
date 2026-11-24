package mchorse.bbs_mod.modifiers.color.mask;

import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * One mask in the list of masks of an effect: a volume, how it combines with the masks before it, whether its weight is
 * inverted and how much it counts.
 *
 * @param strength 0 to 1, multiplies the weight (after the inversion)
 * @param texture  the image of a {@link ColorMaskShape#TEXTURE} volume; {@code null} for the other shapes
 * @param particleMode how a particle form reads the mask (the other forms ignore it)
 * @param limbs the limbs ({@code limb/<bone>}) where the mask has weight; empty means the whole form. Elsewhere it counts for nothing
 *              ({@link #silenced()}), which for the first mask of an effect leaves the effect off there
 */
public record ColorMaskLayer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength, Link texture, ColorMaskParticleMode particleMode, List<String> limbs)
{
    public ColorMaskLayer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength, Link texture, ColorMaskParticleMode particleMode)
    {
        this(volume, op, invert, strength, texture, particleMode, List.of());
    }

    public ColorMaskLayer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength)
    {
        this(volume, op, invert, strength, null, ColorMaskParticleMode.CENTRE);
    }

    public ColorMaskLayer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength, Link texture)
    {
        this(volume, op, invert, strength, texture, ColorMaskParticleMode.CENTRE);
    }

    public ColorMaskLayer
    {
        volume = volume == null ? ColorMaskVolume.WHOLE_FORM : volume;
        op = op == null ? ColorMaskOp.UNION : op;
        strength = Float.isFinite(strength) ? Math.max(0F, Math.min(1F, strength)) : 1F;
        particleMode = particleMode == null ? ColorMaskParticleMode.CENTRE : particleMode;
        limbs = limbs == null ? List.of() : List.copyOf(limbs);
    }

    /** Whether the mask has weight on a limb ({@code null}: the part of the form no limb names). */
    public boolean reaches(String limb)
    {
        return this.limbs.isEmpty() || (limb != null && this.limbs.contains(limb));
    }

    /** The same mask with no strength: it weighs 0 wherever it is read, whatever its shape or inversion. */
    public ColorMaskLayer silenced()
    {
        return new ColorMaskLayer(this.volume, this.op, this.invert, 0F, this.texture, this.particleMode, this.limbs);
    }

    /**
     * Whether the layer can have any weight inside a region (conservative: true when unsure). An inverted layer is
     * weighted outside its volume, so it only drops out with no strength.
     */
    public boolean canCover(ColorBounds bounds, ColorBounds region, double margin)
    {
        return this.strength > 0F && (this.invert || this.volume.mayMeet(bounds, region, margin));
    }

    /** Whether the layer samples an image, which the volume alone cannot weight. */
    public boolean usesTexture()
    {
        return this.volume.shape() == ColorMaskShape.TEXTURE && this.texture != null;
    }

    public float weight(double x, double y, double z, ColorBounds bounds)
    {
        float weight = this.volume.weight(x, y, z, bounds);

        return (this.invert ? 1F - weight : weight) * this.strength;
    }

    /** The same, with the image of a Texture volume known (see {@link ColorMaskVolume#weight(double, double, double, ColorBounds, ColorMaskVolume.TextureWeight)}). */
    public float weight(double x, double y, double z, ColorBounds bounds, ColorMaskVolume.TextureWeight image)
    {
        float weight = this.volume.weight(x, y, z, bounds, image);

        return (this.invert ? 1F - weight : weight) * this.strength;
    }
}
