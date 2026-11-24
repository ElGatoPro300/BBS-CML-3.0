package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.values.ValueActionsOverlay;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The track of an Action Overlay in the timeline, under the group of the modifier: one sheet whose keys hold, per action slot, the
 * fields that are overridden. Its neutral value is a new key with no slot (every action is {@code <none>}), and its parent is the
 * {@code actions} property of the owner form so the key editor knows which model the slots are about.
 */
final class ModifierActionsTrackSheet
{
    private ModifierActionsTrackSheet()
    {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void append(ModifierTrackGroup group, Modifier modifier, ModifierKeyframeMaps maps, int color, Form root)
    {
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String path = OverlayActionsTrack.pathOf(instanceId, bank);
        KeyframeChannel channel = maps.getOrCreate(path, KeyframeFactories.ACTIONS_OVERLAY);
        BaseValue actions = root == null ? null : root.get("actions");
        ValueActionsOverlay property = null;

        if (actions != null)
        {
            property = new ValueActionsOverlay(path, new ActionsOverlay());
            property.setParent(actions);
        }

        group.add(new UIKeyframeSheet(path, UIKeys.FORMS_EDITORS_MODEL_ACTIONS, color, false, channel, property));
    }
}
