package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;

/**
 * Expanded modifier header row (no channel). Children are per-param sheets.
 */
public class ModifierTrackGroup extends UIKeyframeGroup
{
    public final String instanceId;

    public ModifierTrackGroup(String instanceId, IKey title, int color)
    {
        super(title);

        this.instanceId = instanceId;
        this.color = color;
        this.collapsed = false;
    }
}
