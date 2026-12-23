package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionOverlayMath;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * What the Action Overlays of a stack do to the actions of a form at a tick. The overlays are read in stack order (the order of
 * the walk, whatever their place against a Trail); the ones that are muted or switched off are left out. Each one, over the result
 * of the layers below it, first overrides the fields its key marks at its own time (see {@link ModifierClock}), then takes the values
 * the rules wrote for its slots ({@code limb.<slot>.<field>}, see {@link OverlayActionsVariables}) on top of that, a slot with no key
 * included. Zero-UI, no engine types.
 *
 * <p>The overlay is part of the config of the form itself, so the original solves its pose with it and the copies of a Trail or
 * an Array show it with their own delay (they replay the solved pose of the original). A copy that needs a config of its own
 * is the per-copy case of a later phase.</p>
 */
public final class OverlayActionsApplier
{
    private OverlayActionsApplier()
    {
    }

    /**
     * Whether a form owns the context stack its frame was armed with, so the Action Overlays in it are about this form. The stack of a
     * film replay belongs to the root form of the tree (a form nested as a body part is moved by it, but its actions are not), while the
     * stack of an animation state belongs to the form the state is on, at any depth.
     *
     * @param nested whether the form is a body part of another form
     */
    public static boolean ownsStack(ModifierKeyframeContext context, boolean nested)
    {
        return context == ModifierKeyframeContext.ANIMATION_STATE || !nested;
    }

    /** Whether a stack holds any Action Overlay at all (cheap: lets a form without one skip the rest). */
    public static boolean hasOverlay(ModifierStack stack)
    {
        if (stack == null)
        {
            return false;
        }

        for (Modifier modifier : stack.getList())
        {
            if (modifier instanceof OverlayActionsModifier)
            {
                return true;
            }
        }

        return false;
    }

    /** The same, for hosts that have no animations to name (the rules cannot change the animation then). */
    public static ActionsConfig apply(
        ActionsConfig base,
        Form form,
        ModifierStack contextStack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        InstanceContext instance
    )
    {
        return apply(base, form, contextStack, context, maps, tick, instance, List::of);
    }

    /**
     * The config with the overlays of the stacks over it, or {@code base} itself when nothing applies (no keys, none enabled,
     * nothing marked, no rule), so the caller can keep comparing configs cheaply.
     *
     * <p>Each overlay is read at the time the other modifiers of the stack are: a rule on its {@code time}, then the Steps before it.
     * The times a generator gives to the modifiers of a copy are left out on purpose: a copy replays the pose of the original, so its
     * actions are the ones the original had then.</p>
     *
     * @param form         the form the actions are of; its stacks give the order (an Overlay never lives in them)
     * @param contextStack the modifiers of the film replay or of the animation state; without it there is nothing to apply
     * @param maps         the keys of the host; without them (the form editor, a live entity) there is nothing to apply
     * @param animations   the animations of the model sorted by name, read only when a rule needs them (index 1 is the first)
     */
    public static ActionsConfig apply(
        ActionsConfig base,
        Form form,
        ModifierStack contextStack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        InstanceContext instance,
        Supplier<List<String>> animations
    )
    {
        if (base == null || maps == null || context == null || !hasOverlay(contextStack))
        {
            return base;
        }

        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, contextStack);
        ModifierEnv env = new ModifierEnv(tick, context, maps, instance == null ? InstanceContext.ROOT : instance);

        /* The switch and the values of an overlay can be driven by a rule: the rules of this tick are prepared as the pose walk does */
        ModifierRuleHost.prepareForInstance(maps, context, tick, ordered, env.instance());

        ModifierClock clock = new ModifierClock(env, null, ModifierStackWalk.timeOrder(form, contextStack), TimeTarget.MODIFIER);
        ActionsConfig result = null;

        for (Modifier modifier : ordered)
        {
            if (!(modifier instanceof OverlayActionsModifier overlay))
            {
                continue;
            }

            float own = clock.tickOf(overlay);

            if (!isActive(overlay, context, maps, own))
            {
                continue;
            }

            ActionsOverlay layer = layerOf(overlay, maps, own);
            List<LimbVariableId> rules = rulesOf(overlay, maps);

            if (layer == null && rules.isEmpty())
            {
                continue;
            }

            if (result == null)
            {
                result = new ActionsConfig();
                result.copy(base);
            }

            if (layer != null)
            {
                ActionOverlayMath.mergeInto(result, layer);
            }

            applyRules(result, overlay, rules, maps.getEvaluationOverrides(), animations);
        }

        return result == null ? base : result;
    }

    private static boolean isActive(OverlayActionsModifier overlay, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return !overlay.isMuted() && ModifierParamResolver.resolveBooleanHost(context, maps, overlay.instanceId.get(), "enabled", tick, overlay.enabled.get());
    }

    /** What the key of the track says at the tick, or {@code null} when there is none or it marks nothing. */
    private static ActionsOverlay layerOf(OverlayActionsModifier overlay, ModifierKeyframeMaps maps, float tick)
    {
        String instanceId = overlay.instanceId.get();
        KeyframeChannel<ActionsOverlay> channel = OverlayActionsTrack.channelOf(maps, instanceId);
        ActionsOverlay value = OverlayActionsTrack.valueAt(channel, tick);

        return value == null || value.isEmpty() ? null : value;
    }

    /** The per-slot variables the rules wrote for this overlay at this tick; empty without rules. */
    private static List<LimbVariableId> rulesOf(OverlayActionsModifier overlay, ModifierKeyframeMaps maps)
    {
        ModifierOverrides overrides = maps.getEvaluationOverrides();

        if (overrides == null || overrides.isEmpty())
        {
            return List.of();
        }

        List<LimbVariableId> rules = new ArrayList<>();

        for (String id : overrides.ids(overlay.instanceId.get(), ""))
        {
            LimbVariableId parsed = OverlayActionsVariables.SLOT.parse(id);

            /* The slots belong to the owner form: a body-part chain or the base of the form is not an action */
            if (parsed != null && parsed.chain().isEmpty() && !parsed.isSelf())
            {
                rules.add(parsed);
            }
        }

        return rules;
    }

    /** Writes the values of the rules over the slots, each on top of what the slot has now (the layers below and the key). */
    private static void applyRules(
        ActionsConfig result, OverlayActionsModifier overlay, List<LimbVariableId> rules, ModifierOverrides overrides, Supplier<List<String>> animations
    )
    {
        if (rules.isEmpty())
        {
            return;
        }

        List<String> names = null;

        for (LimbVariableId rule : rules)
        {
            ExposedVariable variable = OverlayActionsVariables.SLOT.find(rule.id());

            if (variable == null)
            {
                continue;
            }

            if (names == null)
            {
                names = animations.get();
            }

            /* A slot the layers below do not list is the default one of its role */
            ActionConfig config = result.getConfig(rule.bone()).copy();
            double current = ActionOverlayMath.read(config, rule.param(), names);

            ActionOverlayMath.write(config, rule.param(), overrides.apply(overlay.instanceId.get(), rule.id(), variable.type(), current), names);
            result.actions.put(rule.bone(), config);
        }
    }
}
