package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskGroup;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMaskLayout;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Builds dope-sheet rows for modifier instances: compact package or expanded
 * children ({@link IModifierType#getAnimatableParams()}, scope weights, mask weights).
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
            List<String> params = type == null ? List.of() : type.getAnimatableParams();
            String instanceId = modInstance.instanceId.get();
            boolean isExpanded = expanded != null && expanded.test(instanceId);
            IKey title = descriptor != null ? descriptor.getDisplayName() : IKey.constant(modInstance.getType().toString());
            int color = descriptor != null ? descriptor.getMenuAccentColor() : 0xa9b5cf;
            Icon badge = ownershipIcon == null ? null : ownershipIcon.apply(entry.ownership());

            if (isExpanded)
            {
                ModifierTrackGroup group = new ModifierTrackGroup(instanceId, title, color, badge);

                for (String paramId : params)
                {
                    UIKeyframeSheet child = createParamSheet(modInstance, maps, paramId, descriptor, color, true, null);

                    if (child != null)
                    {
                        group.add(child);
                    }
                }

                addScopeAndMaskChildren(group, modInstance, type, maps, color);

                if (!group.children.isEmpty())
                {
                    elements.add(group);
                }
                else
                {
                    UIKeyframeSheet header = createHeaderSheet(modInstance, maps, title, color, badge);

                    if (header != null)
                    {
                        elements.add(header);
                    }
                }
            }
            else if (!params.isEmpty())
            {
                /* Compact package: first animatable param backs the single track. */
                UIKeyframeSheet sheet = createParamSheet(modInstance, maps, params.get(0), descriptor, color, false, badge);

                if (sheet != null)
                {
                    sheet.title = title;
                    elements.add(sheet);
                }
                else
                {
                    UIKeyframeSheet header = createHeaderSheet(modInstance, maps, title, color, badge);

                    if (header != null)
                    {
                        elements.add(header);
                    }
                }
            }
            else
            {
                UIKeyframeSheet header = createHeaderSheet(modInstance, maps, title, color, badge);

                if (header != null)
                {
                    elements.add(header);
                }
            }
        }

        return elements;
    }

    /**
     * Expanded multi-track children: scope + mask floats only. Per-limb
     * {@code targets/*} weights are inspector-only (no bone dope rows).
     */
    private static void addScopeAndMaskChildren(
        ModifierTrackGroup group,
        Modifier modInstance,
        IModifierType type,
        ModifierKeyframeMaps maps,
        int color
    )
    {
        if (type == null || modInstance == null)
        {
            return;
        }

        String instanceId = modInstance.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        ModifierScope scope = modInstance.targetFilter.getScope();

        if (type.supportsKeyedScopeWeights())
        {
            UIKeyframeSheet formScope = createFloatPathSheet(
                maps,
                ModifierKeyframePaths.scopeFormPath(instanceId, bank),
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM
                ),
                color
            );
            UIKeyframeSheet limbScope = createFloatPathSheet(
                maps,
                ModifierKeyframePaths.scopeLimbPath(instanceId, bank),
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB
                ),
                color
            );

            if (formScope != null)
            {
                group.add(formScope);
            }

            if (limbScope != null)
            {
                group.add(limbScope);
            }
        }

        List<String> maskOptions = type.getComponentMaskOptions(scope);

        if (maskOptions == null || maskOptions.isEmpty())
        {
            maskOptions = type.getAnimatableMaskComponents();
        }

        for (ModifierComponentMaskGroup maskGroup : ModifierComponentMaskLayout.fromOptions(maskOptions))
        {
            for (String componentId : maskGroup.componentIds)
            {
                UIKeyframeSheet maskSheet = createFloatPathSheet(
                    maps,
                    ModifierKeyframePaths.maskPath(instanceId, bank, componentId),
                    maskComponentLabel(componentId),
                    color
                );

                if (maskSheet != null)
                {
                    group.add(maskSheet);
                }
            }
        }
    }

    private static IKey maskComponentLabel(String componentId)
    {
        ModifierTransformComponent known = ModifierTransformComponent.fromId(componentId);

        if (known == null)
        {
            return IKey.constant(componentId);
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_MASK_WEIGHT.format(
            transformGroupLabel(known.group),
            transformAxisLabel(known.axis)
        );
    }

    private static IKey transformGroupLabel(String groupId)
    {
        if (ModifierTransformComponent.GROUP_TRANSLATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_TRANSLATE;
        }

        if (ModifierTransformComponent.GROUP_ROTATE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_ROTATE;
        }

        if (ModifierTransformComponent.GROUP_SCALE.equals(groupId))
        {
            return UIKeys.TRANSFORMS_SCALE;
        }

        if (ModifierTransformComponent.GROUP_PIVOT.equals(groupId))
        {
            return UIKeys.TRANSFORMS_PIVOT;
        }

        return IKey.constant(groupId);
    }

    private static IKey transformAxisLabel(Axis axis)
    {
        switch (axis)
        {
            case X:
                return UIKeys.GENERAL_X;
            case Y:
                return UIKeys.GENERAL_Y;
            default:
                return UIKeys.GENERAL_Z;
        }
    }

    private static UIKeyframeSheet createHeaderSheet(
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        IKey title,
        int color,
        Icon ownershipIcon
    )
    {
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modInstance.getType());
        UIKeyframeSheet sheet = createParamSheet(modInstance, maps, "enabled", descriptor, color, false, ownershipIcon);

        if (sheet != null)
        {
            sheet.title = title;
        }

        return sheet;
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

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeSheet createFloatPathSheet(
        ModifierKeyframeMaps maps,
        String path,
        IKey title,
        int color
    )
    {
        if (path == null || path.isEmpty() || maps == null)
        {
            return null;
        }

        KeyframeChannel channel = maps.getOrCreate(path, KeyframeFactories.FLOAT);

        if (channel == null)
        {
            return null;
        }

        return new UIKeyframeSheet(path, title, color, false, channel, null);
    }
}
