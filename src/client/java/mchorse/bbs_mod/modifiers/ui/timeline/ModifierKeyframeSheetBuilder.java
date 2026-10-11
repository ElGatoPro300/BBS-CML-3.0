package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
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
        List<ModifierTrackListModel.Entry> entries,
        ModifierKeyframeMaps maps,
        Predicate<String> expanded,
        Function<ModifierTrackOwnership, Icon> ownershipIcon
    )
    {
        if (entries == null || entries.isEmpty() || maps == null)
        {
            return Collections.emptyList();
        }

        List<UIKeyframeElement> elements = new ArrayList<>();

        for (ModifierTrackListModel.Entry entry : entries)
        {
            Modifier modifier = entry.modifier();
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());
            List<String> params = type == null ? List.of() : type.getAnimatableParams();
            String instanceId = modifier.instanceId.get();
            boolean isExpanded = expanded != null && expanded.test(instanceId);
            IKey title = descriptor != null ? descriptor.getDisplayName() : IKey.constant(modifier.getType().toString());
            int color = descriptor != null ? descriptor.getMenuAccentColor() : 0xa9b5cf;
            Icon badge = ownershipIcon == null ? null : ownershipIcon.apply(entry.ownership());

            if (params.isEmpty())
            {
                /* Keep 1:1 row↔stack index for drag/highlight (header via enabled). */
                UIKeyframeSheet header = createHeaderSheet(modifier, maps, title, color, badge);

                if (header != null)
                {
                    elements.add(header);
                }

                continue;
            }

            if (isExpanded)
            {
                ModifierTrackGroup group = new ModifierTrackGroup(instanceId, title, color, badge);

                for (String paramId : params)
                {
                    UIKeyframeSheet child = createParamSheet(modifier, maps, paramId, descriptor, color, true, null);

                    if (child != null)
                    {
                        group.add(child);
                    }
                }

                if (!group.children.isEmpty())
                {
                    elements.add(group);
                }
                else
                {
                    UIKeyframeSheet header = createHeaderSheet(modifier, maps, title, color, badge);

                    if (header != null)
                    {
                        elements.add(header);
                    }
                }
            }
            else
            {
                /* Compact package: first animatable param backs the single track. */
                UIKeyframeSheet sheet = createParamSheet(modifier, maps, params.get(0), descriptor, color, false, badge);

                if (sheet != null)
                {
                    sheet.title = title;
                    elements.add(sheet);
                }
                else
                {
                    UIKeyframeSheet header = createHeaderSheet(modifier, maps, title, color, badge);

                    if (header != null)
                    {
                        elements.add(header);
                    }
                }
            }
        }

        return elements;
    }

    /**
     * Compact track row backed by {@code enabled} so chrome/drag indices stay
     * aligned when a type has no animatable params (or sheet creation failed).
     */
    private static UIKeyframeSheet createHeaderSheet(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        IKey title,
        int color,
        Icon ownershipIcon
    )
    {
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        UIKeyframeSheet sheet = createParamSheet(modifier, maps, "enabled", descriptor, color, false, ownershipIcon);

        if (sheet != null)
        {
            sheet.title = title;
        }

        return sheet;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeSheet createParamSheet(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        String paramId,
        IModifierClientDescriptor descriptor,
        int color,
        boolean paramTitle,
        Icon ownershipIcon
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

        UIKeyframeSheet sheet = new UIKeyframeSheet(path, title, color, false, channel, property);

        if (ownershipIcon != null)
        {
            sheet.icon(ownershipIcon);
        }

        return sheet;
    }
}
