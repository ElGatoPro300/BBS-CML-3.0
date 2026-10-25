package mchorse.bbs_mod.rendering.soft;

/**
 * Immutable description of one deferred soft draw. The draw callback itself is
 * an adapter concern and lives next to the queue, not here.
 *
 * @param key        position in the back-to-front order
 * @param depthWrite whether this entry stamps depth
 * @param depthTest  whether it is tested against the depth buffer (off for zero-thickness flats drawn after the shader pack)
 */
public record SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean depthTest)
{
    public SoftDrawSpec(SoftSortKey key, boolean depthWrite)
    {
        this(key, depthWrite, true);
    }

    /** A soft draw of the given alpha: depth follows the policy. */
    public static SoftDrawSpec forAlpha(float alpha, SoftSortKey key)
    {
        return new SoftDrawSpec(key, SoftOpacityPolicy.writesDepth(alpha), true);
    }
}
