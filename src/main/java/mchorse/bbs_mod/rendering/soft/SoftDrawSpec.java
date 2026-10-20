package mchorse.bbs_mod.rendering.soft;

/**
 * Immutable description of one deferred soft draw. The draw callback itself is
 * an adapter concern and lives next to the queue, not here.
 *
 * @param key         position in the back-to-front order
 * @param depthWrite  whether this entry stamps depth
 * @param afterFluids whether it waits until after water, lava and portals
 * @param depthTest   whether it is tested against the depth buffer (off for zero-thickness flats drawn after the shader pack)
 */
public record SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean afterFluids, boolean depthTest)
{
    public SoftDrawSpec(SoftSortKey key, boolean depthWrite, boolean afterFluids)
    {
        this(key, depthWrite, afterFluids, true);
    }

    /** A soft draw of the given alpha: depth and fluid timing follow the policy. */
    public static SoftDrawSpec forAlpha(float alpha, SoftSortKey key)
    {
        return new SoftDrawSpec(key, SoftOpacityPolicy.writesDepth(alpha), SoftOpacityPolicy.flushesAfterFluids(alpha), true);
    }
}
