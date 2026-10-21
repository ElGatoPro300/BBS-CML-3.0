package mchorse.bbs_mod.modifiers.outline;

import java.util.Set;

/**
 * One style of an outline and what it draws: either only some limbs ({@code only}), or the whole form except some limbs
 * ({@code except}, {@code null} for none) and the vanilla layers drawn inside it (armor, held items, mobs), which have no
 * limbs and can only be outlined together with the form. Zero-UI.
 *
 * @param covers whether this is the style that covers the form
 */
public record OutlinePart(OutlineStyle style, Set<String> only, Set<String> except, boolean covers)
{
    /** @return whether the limb belongs to this part */
    public boolean reaches(String limb)
    {
        return this.only != null ? this.only.contains(limb) : this.except == null || !this.except.contains(limb);
    }
}
