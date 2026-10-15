package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;

/**
 * Auto-fold Masks / Limbs / Bindings companion subgroups when the parent
 * inspector scope button changes. Overwrites prior fold state by design.
 *
 * <p>Matrix: Form → Masks↑ Limbs↓ Bindings↓ · Limb → Masks↑ Limbs↑ Bindings↓ ·
 * Replay → Masks↓ Limbs↓ Bindings↑.</p>
 */
public final class ModifierCompanionFoldPolicy
{
    private ModifierCompanionFoldPolicy()
    {
    }

    /**
     * Persist fold keys for {@code instanceId} from {@code scope}. No-op when
     * layout or id is missing. Does not rebuild sheets — caller relies on the
     * scope fingerprint change (or an explicit sync).
     */
    public static void applyForScope(String instanceId, ModifierScope scope)
    {
        if (instanceId == null || instanceId.isEmpty() || scope == null)
        {
            return;
        }

        ValueEditorLayout layout = BBSSettings.editorLayoutSettings;

        if (layout == null)
        {
            return;
        }

        layout.setModifierTrackFolded(
            ModifiersConstants.modifierSubgroupFoldKey(instanceId, ModifiersConstants.TRACK_FOLD_MASKS),
            defaultCollapsed(ModifierCompanionTrackGroup.Kind.MASKS, scope)
        );
        layout.setModifierTrackFolded(
            ModifiersConstants.modifierSubgroupFoldKey(instanceId, ModifiersConstants.TRACK_FOLD_LIMBS),
            defaultCollapsed(ModifierCompanionTrackGroup.Kind.LIMBS, scope)
        );
        layout.setModifierTrackFolded(
            ModifiersConstants.modifierSubgroupFoldKey(instanceId, ModifiersConstants.TRACK_FOLD_BINDINGS),
            defaultCollapsed(ModifierCompanionTrackGroup.Kind.BINDINGS, scope)
        );
    }

    /**
     * Default collapsed flag when no fold key is stored yet (matches
     * {@link #applyForScope} matrix).
     */
    public static boolean defaultCollapsed(ModifierCompanionTrackGroup.Kind kind, ModifierScope scope)
    {
        if (kind == null || scope == null)
        {
            return true;
        }

        if (kind == ModifierCompanionTrackGroup.Kind.MASKS)
        {
            return scope == ModifierScope.REPLAY;
        }

        if (kind == ModifierCompanionTrackGroup.Kind.LIMBS)
        {
            return scope != ModifierScope.LIMB;
        }

        if (kind == ModifierCompanionTrackGroup.Kind.BINDINGS)
        {
            return scope != ModifierScope.REPLAY;
        }

        return true;
    }
}
