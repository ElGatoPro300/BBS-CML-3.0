package mchorse.bbs_mod.modifiers.glint;

/**
 * The base scale of the glint pattern, which vanilla picks by what is drawn: the item layers (items, blocks) use 8 and
 * the entity layers (entities, armor) 0.16. The {@code scale} of a modifier multiplies it. Zero-UI.
 */
public enum GlintFamily
{
    ITEM(8F),
    ENTITY(0.16F);

    public final float baseScale;

    GlintFamily(float baseScale)
    {
        this.baseScale = baseScale;
    }

    /** @return the scale of the texture matrix for a modifier scale */
    public float scale(float multiplier)
    {
        return this.baseScale * multiplier;
    }
}
