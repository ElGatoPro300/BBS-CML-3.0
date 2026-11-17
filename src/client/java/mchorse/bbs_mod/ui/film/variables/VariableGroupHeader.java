package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * A group of variables: a foldable row in the timeline that lists its tracks. The tracks with no group are not in a group: they
 * sit at the root of the timeline, next to the groups.
 */
final class VariableGroupHeader extends UIKeyframeGroup
{
    static final String PREFIX = "vg:";

    final String name;
    final boolean locked;

    /** @param color RGB, or -1 for the automatic color of the name */
    VariableGroupHeader(String name, IKey title, int color, boolean locked, boolean collapsed)
    {
        super(title);

        this.name = name;
        this.locked = locked;
        this.collapsed = collapsed;
        this.hierarchyGuides = true;
        this.icon = Icons.FOLDER;
        this.color = color >= 0 ? color : Colors.HSVtoRGB(Math.floorMod(name.hashCode() * 137, 360) / 360F, 0.45F, 0.9F).getRGBColor();
    }

    String id()
    {
        return PREFIX + this.name;
    }

}
