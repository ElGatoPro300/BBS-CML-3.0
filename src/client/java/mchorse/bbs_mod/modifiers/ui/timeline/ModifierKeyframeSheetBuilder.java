package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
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
 * parent ({@code enabled}) + {@link IModifierType#getDopeTrackParams()} children.
 * Mask / scope / targets stay inspector-only (no dope child rows).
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
            Modifier modInstance = entry.modifier();
            IModifierType type = ModifierRegistry.INSTANCE.get(modInstance.getType());
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modInstance.getType());
            List<String> dopeParams = dopeTrackParams(type);
            String instanceId = modInstance.instanceId.get();
            boolean isExpanded = expanded != null && expanded.test(instanceId);
            IKey title = descriptor != null ? descriptor.getDisplayName() : IKey.constant(modInstance.getType().toString());
            int color = descriptor != null ? descriptor.getMenuAccentColor() : 0xa9b5cf;
            Icon badge = ownershipIcon == null ? null : ownershipIcon.apply(entry.ownership());

            if (isExpanded)
            {
                ModifierTrackGroup group = new ModifierTrackGroup(instanceId, title, color, badge);
                UIKeyframeSheet packageSheet = createParamSheet(
                    modInstance, maps, ModifierKeyframeColumnSync.PACKAGE_PARAM, descriptor, color, false, badge
                );

                if (packageSheet != null)
                {
                    packageSheet.title = title;
                    group.packageSheet = packageSheet;
                }

                for (String paramId : dopeParams)
                {
                    UIKeyframeSheet child = createParamSheet(
                        modInstance, maps, paramId, descriptor, color, true, null
                    );

                    if (child != null)
                    {
                        group.add(child);
                    }
                }

                if (group.packageSheet != null || !group.children.isEmpty())
                {
                    elements.add(group);
                }
            }
            else if (!dopeParams.isEmpty())
            {
                /* Compact package: first dope param backs the single track. */
                UIKeyframeSheet sheet = createParamSheet(
                    modInstance, maps, dopeParams.get(0), descriptor, color, false, badge
                );

                if (sheet != null)
                {
                    sheet.title = title;
                    elements.add(sheet);
                }
                else
                {
                    UIKeyframeSheet header = createParamSheet(
                        modInstance, maps, ModifierKeyframeColumnSync.PACKAGE_PARAM, descriptor, color, false, badge
                    );

                    if (header != null)
                    {
                        header.title = title;
                        elements.add(header);
                    }
                }
            }
            else
            {
                UIKeyframeSheet header = createParamSheet(
                    modInstance, maps, ModifierKeyframeColumnSync.PACKAGE_PARAM, descriptor, color, false, badge
                );

                if (header != null)
                {
                    header.title = title;
                    elements.add(header);
                }
            }
        }

        return elements;
    }

    private static List<String> dopeTrackParams(IModifierType type)
    {
        if (type == null)
        {
            return List.of();
        }

        List<String> dope = type.getDopeTrackParams();

        if (dope != null && !dope.isEmpty())
        {
            return dope;
        }

        return type.getAnimatableParams() == null ? List.of() : type.getAnimatableParams();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeSheet createParamSheet(
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        String paramId,
        IModifierClientDescriptor descriptor,
        int color,
        boolean paramTitle,
        Icon ownershipIcon
    )
    {
        BaseValue value = modInstance.get(paramId);

        if (!(value instanceof BaseValueBasic<?> property) || !(value instanceof BaseKeyframeFactoryValue<?> factoryValue))
        {
            return null;
        }

        String instanceId = modInstance.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.path(instanceId, bank, paramId);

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
