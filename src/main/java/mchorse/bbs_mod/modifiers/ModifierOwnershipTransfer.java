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
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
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
        /* A locked modifier does not change owner (the padlock). */
        if (form == null || source == null || source.locked.get() || targets == null || targets.isEmpty())
        {
            return false;
        }

        String instanceId = source.instanceId.get();
        List<Modifier> formList = form.modifiers.getAllTyped();
        int sourceIndex = formList.indexOf(source);
        String nextId = sourceIndex >= 0 && sourceIndex + 1 < formList.size()
            ? formList.get(sourceIndex + 1).instanceId.get()
            : "";
        String prevId = sourceIndex > 0 ? formList.get(sourceIndex - 1).instanceId.get() : "";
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

            /* The form stack is left alone when this kind of context does not take the type: it would be lost */
            if (!target.contextStack().accepts(source))
            {
                continue;
            }

            Modifier clone = clonePreservingInstanceId(source);

            if (clone == null)
            {
                continue;
            }

            /* Same visual position: insert where the merged order has the source, anchor to its neighbours. */
            int index = contextIndexBefore(formList, target.contextStack().getAllTyped(), source);

            for (Modifier mate : target.contextStack().getAllTyped())
            {
                if (instanceId.equals(mate.runsBefore.get()))
                {
                    mate.runsBefore.set(nextId);
                }

                if (instanceId.equals(mate.runsAfter.get()))
                {
                    mate.runsAfter.set(prevId);
                }
            }

            clone.runsBefore.set(nextId);
            clone.runsAfter.set(prevId);
            target.contextStack().addModifier(index, clone);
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
        if (form == null || contextStack == null || modifier == null || modifier.locked.get() || !form.modifiers.accepts(modifier))
        {
            return;
        }

        bakePlayheadIntoDefaults(modifier, maps, keyframeContext, tick);
        stripIncompatibleReplayBindings(form, modifier, maps);

        insertIntoForm(form, contextStack, modifier);
    }

    /**
     * Moves {@code modifier} from the context stack into {@code form.modifiers}
     * at the position the merged order gives it, clearing its anchors. Values,
     * bindings and keyframes are untouched (same object, same instance id).
     */
    public static void moveContextToForm(Form form, ModifierStack contextStack, Modifier modifier)
    {
        if (form == null || contextStack == null || modifier == null || modifier.locked.get() || !form.modifiers.accepts(modifier))
        {
            return;
        }

        insertIntoForm(form, contextStack, modifier);
    }

    private static void insertIntoForm(Form form, ModifierStack contextStack, Modifier modifier)
    {
        String instanceId = modifier.instanceId.get();
        List<Modifier> formList = form.modifiers.getAllTyped();
        List<Modifier> contextList = contextStack.getAllTyped();
        int slot = ModifierEvaluationOrder.formSlot(formList, modifier);
        int own = contextList.indexOf(modifier);
        String slotFormId = slot < formList.size() ? formList.get(slot).instanceId.get() : "";

        /* Tie mates keep their side of the moved modifier. */
        for (int i = 0; i < contextList.size(); i++)
        {
            Modifier mate = contextList.get(i);

            if (mate == modifier || ModifierEvaluationOrder.formSlot(formList, mate) != slot)
            {
                continue;
            }

            if (i < own)
            {
                mate.runsBefore.set(instanceId);
            }
            else
            {
                mate.runsBefore.set(slotFormId);
                mate.runsAfter.set(instanceId);
            }
        }

        if (contextStack.findByInstanceId(instanceId) != null)
        {
            contextStack.removeModifier(modifier);
        }

        modifier.runsBefore.set("");
        modifier.runsAfter.set("");

        if (form.modifiers.findByInstanceId(instanceId) == null)
        {
            form.modifiers.addModifier(Math.min(slot, form.modifiers.size()), modifier);
        }
    }

    /** Number of context modifiers that run before {@code source} in the merged order. */
    private static int contextIndexBefore(List<Modifier> form, List<Modifier> context, Modifier source)
    {
        int count = 0;

        for (Modifier modifier : ModifierEvaluationOrder.merge(form, context))
        {
            if (modifier == source)
            {
                break;
            }

            if (context.contains(modifier))
            {
                count++;
            }
        }

        return Math.min(count, context.size());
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
