package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;

/**
 * Collapsible companion bucket under an expanded {@link ModifierTrackGroup}
 * (Masks or Limbs). No drag handle / multi-track badge — only title + fold arrow.
 */
public class ModifierCompanionTrackGroup extends UIKeyframeGroup
{
    public enum Kind
    {
        MASKS(ModifiersConstants.TRACK_FOLD_MASKS),
        LIMBS(ModifiersConstants.TRACK_FOLD_LIMBS),
        BINDINGS(ModifiersConstants.TRACK_FOLD_BINDINGS);

        public final String foldSuffix;

        Kind(String foldSuffix)
        {
            this.foldSuffix = foldSuffix;
        }
    }

    public final String instanceId;
    public final Kind kind;

    public ModifierCompanionTrackGroup(String instanceId, Kind kind, IKey title, int color)
    {
        super(title);

        this.instanceId = instanceId;
        this.kind = kind;
        this.color = color;
        this.collapsed = true;
    }

    public String foldKey()
    {
        return ModifiersConstants.modifierSubgroupFoldKey(this.instanceId, this.kind.foldSuffix);
    }
}
