package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.presets.ModifierFoldRoles;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.ui.limb.ModifierLimbTargetLabels;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds Masks, Limbs, and Bindings companion subgroups for {@link ModifierKeyframeSheetBuilder}.
 */
final class ModifierCompanionSheetBuilder
{
    private ModifierCompanionSheetBuilder()
    {}

    static void appendCompanionSubgroups(
        ModifierTrackGroup group,
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        IModifierType type,
        int color,
        ValueEditorLayout layout,
        Form form
    )
    {
        String instanceId = modInstance.instanceId.get();
        ModifierScope scope = modInstance.targetFilter.getScope();
        List<UIKeyframeSheet> maskChildren = new ArrayList<>();
        List<UIKeyframeSheet> limbChildren = new ArrayList<>();

        if (scope != ModifierScope.CLIP)
        {
            appendScopeWeightSheets(maskChildren, maps, instanceId, type, color);
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId);
        Set<String> maskIds = collectMaskIds(type, maps, prefix);

        for (ModifierTransformComponent component : ModifierTransformComponent.ALL)
        {
            if (!maskIds.remove(component.id))
            {
                continue;
            }

            UIKeyframeSheet sheet = ModifierKeyframeSheetBuilder.createFloatSheet(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, component.id),
                maskTrackTitle(component.id),
                color
            );

            if (sheet != null)
            {
                maskChildren.add(sheet);
            }
        }

        List<String> leftover = new ArrayList<>(maskIds);

        Collections.sort(leftover);

        for (String componentId : leftover)
        {
            UIKeyframeSheet sheet = ModifierKeyframeSheetBuilder.createFloatSheet(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, componentId),
                maskTrackTitle(componentId),
                color
            );

            if (sheet != null)
            {
                maskChildren.add(sheet);
            }
        }

        /* Selected limbs + keyed orphans — empty channels stay editable. */
        List<String> limbPaths = new ArrayList<>(ModifierTargetWeights.collectCandidatePaths(
            modInstance.targetFilter.targets.get(), maps, instanceId
        ));

        Collections.sort(limbPaths);

        for (String limbPath : limbPaths)
        {
            UIKeyframeSheet sheet = ModifierKeyframeSheetBuilder.createFloatSheet(
                maps,
                ModifierKeyframePaths.targetPath(instanceId, limbPath),
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS,
                    IKey.constant(ModifierLimbTargetLabels.label(form, limbPath, ModifierKeyframeSheetBuilder.selfLabelOf(modInstance)))
                ),
                color
            );

            if (sheet != null)
            {
                limbChildren.add(sheet);
            }
        }

        appendMasksCompanionSubgroup(group, instanceId, type.getId().toString(), maskChildren, color, layout, scope);
        appendLimbsCompanionSubgroup(group, instanceId, type.getId().toString(), limbChildren, color, layout, scope);
        appendBindingsCompanionSubgroup(group, modInstance, maps, color, layout, scope);
    }

    /**
     * Bindings companion title: weight tracks always end with Weight
     * ({@code bodyYaw · Weight}, {@code mouth · Weight}, {@code head · Weight}).
     * Scalar {@code *} uses the binding label; named channel / bone / mask use the leaf id.
     */
    private static IKey bindingCompanionTitle(ModifierReplayCompanionWeights.Leaf leaf)
    {
        IKey subject;

        if ("channels".equals(leaf.kindSegment)
            && KeyframeOverlayChannels.SCALAR.equals(leaf.leafId))
        {
            subject = IKey.constant(leaf.bindingLabel == null ? "" : leaf.bindingLabel);
        }
        else
        {
            String leafId = leaf.leafId == null || leaf.leafId.isEmpty()
                ? leaf.bindingLabel
                : leaf.leafId;

            subject = IKey.constant(leafId == null ? "" : leafId);
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
            subject,
            UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_WEIGHT
        );
    }

    private static void appendScopeWeightSheets(
        List<UIKeyframeSheet> out,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        int color
    )
    {
        if (out == null || type == null || !type.supportsKeyedScopeWeights())
        {
            return;
        }

        UIKeyframeSheet scopeForm = ModifierKeyframeSheetBuilder.createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeFormPath(instanceId),
            UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM
            ),
            color
        );
        UIKeyframeSheet scopeLimb = ModifierKeyframeSheetBuilder.createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeLimbPath(instanceId),
            UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB
            ),
            color
        );
        UIKeyframeSheet scopeReplay = !type.supportsScope(ModifierScope.REPLAY) ? null : ModifierKeyframeSheetBuilder.createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeReplayPath(instanceId),
            UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_REPLAY
            ),
            color
        );

        if (scopeForm != null)
        {
            out.add(scopeForm);
        }

        if (scopeLimb != null)
        {
            out.add(scopeLimb);
        }

        if (scopeReplay != null)
        {
            out.add(scopeReplay);
        }
    }

    private static void appendMasksCompanionSubgroup(
        ModifierTrackGroup group,
        String instanceId,
        String typeId,
        List<UIKeyframeSheet> maskChildren,
        int color,
        ValueEditorLayout layout,
        ModifierScope scope
    )
    {
        if (maskChildren == null || maskChildren.isEmpty())
        {
            return;
        }

        ModifierCompanionTrackGroup masks = new ModifierCompanionTrackGroup(
            instanceId,
            ModifierCompanionTrackGroup.Kind.MASKS,
            UIKeys.FORMS_EDITORS_MODIFIERS_MASKS,
            color
        );

        masks.collapsed = companionCollapsed(
            layout, masks.foldKey(), instanceId, typeId, ModifierCompanionTrackGroup.Kind.MASKS, scope
        );

        for (UIKeyframeSheet child : maskChildren)
        {
            masks.add(child);
        }

        group.add(masks);
    }

    private static void appendLimbsCompanionSubgroup(
        ModifierTrackGroup group,
        String instanceId,
        String typeId,
        List<UIKeyframeSheet> limbChildren,
        int color,
        ValueEditorLayout layout,
        ModifierScope scope
    )
    {
        if (limbChildren == null || limbChildren.isEmpty())
        {
            return;
        }

        ModifierCompanionTrackGroup limbs = new ModifierCompanionTrackGroup(
            instanceId,
            ModifierCompanionTrackGroup.Kind.LIMBS,
            UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS,
            color
        );

        limbs.collapsed = companionCollapsed(
            layout, limbs.foldKey(), instanceId, typeId, ModifierCompanionTrackGroup.Kind.LIMBS, scope
        );

        for (UIKeyframeSheet child : limbChildren)
        {
            limbs.add(child);
        }

        group.add(limbs);
    }

    private static void appendBindingsCompanionSubgroup(
        ModifierTrackGroup group,
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        int color,
        ValueEditorLayout layout,
        ModifierScope scope
    )
    {
        String instanceId = modInstance.instanceId.get();
        List<UIKeyframeSheet> bindingChildren = new ArrayList<>();

        for (ModifierReplayCompanionWeights.Leaf leaf : ModifierReplayCompanionWeights.collectVisible(
            modInstance, maps
        ))
        {
            UIKeyframeSheet sheet = ModifierKeyframeSheetBuilder.createFloatSheet(
                maps,
                leaf.path,
                bindingCompanionTitle(leaf),
                color
            );

            if (sheet != null)
            {
                bindingChildren.add(sheet);
            }
        }

        if (bindingChildren.isEmpty())
        {
            return;
        }

        ModifierCompanionTrackGroup bindings = new ModifierCompanionTrackGroup(
            instanceId,
            ModifierCompanionTrackGroup.Kind.BINDINGS,
            UIKeys.FORMS_EDITORS_MODIFIERS_BINDINGS,
            color
        );

        bindings.collapsed = companionCollapsed(
            layout, bindings.foldKey(), instanceId, modInstance.getType().toString(), ModifierCompanionTrackGroup.Kind.BINDINGS, scope
        );

        for (UIKeyframeSheet child : bindingChildren)
        {
            bindings.add(child);
        }

        group.add(bindings);
    }

    private static boolean companionCollapsed(
        ValueEditorLayout layout,
        String foldKey,
        String instanceId,
        String typeId,
        ModifierCompanionTrackGroup.Kind kind,
        ModifierScope scope
    )
    {
        boolean defaultCollapsed = ModifierCompanionFoldPolicy.defaultCollapsed(kind, scope);

        if (layout == null)
        {
            return defaultCollapsed;
        }

        return ModifierFoldRoles.folded(layout, foldKey, instanceId, typeId, defaultCollapsed);
    }

    private static Set<String> collectMaskIds(IModifierType type, ModifierKeyframeMaps maps, String prefix)
    {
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

        return maskIds;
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
}
