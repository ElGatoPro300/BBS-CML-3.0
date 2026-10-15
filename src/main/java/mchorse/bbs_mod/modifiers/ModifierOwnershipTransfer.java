package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayBindingFormCompat;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Domain ownership moves between {@link Form#modifiers} and context stacks (4j).
 * Callers enumerate keyed contexts; this class never touches UI or Minecraft.
 */
public final class ModifierOwnershipTransfer
{
    public record PromoteTarget(ModifierStack contextStack, ModifierKeyframeMaps maps)
    {
    }

    private ModifierOwnershipTransfer()
    {
    }

    /**
     * Clone {@code source} into every target context stack that does not already
     * hold the same {@code instanceId}, then remove it from the form stack.
     * Keyframe maps are left intact (same id).
     *
     * @return {@code true} if at least one context received a clone
     */
    public static boolean promoteFormToContexts(Form form, Modifier source, List<PromoteTarget> targets)
    {
        if (form == null || source == null || targets == null || targets.isEmpty())
        {
            return false;
        }

        String instanceId = source.instanceId.get();
        boolean any = false;

        for (PromoteTarget target : targets)
        {
            if (target == null || target.contextStack() == null)
            {
                continue;
            }

            if (target.contextStack().findByInstanceId(instanceId) != null)
            {
                any = true;

                continue;
            }

            Modifier clone = clonePreservingInstanceId(source);

            if (clone == null)
            {
                continue;
            }

            target.contextStack().addModifier(clone);
            any = true;
        }

        if (any)
        {
            form.modifiers.removeModifier(source);
        }

        return any;
    }

    /**
     * Bake animatable params at {@code tick} into the instance fields, strip
     * Replay bindings that are not form Properties–compatible (and their
     * companion keys), then move the same object from {@code contextStack}
     * onto {@code form.modifiers} (append). Remaining keyframe channels are
     * <em>not</em> cleared — they keep overriding defaults. Scope is left as-is
     * even if {@code replayBindings} becomes empty.
     */
    public static void demoteContextToForm(
        Form form,
        ModifierStack contextStack,
        Modifier modifier,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyframeContext,
        float tick
    )
    {
        if (form == null || contextStack == null || modifier == null)
        {
            return;
        }

        bakePlayheadIntoDefaults(modifier, maps, keyframeContext, tick);
        stripIncompatibleReplayBindings(form, modifier, maps);

        if (contextStack.findByInstanceId(modifier.instanceId.get()) != null)
        {
            contextStack.removeModifier(modifier);
        }

        if (form.modifiers.findByInstanceId(modifier.instanceId.get()) == null)
        {
            form.modifiers.addModifier(modifier);
        }
    }

    /**
     * Removes film-only / unresolved Replay bindings (e.g. {@code bodyYaw}) and
     * drops their {@code replay/&lt;bindingId&gt;/…} companion channels from
     * {@code maps}. Drag ownership transfer does not call this.
     */
    public static void stripIncompatibleReplayBindings(
        Form form,
        Modifier modifier,
        ModifierKeyframeMaps maps
    )
    {
        if (form == null || modifier == null || modifier.replayBindings.size() == 0)
        {
            return;
        }

        List<ModifierReplayBinding> drop = new ArrayList<>();

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (!ModifierReplayBindingFormCompat.isCompatibleWithForm(form, binding))
            {
                drop.add(binding);
            }
        }

        if (drop.isEmpty())
        {
            return;
        }

        String instanceId = modifier.instanceId.get();

        for (ModifierReplayBinding binding : drop)
        {
            if (maps != null)
            {
                maps.removeChannelsForReplayBinding(instanceId, binding.bindingId.get());
            }

            modifier.replayBindings.removeBinding(binding);
        }
    }

    public static Modifier clonePreservingInstanceId(Modifier source)
    {
        if (source == null)
        {
            return null;
        }

        MapType data = ModifierRegistry.INSTANCE.toData(source);

        return ModifierRegistry.INSTANCE.fromData(data);
    }

    /**
     * Writes resolved playhead values into animatable {@link ValueFloat} /
     * {@link ValueBoolean} fields only. Does not mutate keyframe maps.
     */
    public static void bakePlayheadIntoDefaults(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext keyframeContext,
        float tick
    )
    {
        if (modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (type == null)
        {
            return;
        }

        ModifierKeyframeContext context = keyframeContext == null
            ? ModifierKeyframeContext.FILM_REPLAY
            : keyframeContext;

        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        for (String paramId : type.getAnimatableParams())
        {
            BaseValue value = modifier.get(paramId);
            String path = ModifierKeyframePaths.path(instanceId, bank, paramId);

            if (value instanceof ValueFloat valueFloat)
            {
                float resolved = ModifierKeyframeResolver.resolveFloat(
                    context,
                    maps,
                    path,
                    tick,
                    valueFloat.get()
                );

                valueFloat.set(resolved);
            }
            else if (value instanceof ValueBoolean valueBoolean)
            {
                boolean resolved = ModifierKeyframeResolver.resolveBoolean(
                    context,
                    maps,
                    path,
                    tick,
                    valueBoolean.get()
                );

                valueBoolean.set(resolved);
            }
        }

        bakeMaskScopeAndTargetDefaults(modifier, maps, context, tick, type);
    }

    private static void bakeMaskScopeAndTargetDefaults(
        Modifier modifier,
        ModifierKeyframeMaps maps,
        ModifierKeyframeContext context,
        float tick,
        IModifierType type
    )
    {
        String instanceId = modifier.instanceId.get();
        List<String> maskComponents = type.getAnimatableMaskComponents();
        List<String> defaults = type.getDefaultComponentMask();

        if (maskComponents != null && !maskComponents.isEmpty())
        {
            HashSet<String> selected = new HashSet<>();

            for (String componentId : maskComponents)
            {
                float weight = ModifierComponentMaskWeights.resolve(
                    context, maps, instanceId, componentId, tick, modifier.componentMask, defaults
                );

                if (weight >= 0.5F)
                {
                    selected.add(componentId);
                }
            }

            modifier.componentMask.setSelected(selected);
        }

        if (type.supportsKeyedScopeWeights())
        {
            float wForm = ModifierScopeWeights.resolveForm(
                context, maps, instanceId, tick, modifier.targetFilter
            );
            float wLimb = ModifierScopeWeights.resolveLimb(
                context, maps, instanceId, tick, modifier.targetFilter
            );
            float wReplay = ModifierScopeWeights.resolveReplay(
                context, maps, instanceId, tick, modifier.targetFilter
            );

            if (wReplay > wForm && wReplay > wLimb)
            {
                modifier.targetFilter.scope.set(ModifierScope.REPLAY.id);
            }
            else
            {
                modifier.targetFilter.scope.set(wLimb > wForm ? ModifierScope.LIMB.id : ModifierScope.FORM.id);
            }

            HashSet<String> targetSelected = new HashSet<>();
            Set<String> formTargets = modifier.targetFilter.targets.get();

            for (String limbPath : ModifierTargetWeights.collectCandidatePaths(formTargets, maps, instanceId))
            {
                float weight = ModifierTargetWeights.resolve(
                    context, maps, instanceId, limbPath, tick, formTargets
                );

                if (weight >= 0.5F)
                {
                    targetSelected.add(limbPath);
                }
            }

            modifier.targetFilter.targets.set(targetSelected);
        }
    }
}
