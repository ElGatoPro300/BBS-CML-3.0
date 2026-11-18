package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.cubic.animation.ActionOverlayMath;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * What the Action Overlays of a stack do to the actions of a form at a tick: the layers are read in stack order (the order of
 * the walk, whatever their place against a Trail), the ones that are muted or switched off are left out, the key of each track
 * at the tick is taken, and the result goes over the config below with {@link ActionOverlayMath}. Zero-UI, no engine types.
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

    /**
     * The config with the overlays of the stacks over it, or {@code base} itself when nothing applies (no keys, none enabled,
     * nothing marked), so the caller can keep comparing configs by identity-cheap equality.
     *
     * @param formStack    the modifiers of the form (an Overlay never lives there; kept so the order is the one of the walk)
     * @param contextStack the modifiers of the film replay or of the animation state; without it there is nothing to apply
     * @param maps         the keys of the host; without them (the form editor, a live entity) there is nothing to apply
     */
    public static ActionsConfig apply(
        ActionsConfig base,
        ModifierStack formStack,
        ModifierStack contextStack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        InstanceContext instance
    )
    {
        if (base == null || maps == null || context == null || !hasOverlay(contextStack))
        {
            return base;
        }

        List<Modifier> ordered = ModifierEvaluationOrder.merge(formStack, contextStack);

        /* The switch of an overlay can be driven by a rule: the rules of this tick are prepared as the pose walk does */
        ModifierRuleHost.prepareForInstance(maps, context, tick, ordered, instance == null ? InstanceContext.ROOT : instance);

        List<ActionsOverlay> layers = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            if (modifier instanceof OverlayActionsModifier overlay)
            {
                ActionsOverlay layer = layerOf(overlay, context, maps, tick);

                if (layer != null)
                {
                    layers.add(layer);
                }
            }
        }

        return layers.isEmpty() ? base : ActionOverlayMath.merge(base, layers);
    }

    /** What one overlay says at the tick, or {@code null} when it is muted, off, has no keys or marks nothing. */
    private static ActionsOverlay layerOf(OverlayActionsModifier overlay, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        String instanceId = overlay.instanceId.get();

        if (overlay.isMuted() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, overlay.enabled.get()))
        {
            return null;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        KeyframeChannel<ActionsOverlay> channel = OverlayActionsTrack.channelOf(maps, instanceId, bank);
        ActionsOverlay value = OverlayActionsTrack.valueAt(channel, tick);

        return value == null || value.isEmpty() ? null : value;
    }
}
