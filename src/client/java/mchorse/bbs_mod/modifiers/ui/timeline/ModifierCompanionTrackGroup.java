package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;

/**
 * Collapsible subgroup under an expanded {@link ModifierTrackGroup}
 * (Masks / Limbs / Bindings companions, or always-visible Phase).
 * No drag handle / multi-track badge — only title + fold arrow.
 */
public class ModifierCompanionTrackGroup extends UIKeyframeGroup
{
    public enum Kind
    {
        MASKS(ModifiersConstants.TRACK_FOLD_MASKS),
        LIMBS(ModifiersConstants.TRACK_FOLD_LIMBS),
        BINDINGS(ModifiersConstants.TRACK_FOLD_BINDINGS),
        /** Per-target tracks of one param (fold suffix = the param id) — not gated by show-companion-tracks. */
        PER_TARGET("");

        public final String foldSuffix;

        Kind(String foldSuffix)
        {
            this.foldSuffix = foldSuffix;
        }
    }

    public final String instanceId;
    public final Kind kind;
    private final String foldSuffix;

    public ModifierCompanionTrackGroup(String instanceId, Kind kind, IKey title, int color)
    {
        this(instanceId, kind, kind.foldSuffix, title, color);
    }

    /** Per-target subgroup of {@code param}; {@code phase} keeps its historical fold key. */
    public static ModifierCompanionTrackGroup perTarget(String instanceId, String param, IKey title, int color)
    {
        return new ModifierCompanionTrackGroup(instanceId, Kind.PER_TARGET, param, title, color);
    }

    private ModifierCompanionTrackGroup(String instanceId, Kind kind, String foldSuffix, IKey title, int color)
    {
        super(title);

        this.instanceId = instanceId;
        this.kind = kind;
        this.foldSuffix = foldSuffix;
        this.color = color;
        this.collapsed = true;
    }

    public String foldKey()
    {
        return ModifiersConstants.modifierSubgroupFoldKey(this.instanceId, this.foldSuffix);
    }
}
