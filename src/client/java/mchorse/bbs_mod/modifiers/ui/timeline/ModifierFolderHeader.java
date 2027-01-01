package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.ui.ModifierFolderNames;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * A folder of the modifiers timeline: a foldable row that holds the modifier groups of its members, in the film (the root) or in one
 * nested body-part region ({@code prefix}). Its name is the one the author typed, so it is shown as given.
 */
public final class ModifierFolderHeader extends UIKeyframeGroup
{
    public final String name;
    public final String prefix;
    public final boolean locked;
    public final boolean muted;

    /** @param color RGB, or -1 for the automatic colour of the name */
    public ModifierFolderHeader(String name, String prefix, int color, boolean locked, boolean muted, boolean collapsed)
    {
        super(IKey.constant(ModifierFolderNames.getLabel(name)));

        this.name = name;
        this.prefix = prefix;
        this.locked = locked;
        this.muted = muted;
        this.collapsed = collapsed;
        this.hierarchyGuides = true;
        this.color = colorOf(name, color);
        this.icon = Icons.FOLDER;
    }

    /** The colour a folder is shown with: the one it has, or the automatic one of its name. */
    public static int colorOf(String name, int color)
    {
        return color >= 0 ? color : Colors.HSVtoRGB(Math.floorMod(name.hashCode() * 137, 360) / 360F, 0.45F, 0.9F).getRGBColor();
    }

    public String foldKey()
    {
        return ModifiersConstants.modifierFolderFoldKey(this.prefix, this.name);
    }
}
