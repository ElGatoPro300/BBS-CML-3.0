package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Builds dope-sheet rows for modifier <em>instances</em> (compact package).
 * Channel storage still uses per-param paths (amount today); expand/collapse
 * to nested param tracks is a later polish step.
 */
public final class ModifierKeyframeSheetBuilder
{
    private ModifierKeyframeSheetBuilder()
    {
    }

    @SuppressWarnings("unchecked")
    public static List<UIKeyframeSheet> buildSheets(ModifierStack stack, ModifierKeyframeMaps maps)
    {
        if (stack == null || maps == null || stack.size() == 0)
        {
            return Collections.emptyList();
        }

        List<UIKeyframeSheet> sheets = new ArrayList<>();

        for (Modifier modifier : stack.getAllTyped())
        {
            if (modifier instanceof ShakeModifier shake)
            {
                /* Compact package: title is the modifier type; amount channel backs keys until expand. */
                String path = ModifierKeyframePaths.path(shake.instanceId.get(), "amount");
                KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(path, KeyframeFactories.FLOAT);
                IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(shake.getType());

                IKey title = descriptor != null ? descriptor.getDisplayName() : IKey.constant(shake.getType().toString());
                int color = descriptor != null ? descriptor.getMenuAccentColor() : ShakeModifierClientDescriptor.MENU_COLOR;

                UIKeyframeSheet sheet = new UIKeyframeSheet(path, title, color, false, channel, shake.amount);

                if (descriptor != null && descriptor.getIcon() != null)
                {
                    sheet.icon(descriptor.getIcon());
                }

                sheets.add(sheet);
            }
        }

        return sheets;
    }
}
