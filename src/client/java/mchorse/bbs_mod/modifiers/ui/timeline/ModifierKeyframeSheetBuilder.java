package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Builds dope-sheet rows for modifier instances: compact package or expanded
 * per-param children from {@link IModifierType#getAnimatableParams()}.
 */
public final class ModifierKeyframeSheetBuilder
{
    private ModifierKeyframeSheetBuilder()
    {
    }

    public static List<UIKeyframeElement> buildElements(
        ModifierStack stack,
        ModifierKeyframeMaps maps,
        Predicate<String> expanded
    )
    {
        if (stack == null || maps == null || stack.size() == 0)
        {
            return Collections.emptyList();
        }

        List<UIKeyframeElement> elements = new ArrayList<>();

        for (Modifier modifier : stack.getAllTyped())
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());
            List<String> params = type == null ? List.of() : type.getAnimatableParams();

            if (params.isEmpty())
            {
                continue;
            }

            String instanceId = modifier.instanceId.get();
            boolean isExpanded = expanded != null && expanded.test(instanceId);
            IKey title = descriptor != null ? descriptor.getDisplayName() : IKey.constant(modifier.getType().toString());
            int color = descriptor != null ? descriptor.getMenuAccentColor() : 0xa9b5cf;

            if (isExpanded)
            {
                ModifierTrackGroup group = new ModifierTrackGroup(instanceId, title, color);

                for (String paramId : params)
                {
                    UIKeyframeSheet child = createParamSheet(modifier, maps, paramId, descriptor, color, true);

                    if (child != null)
                    {
                        group.add(child);
                    }
                }

                if (!group.children.isEmpty())
                {
                    elements.add(group);
                }
            }
            else
            {
                /* Compact package: first animatable param backs the single track. */
                UIKeyframeSheet sheet = createParamSheet(modifier, maps, params.get(0), descriptor, color, false);

                if (sheet != null)
                {
                    sheet.title = title;

                    if (descriptor != null && descriptor.getIcon() != null)
                    {
                        sheet.icon(descriptor.getIcon());
                    }

                    elements.add(sheet);
                }
            }
        }

        return elements;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeSheet createParamSheet(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        String paramId,
        IModifierClientDescriptor descriptor,
        int color,
        boolean paramTitle
    )
    {
        BaseValue value = modifier.get(paramId);

        if (!(value instanceof BaseValueBasic<?> property) || !(value instanceof BaseKeyframeFactoryValue<?> factoryValue))
        {
            return null;
        }

        String path = ModifierKeyframePaths.path(modifier.instanceId.get(), paramId);

        if (path.isEmpty())
        {
            return null;
        }

        KeyframeChannel channel = maps.getOrCreate(path, factoryValue.getFactory());
        IKey title = paramTitle && descriptor != null
            ? descriptor.getAnimatableParamLabel(paramId)
            : (descriptor != null ? descriptor.getDisplayName() : IKey.constant(paramId));

        return new UIKeyframeSheet(path, title, color, false, channel, property);
    }
}
