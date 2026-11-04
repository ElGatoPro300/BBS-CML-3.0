package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * A group of variables: a foldable row in the timeline that lists its tracks. The default group (an empty name) holds the tracks
 * with no group; the author can rename it and give it a color like any other.
 */
final class VariableGroupHeader extends UIKeyframeGroup
{
    static final String PREFIX = "vg:";

    final String name;

    /** @param color RGB, or -1 for the automatic color of the name */
    VariableGroupHeader(String name, IKey title, int color, boolean collapsed)
    {
        super(title);

        this.name = name;
        this.collapsed = collapsed;
        this.color = color >= 0 ? color : Colors.HSVtoRGB(Math.floorMod(name.hashCode() * 137, 360) / 360F, 0.45F, 0.9F).getRGBColor();
    }

    String id()
    {
        return PREFIX + this.name;
    }

    boolean isDefault()
    {
        return this.name.isEmpty();
    }
}
