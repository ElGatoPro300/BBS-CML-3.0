package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPerTargetTracks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.limb.ModifierLimbTargetLabels;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Builds dope-sheet rows for modifier instances as a multi-track
 * {@link ModifierTrackGroup}: package parent + dope children (+ optional
 * companions). Folded group uses compact package UI (first dope param);
 * expanded uses {@code enabled} package + visible children. Always builds
 * children so keys stay coherent while collapsed.
 */
public final class ModifierKeyframeSheetBuilder
{

    /** Accent of nested body-part region headers. */
    private static final int REGION_COLOR = 0xa9b5cf;

    private ModifierKeyframeSheetBuilder()
    {
    }

    public static List<UIKeyframeElement> buildElements(
        List<ModifierTrackListModel.Entry> entries,
        ModifierKeyframeMaps maps,
        Function<ModifierTrackOwnership, Icon> ownershipIcon
    )
    {
        return buildElements(entries, maps, ownershipIcon, null);
    }

    public static List<UIKeyframeElement> buildElements(
        List<ModifierTrackListModel.Entry> entries,
        ModifierKeyframeMaps maps,
        Function<ModifierTrackOwnership, Icon> ownershipIcon,
        Form form
    )
    {
        return buildElements(
            entries, Collections.emptyList(), entries == null ? 0 : entries.size(), maps, ownershipIcon, form
        );
    }

    /**
     * Display order matches evaluation order: the entries (form and anchored
     * context tracks), with one group per nested body-part region inserted at
     * {@code regionSlot}.
     */
    public static List<UIKeyframeElement> buildElements(
        List<ModifierTrackListModel.Entry> entries,
        List<ModifierTrackRegion> regions,
        int regionSlot,
        ModifierKeyframeMaps maps,
        Function<ModifierTrackOwnership, Icon> ownershipIcon,
        Form form
    )
    {
        if (entries == null || regions == null || (entries.isEmpty() && regions.isEmpty()) || maps == null)
        {
            return Collections.emptyList();
        }

        boolean showCompanionTracks = BBSSettings.modifiersShowCompanionTracks != null
            && BBSSettings.modifiersShowCompanionTracks.get();
        ValueEditorLayout layout = BBSSettings.editorLayoutSettings;
        List<UIKeyframeElement> elements = new ArrayList<>();

        for (int i = 0; i <= entries.size(); i++)
        {
            if (i == regionSlot)
            {
                for (ModifierTrackRegion region : regions)
                {
                    addRegion(elements, region, maps, ownershipIcon, showCompanionTracks, layout);
                }
            }

            if (i < entries.size())
            {
                addGroup(elements, buildGroup(entries.get(i), maps, ownershipIcon, form, showCompanionTracks, layout));
            }
        }

        return elements;
    }

    private static void addGroup(List<UIKeyframeElement> elements, ModifierTrackGroup group)
    {
        if (group != null)
        {
            elements.add(group);
        }
    }

    private static void addRegion(
        List<UIKeyframeElement> elements,
        ModifierTrackRegion region,
        ModifierKeyframeMaps maps,
        Function<ModifierTrackOwnership, Icon> ownershipIcon,
        boolean showCompanionTracks,
        ValueEditorLayout layout
    )
    {
        ModifierRegionGroup regionGroup = new ModifierRegionGroup(
            region.prefix(), IKey.constant(region.label()), REGION_COLOR
        );

        regionGroup.collapsed = layout != null
            && layout.isModifierTrackFolded(regionGroup.foldKey(), false);

        for (Modifier modifier : region.stack().getAllTyped())
        {
            ModifierTrackListModel.Entry entry = new ModifierTrackListModel.Entry(modifier, ModifierTrackOwnership.NESTED);
            ModifierTrackGroup group = buildGroup(
                entry, maps, ownershipIcon, region.owner(), showCompanionTracks, layout
            );

            if (group != null)
            {
                regionGroup.add(group);
            }
        }

        if (!regionGroup.children.isEmpty())
        {
            elements.add(regionGroup);
        }
    }

    /**
     * @return the modifier group, or {@code null} when it has no channels
     */
    private static ModifierTrackGroup buildGroup(
        ModifierTrackListModel.Entry entry,
        ModifierKeyframeMaps maps,
        Function<ModifierTrackOwnership, Icon> ownershipIcon,
        Form form,
        boolean showCompanionTracks,
        ValueEditorLayout layout
    )
    {
        Modifier modInstance = entry.modifier();
        IModifierType type = ModifierRegistry.INSTANCE.get(modInstance.getType());
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modInstance.getType());
        List<String> dopeParams = dopeTrackParams(type);
        String instanceId = modInstance.instanceId.get();

        maps.ensureExpandedBank(instanceId);

        IKey title = ModifierLabels.of(modInstance, descriptor != null ? descriptor.getDisplayName() : IKey.constant(modInstance.getType().toString()));
        int color = descriptor != null ? descriptor.getMenuAccentColor() : 0xa9b5cf;
        Icon badge = ownershipIcon == null ? null : ownershipIcon.apply(entry.ownership());
        ModifierTrackGroup group = new ModifierTrackGroup(instanceId, title, color, badge);

        /* Default collapsed = compact package UI until the user unfolds. */
        group.collapsed = layout == null
            || layout.isModifierTrackFolded(
                ModifiersConstants.modifierTrackFoldKey(instanceId), type == null || !(type.hasPoseTracks() || modInstance instanceof OverlayActionsModifier)
            );

        /* Folded or not, the parent row is the package channel (enabled). */
        UIKeyframeSheet packageSheet = createParamSheet(
            modInstance, maps, ModifierKeyframeColumnSync.PACKAGE_PARAM, descriptor, color, false, badge
        );

        if (packageSheet != null)
        {
            packageSheet.title = title;
            group.packageSheet = packageSheet;
        }

        /* Per-target params that have more than their general track: param -> extra tracks. */
        Map<String, List<UIKeyframeSheet>> perTarget = new LinkedHashMap<>();

        for (String param : perTargetParams(type, dopeParams))
        {
            IKey label = descriptor != null ? descriptor.getAnimatableParamLabel(param) : IKey.constant(param);
            List<UIKeyframeSheet> extras = perTargetSheets(modInstance, maps, color, form, label, param);

            if (!extras.isEmpty())
            {
                perTarget.put(param, extras);
            }
        }

        Set<String> grouped = groupedParams(type);

        for (String paramId : dopeParams)
        {
            /* With per-target tracks the general track nests under that param's subgroup. */
            if (perTarget.containsKey(paramId) || grouped.contains(paramId) || !shows(type, modInstance, paramId))
            {
                continue;
            }

            UIKeyframeSheet child = createParamSheet(
                modInstance, maps, paramId, descriptor, color, true, null
            );

            if (child != null)
            {
                group.add(child);
            }
        }

        appendParamGroups(group, modInstance, maps, type, descriptor, color, layout);

        if (type != null && type.hasPoseTracks())
        {
            ModifierPoseTrackSheets.append(group, modInstance, maps, color, layout, form);
        }

        if (modInstance instanceof OverlayActionsModifier)
        {
            ModifierActionsTrackSheet.append(group, modInstance, maps, color, form);
        }

        if (modInstance instanceof VariablesModifier variablesModifier)
        {
            appendVariableSheets(group, variablesModifier, maps, color);
        }

        for (Map.Entry<String, List<UIKeyframeSheet>> tracks : perTarget.entrySet())
        {
            IKey label = descriptor != null
                ? descriptor.getAnimatableParamLabel(tracks.getKey())
                : IKey.constant(tracks.getKey());

            appendPerTargetSubgroup(
                group, modInstance, maps, tracks.getKey(), label, tracks.getValue(), descriptor, color, layout
            );
        }

        if (showCompanionTracks)
        {
            appendCompanionSubgroups(group, modInstance, maps, type, color, layout, form);
        }

        soften(group);

        return group.packageSheet != null || !group.children.isEmpty() ? group : null;
    }

    /** The tracks under the row of a modifier (and the subgroups among them) are drawn softer than the row itself. */
    private static void soften(UIKeyframeGroup group)
    {
        for (UIKeyframeElement element : group.children)
        {
            element.child = true;

            if (element instanceof UIKeyframeGroup nested)
            {
                if (nested.packageSheet != null)
                {
                    nested.packageSheet.child = true;
                }

                soften(nested);
            }
        }
    }

    /** Whether the type shows the track of a parameter for this modifier (see {@link IModifierType#showsDopeParam}). */
    private static boolean shows(IModifierType type, Modifier modifier, String paramId)
    {
        return type == null || type.showsDopeParam(modifier, paramId);
    }

    /** The tracks that the type shows inside a subgroup (see {@link IModifierType#getDopeParamGroups()}). */
    private static Set<String> groupedParams(IModifierType type)
    {
        Set<String> grouped = new HashSet<>();

        if (type != null)
        {
            for (DopeParamGroup paramGroup : type.getDopeParamGroups())
            {
                grouped.addAll(paramGroup.params());
            }
        }

        return grouped;
    }

    /**
     * One collapsible subgroup per group the type declares, after the plain tracks, in the order of the type. Folded by default;
     * the fold state is remembered per modifier instance and group, like the other subgroups.
     */
    private static void appendParamGroups(
        ModifierTrackGroup group,
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        IModifierType type,
        IModifierClientDescriptor descriptor,
        int color,
        ValueEditorLayout layout
    )
    {
        if (type == null)
        {
            return;
        }

        String instanceId = modInstance.instanceId.get();

        for (DopeParamGroup paramGroup : type.getDopeParamGroups())
        {
            IKey label = descriptor != null ? descriptor.getDopeParamGroupLabel(paramGroup.id()) : IKey.constant(paramGroup.id());
            ModifierCompanionTrackGroup subgroup = ModifierCompanionTrackGroup.perTarget(instanceId, "group." + paramGroup.id(), label, color);

            subgroup.collapsed = layout == null || layout.isModifierTrackFolded(subgroup.foldKey(), true);

            for (String paramId : paramGroup.params())
            {
                if (!shows(type, modInstance, paramId))
                {
                    continue;
                }

                UIKeyframeSheet child = createParamSheet(modInstance, maps, paramId, descriptor, color, true, null);

                if (child != null)
                {
                    subgroup.add(child);
                }
            }

            if (!subgroup.children.isEmpty())
            {
                group.add(subgroup);
            }
        }
    }

    /**
     * One float track per variable declared by a Variables modifier, titled with
     * the variable's name (data), bound to its uid.
     */
    private static void appendVariableSheets(
        ModifierTrackGroup group,
        VariablesModifier modifier,
        ModifierKeyframeMaps maps,
        int color
    )
    {
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (DeclaredVariable variable : modifier.variables.getAllTyped())
        {
            String name = variable.name.get();
            UIKeyframeSheet sheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.variablePath(instanceId, bank, variable.uid.get()),
                IKey.constant(name.isEmpty() ? variable.uid.get() : name),
                color
            );

            if (sheet != null)
            {
                group.add(sheet);
            }
        }
    }

    /**
     * Declared per-target params that are also dope tracks of the type (valid ids only).
     */
    /** How the form itself is called in the tracks of a modifier: the base of the pose when it has pose tracks. */
    private static IKey selfLabelOf(Modifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type != null && type.hasPoseTracks() ? UIKeys.FORMS_EDITORS_MODIFIERS_POSE_BASE : UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF;
    }

    private static List<String> perTargetParams(IModifierType type, List<String> dopeParams)
    {
        List<String> out = new ArrayList<>();

        if (type == null)
        {
            return out;
        }

        for (String param : type.getPerTargetParams())
        {
            if (!ModifierKeyframePaths.isInvalidParam(param) && dopeParams.contains(param))
            {
                out.add(param);
            }
        }

        return out;
    }

    /**
     * Always-visible subgroup of one per-target param (Shake {@code phase}): the
     * general track plus its limb / binding tracks. Independent of
     * {@link BBSSettings#modifiersShowCompanionTracks}.
     */
    private static void appendPerTargetSubgroup(
        ModifierTrackGroup group,
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        String param,
        IKey label,
        List<UIKeyframeSheet> extraSheets,
        IModifierClientDescriptor descriptor,
        int color,
        ValueEditorLayout layout
    )
    {
        if (extraSheets.isEmpty())
        {
            return;
        }

        /* The general track is a plain child while it is alone (see buildGroup). */
        UIKeyframeSheet phaseSheet = createParamSheet(
            modInstance, maps, param, descriptor, color, true, null
        );
        String instanceId = modInstance.instanceId.get();

        if (phaseSheet == null && extraSheets.size() == 1)
        {
            group.add(extraSheets.get(0));

            return;
        }

        ModifierCompanionTrackGroup phaseGroup = ModifierCompanionTrackGroup.perTarget(
            instanceId, param, label, color
        );

        /* Open by default so the subgroup is discoverable with companions off. */
        phaseGroup.collapsed = layout != null
            && layout.isModifierTrackFolded(phaseGroup.foldKey(), false);

        if (phaseSheet != null)
        {
            phaseGroup.add(phaseSheet);
        }

        for (UIKeyframeSheet extra : extraSheets)
        {
            phaseGroup.add(extra);
        }

        group.add(phaseGroup);
    }

    /**
     * Tracks of {@code param} besides the general one: per limb and per replay
     * binding (and binding bone).
     */
    private static List<UIKeyframeSheet> perTargetSheets(
        Modifier modInstance,
        ModifierKeyframeMaps maps,
        int color,
        Form form,
        IKey extrasLabel,
        String param
    )
    {
        String instanceId = modInstance.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        List<UIKeyframeSheet> extraSheets = new ArrayList<>();

        for (String limbPath : ModifierPerTargetTracks.collectVisibleLimbPaths(
            maps, instanceId, param, modInstance.targetFilter.targets.get()
        ))
        {
            UIKeyframeSheet sheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.perTargetLimbPath(instanceId, bank, param, limbPath),
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    extrasLabel,
                    IKey.constant(ModifierLimbTargetLabels.label(form, limbPath, selfLabelOf(modInstance)))
                ),
                color
            );

            if (sheet != null)
            {
                extraSheets.add(sheet);
            }
        }

        for (String bindingId : ModifierPerTargetTracks.collectVisibleBindingIds(modInstance, maps, param))
        {
            IKey bindingLabel = phaseBindingLabel(modInstance, bindingId);
            UIKeyframeSheet bindingSheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.perTargetBindingPath(instanceId, bank, param, bindingId),
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    extrasLabel,
                    bindingLabel
                ),
                color
            );

            if (bindingSheet != null)
            {
                extraSheets.add(bindingSheet);
            }

            ModifierReplayBinding binding = findBinding(modInstance, bindingId);

            if (binding == null)
            {
                continue;
            }

            for (String bone : ModifierPerTargetTracks.collectVisibleBindingBones(
                binding, maps, instanceId, param
            ))
            {
                UIKeyframeSheet boneSheet = createFloatSheet(
                    maps,
                    ModifierKeyframePaths.perTargetBindingBonePath(instanceId, bank, param, bindingId, bone),
                    UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                        extrasLabel,
                        UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
                            bindingLabel,
                            IKey.constant(bone)
                        )
                    ),
                    color
                );

                if (boneSheet != null)
                {
                    extraSheets.add(boneSheet);
                }
            }
        }

        return extraSheets;
    }

    private static ModifierReplayBinding findBinding(Modifier modInstance, String bindingId)
    {
        if (modInstance == null || bindingId == null || bindingId.isEmpty())
        {
            return null;
        }

        for (ModifierReplayBinding binding : modInstance.replayBindings.getAllTyped())
        {
            if (bindingId.equals(binding.bindingId.get()))
            {
                return binding;
            }
        }

        return null;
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

    private static IKey phaseBindingLabel(Modifier modInstance, String bindingId)
    {
        ModifierReplayBinding binding = findBinding(modInstance, bindingId);

        if (binding == null)
        {
            return IKey.constant(bindingId);
        }

        String path = binding.targetPath.get();

        return path == null || path.isEmpty()
            ? IKey.constant(bindingId)
            : IKey.constant(path);
    }

    private static void appendCompanionSubgroups(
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
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        ModifierScope scope = modInstance.targetFilter.getScope();
        List<UIKeyframeSheet> maskChildren = new ArrayList<>();
        List<UIKeyframeSheet> limbChildren = new ArrayList<>();

        if (scope != ModifierScope.CLIP)
        {
            appendScopeWeightSheets(maskChildren, maps, instanceId, bank, type, color);
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);
        Set<String> maskIds = collectMaskIds(type, maps, prefix);

        for (ModifierTransformComponent component : ModifierTransformComponent.ALL)
        {
            if (!maskIds.remove(component.id))
            {
                continue;
            }

            UIKeyframeSheet sheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, bank, component.id),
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
            UIKeyframeSheet sheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, bank, componentId),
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
            modInstance.targetFilter.targets.get(), maps, instanceId, bank
        ));

        Collections.sort(limbPaths);

        for (String limbPath : limbPaths)
        {
            UIKeyframeSheet sheet = createFloatSheet(
                maps,
                ModifierKeyframePaths.targetPath(instanceId, bank, limbPath),
                UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(
                    UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS,
                    IKey.constant(ModifierLimbTargetLabels.label(form, limbPath, selfLabelOf(modInstance)))
                ),
                color
            );

            if (sheet != null)
            {
                limbChildren.add(sheet);
            }
        }

        appendMasksCompanionSubgroup(group, instanceId, maskChildren, color, layout, scope);
        appendLimbsCompanionSubgroup(group, instanceId, limbChildren, color, layout, scope);
        appendBindingsCompanionSubgroup(group, modInstance, maps, color, layout, scope);
    }

    private static void appendScopeWeightSheets(
        List<UIKeyframeSheet> out,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        IModifierType type,
        int color
    )
    {
        if (out == null || type == null || !type.supportsKeyedScopeWeights())
        {
            return;
        }

        UIKeyframeSheet scopeForm = createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeFormPath(instanceId, bank),
            UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_FORM
            ),
            color
        );
        UIKeyframeSheet scopeLimb = createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeLimbPath(instanceId, bank),
            UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_WEIGHT.format(
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE,
                UIKeys.FORMS_EDITORS_MODIFIERS_SCOPE_LIMB
            ),
            color
        );
        UIKeyframeSheet scopeReplay = !type.supportsScope(ModifierScope.REPLAY) ? null : createFloatSheet(
            maps,
            ModifierKeyframePaths.scopeReplayPath(instanceId, bank),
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
            layout, masks.foldKey(), ModifierCompanionTrackGroup.Kind.MASKS, scope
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
            layout, limbs.foldKey(), ModifierCompanionTrackGroup.Kind.LIMBS, scope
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
            UIKeyframeSheet sheet = createFloatSheet(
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
            layout, bindings.foldKey(), ModifierCompanionTrackGroup.Kind.BINDINGS, scope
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
        ModifierCompanionTrackGroup.Kind kind,
        ModifierScope scope
    )
    {
        boolean defaultCollapsed = ModifierCompanionFoldPolicy.defaultCollapsed(kind, scope);

        if (layout == null)
        {
            return defaultCollapsed;
        }

        return layout.isModifierTrackFolded(foldKey, defaultCollapsed);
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

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static UIKeyframeSheet createFloatSheet(
        ModifierKeyframeMaps maps,
        String path,
        IKey title,
        int color
    )
    {
        if (maps == null || path == null || path.isEmpty())
        {
            return null;
        }

        KeyframeChannel channel = maps.getOrCreate(path, KeyframeFactories.FLOAT);

        return new UIKeyframeSheet(path, title, color, false, channel, null);
    }

    private static List<String> dopeTrackParams(IModifierType type)
    {
        if (type == null)
        {
            return List.of();
        }

        List<String> dope = type.getDopeTrackParams();

        /* An empty list is a decision (Variables has no child rows); falling back to the animatable params would add "enabled" as a child of its own package row */
        return dope == null ? List.of() : dope;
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
