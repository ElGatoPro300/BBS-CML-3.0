package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;

/**
 * Collapsible header of the modifiers stored in one nested body-part form; its
 * children are that form's modifier groups.
 */
public class ModifierRegionGroup extends UIKeyframeGroup
{
    public final String prefix;

    public ModifierRegionGroup(String prefix, IKey title, int color)
    {
        super(title);

        this.prefix = prefix;
        this.color = color;
        this.collapsed = false;
        this.hierarchyGuides = true;
    }

    public String foldKey()
    {
        return ModifiersConstants.modifierRegionFoldKey(this.prefix);
    }
}
