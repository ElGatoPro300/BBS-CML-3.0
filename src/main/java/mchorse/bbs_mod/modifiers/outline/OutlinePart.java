package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.Set;

/**
 * One style of an outline and what it draws: either only some limbs ({@code only}), or the whole form except some limbs
 * ({@code except}, {@code null} for none) and the vanilla layers drawn inside it (armor, held items, mobs), which have no
 * limbs and can only be outlined together with the form. Zero-UI.
 *
 * @param covers whether this is the style that covers the form
 * @param reach  the render layers the modifier outlines: which elements (the body, the shells of an outline) are in its silhouette
 * @param output the render layers its contour belongs to: the effects that reach them (an alpha) act on the contour
 * @param source the modifier that made a Form-scope part ({@code null} for the others): a body part that the same modifier reaches shares its contour with the owner (see ModelOutlineRenderer)
 */
public record OutlinePart(OutlineStyle style, Set<String> only, Set<String> except, boolean covers, RenderLayerReach reach, RenderLayerSet output, String source)
{
    public OutlinePart(OutlineStyle style, Set<String> only, Set<String> except, boolean covers, RenderLayerReach reach, RenderLayerSet output)
    {
        this(style, only, except, covers, reach, output, null);
    }

    public OutlinePart(OutlineStyle style, Set<String> only, Set<String> except, boolean covers)
    {
        this(style, only, except, covers, RenderLayerReach.DEFAULT, RenderLayerSet.BASE);
    }

    /** @return whether the limb belongs to this part */
    public boolean reaches(String limb)
    {
        return this.only != null ? this.only.contains(limb) : this.except == null || !this.except.contains(limb);
    }
}
