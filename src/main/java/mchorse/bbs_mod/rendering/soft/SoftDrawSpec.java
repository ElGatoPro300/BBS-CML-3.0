package mchorse.bbs_mod.rendering.soft;

/**
 * Immutable description of one deferred soft draw. The draw callback itself is
 * an adapter concern and lives next to the queue, not here.
 *
 * @param key        position in the back-to-front order
 * @param depthWrite whether this entry stamps depth
 * @param depthTest  whether it is tested against the depth buffer (off for zero-thickness flats drawn after the shader pack)
 * @param opaqueDepth whether the depth it is tested against is the opaque one of the shader pack, without the translucent forms and terrain (what is drawn after the pack stays seen behind them)
 * @param alpha      the opacity of what is drawn, which says how faint a pixel can be before a program leaves it out (see {@link SoftOpacityPolicy#cutOf})
 */
public record SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean depthTest, boolean opaqueDepth, float alpha)
{
    public SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean depthTest, boolean opaqueDepth)
    {
        this(key, depthWrite, depthTest, opaqueDepth, 1F);
    }

    public SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean depthTest)
    {
        this(key, depthWrite, depthTest, false);
    }

    public SoftDrawSpec(SoftSortKey key, boolean depthWrite)
    {
        this(key, depthWrite, true, false);
    }

    /** A soft draw of the given alpha: depth follows the policy. */
    public static SoftDrawSpec forAlpha(float alpha, SoftSortKey key)
    {
        return new SoftDrawSpec(key, SoftOpacityPolicy.writesDepth(alpha), true).withAlpha(alpha);
    }

    public SoftDrawSpec withAlpha(float alpha)
    {
        return new SoftDrawSpec(this.key, this.depthWrite, this.depthTest, this.opaqueDepth, alpha);
    }
}
