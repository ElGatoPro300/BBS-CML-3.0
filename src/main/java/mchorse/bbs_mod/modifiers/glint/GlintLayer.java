package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;

import java.util.Set;

/**
 * One glint modifier's contribution to a form for a frame: its style and what it reaches.
 *
 * @param whole        whether it reaches the whole form (its limbs are then ignored)
 * @param limbs        the limbs reached otherwise, as {@code limb/<bone>}
 * @param geometryOnly whether a whole-form layer skips the limbs that have no geometry (the ones that only place items,
 *                     armor and the like), so it does not double the glint of what they carry
 * @param reach        the render layers it is included in and excludes (the default when nobody touched them)
 */
public record GlintLayer(GlintStyle style, boolean whole, Set<String> limbs, boolean geometryOnly, RenderLayerReach reach)
{
    public GlintLayer
    {
        limbs = Set.copyOf(limbs);
    }

    /**
     * @param limb        a limb target of the form
     * @param hasGeometry whether that limb has cubes or meshes of its own
     */
    public boolean reaches(String limb, boolean hasGeometry)
    {
        if (this.whole)
        {
            return hasGeometry || !this.geometryOnly;
        }

        return this.limbs.contains(limb);
    }
}
