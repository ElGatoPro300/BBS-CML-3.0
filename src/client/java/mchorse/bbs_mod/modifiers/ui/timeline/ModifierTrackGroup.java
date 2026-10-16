package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Multi-track modifier header. Folded: package row uses compact (first dope)
 * UI. Unfolded: {@code enabled} package + dope / companion children.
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
        /* Default collapsed (compact package UI); sheet builder may override. */
        this.collapsed = true;
        this.ownershipIcon = ownershipIcon;
    }
}
