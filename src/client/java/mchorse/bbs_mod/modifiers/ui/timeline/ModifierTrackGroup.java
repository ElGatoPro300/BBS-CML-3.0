package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Expanded modifier header row backed by the package channel ({@code enabled}).
 * Children are dope-track param sheets ({@code amount}, {@code speed}, …) and,
 * when enabled in settings, optional Masks / Limbs companion subgroups.
 */
public class ModifierTrackGroup extends UIKeyframeGroup
{
    public final String instanceId;
    public final Icon ownershipIcon;

    public ModifierTrackGroup(String instanceId, IKey title, int color, Icon ownershipIcon)
    {
        super(title);

        this.instanceId = instanceId;
        this.color = color;
        /* Default expanded; sheet builder may override from persisted fold state. */
        this.collapsed = false;
        this.ownershipIcon = ownershipIcon;
    }
}
