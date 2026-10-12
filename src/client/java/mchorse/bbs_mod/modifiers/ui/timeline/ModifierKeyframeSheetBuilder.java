package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Builds dope-sheet rows for modifier instances: compact package or expanded
 * parent ({@code enabled}) + {@link IModifierType#getDopeTrackParams()} children.
 * Optional setting shows inspector companions (scope / mask / targets) as
 * extra children in expanded multi-track mode only.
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

        boolean showCompanionTracks = BBSSettings.modifiersShowCompanionTracks != null
            && BBSSettings.modifiersShowCompanionTracks.get();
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

                if (showCompanionTracks)
                {
                    appendInspectorCompanionSheets(group, modInstance, maps, type, color);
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

    private static void appendInspectorCompanionSheets(
        ModifierTrackGroup group,
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        IModifierType type,
        int color
    )
    {
        String instanceId = modInstance.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

        if (type != null && type.supportsKeyedScopeWeights())
        {
            addFloatSheet(
                group,
                maps,
                ModifierKeyframePaths.scopeFormPath(instanceId, bank),
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM
                ),
                color
            );
            addFloatSheet(
                group,
                maps,
                ModifierKeyframePaths.scopeLimbPath(instanceId, bank),
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                    UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB
                ),
                color
            );
        }

        Set<String> maskIds = new HashSet<>();

        if (type != null)
        {
            List<String> animatable = type.getAnimatableMaskComponents();

            if (animatable != null)
            {
                maskIds.addAll(animatable);
            }
        }

        maps.forEachPath(path ->
        {
            if (path != null && path.startsWith(prefix) && ModifierKeyframePaths.isMaskPath(path))
            {
                String componentId = ModifierKeyframePaths.extractMaskComponentId(path);

                if (!componentId.isEmpty())
                {
                    maskIds.add(componentId);
                }
            }
        });

        for (String componentId : maskIds)
        {
            addFloatSheet(
                group,
                maps,
                ModifierKeyframePaths.maskPath(instanceId, bank, componentId),
                maskTrackTitle(componentId),
                color
            );
        }

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isTargetPath(path))
            {
                return;
            }

            String limbPath = ModifierKeyframePaths.extractTargetLimbPath(path);

            if (limbPath.isEmpty())
            {
                return;
            }

            addFloatSheet(
                group,
                maps,
                path,
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS,
                    IKey.constant(limbPath)
                ),
                color
            );
        });
    }

    private static IKey maskTrackTitle(String componentId)
    {
        ModifierTransformComponent component = ModifierTransformComponent.fromId(componentId);

        if (component == null)
        {
            return UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_TITLE,
                IKey.constant(componentId)
            );
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_MASK_WEIGHT.format(
            maskGroupLabel(component.group),
            axisLabel(component.axis)
        );
    }

    private static IKey maskGroupLabel(String groupId)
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

    private static IKey axisLabel(Axis axis)
    {
        if (axis == Axis.X)
        {
            return UIKeys.GENERAL_X;
        }

        if (axis == Axis.Y)
        {
            return UIKeys.GENERAL_Y;
        }

        return UIKeys.GENERAL_Z;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void addFloatSheet(
        ModifierTrackGroup group,
        ModifierKeyframeMaps maps,
        String path,
        IKey title,
        int color
    )
    {
        if (group == null || maps == null || path == null || path.isEmpty())
        {
            return;
        }

        KeyframeChannel channel = maps.getOrCreate(path, KeyframeFactories.FLOAT);
        UIKeyframeSheet sheet = new UIKeyframeSheet(path, title, color, false, channel, null);

        group.add(sheet);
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
