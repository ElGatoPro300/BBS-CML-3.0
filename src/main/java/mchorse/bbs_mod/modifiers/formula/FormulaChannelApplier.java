package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.FormulaPoseApplier.Operation;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierClipBindingEligibility;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierChannelOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.Set;

/**
 * What a Math or Replace modifier does to the numeric channels it is bound to: the numeric tracks of a replay (position, angles,
 * sticks) and the numeric tracks of a clip. Each walk folds the value through the stack in stack order, so a Replace after an addition
 * hides it and an addition after a Replace adds to the replaced value. The pose and property bindings are in {@link FormulaBindingApplier}.
 *
 * <p>A binding has one weight per channel (keyed, with rules); the strength of the modifier is the envelope times the weight of the
 * scope. Math adds {@code value x strength x weight}; Replace mixes from the base to the value by {@code strength x weight}.</p>
 */
public final class FormulaChannelApplier
{
    private FormulaChannelApplier()
    {
    }

    /**
     * The envelope (zero when the modifier is muted or off) times the strength of the scope of the walk; {@code 0} when it applies
     * to nothing. {@code scope} is the scope the walk belongs to: a replay walk reads the replay weight, a clip walk takes 1 for a
     * modifier of the clip scope and 0 for any other.
     */
    public static float strength(FormulaModifier modifier, ModifierEnv env, ModifierScope scope)
    {
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        String instanceId = modifier.instanceId.get();

        if (modifier.isMuted() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, modifier.enabled.get()))
        {
            return 0F;
        }

        if (scope == ModifierScope.CLIP && modifier.targetFilter.getScope() != ModifierScope.CLIP)
        {
            return 0F;
        }

        float envelope = Math.min(1F, ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "envelope", tick, modifier.envelope.get()));

        if (envelope <= 0F)
        {
            return 0F;
        }

        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        float strength = envelope * ModifierChannelOverlay.resolveScopeStrengthMul(context, maps, instanceId, bank, tick, modifier.targetFilter);

        return strength <= ModifierChannelOverlay.APPLY_EPSILON ? 0F : strength;
    }

    /** One component: Math adds the value, Replace mixes the base toward it. {@code scale} is strength x weight. */
    public static double combine(Operation operation, double base, FormulaEvaluation evaluation, int axis, double scale)
    {
        if (operation == Operation.ADD)
        {
            return base + evaluation.value(axis, 0D) * scale;
        }

        double mix = Math.max(0D, Math.min(1D, scale));

        return base + (evaluation.value(axis, base) - base) * mix;
    }

    /** The axis of the formula that a channel reads: x, y and z are the first three values, any other channel the first. */
    public static int axisOf(String channelId)
    {
        if (channelId == null)
        {
            return 0;
        }

        if (channelId.equals("y") || channelId.endsWith("_y"))
        {
            return 1;
        }

        return channelId.equals("z") || channelId.endsWith("_z") ? 2 : 0;
    }

    /** The value of a numeric replay track after this modifier (its numeric-track bindings aimed at the track). */
    public static double applyReplayTrack(FormulaModifier modifier, String trackId, double value, ModifierEnv env)
    {
        if (modifier.replayBindings.getAllTyped().isEmpty())
        {
            return value;
        }

        float strength = strength(modifier, env, ModifierScope.REPLAY);

        if (strength <= 0F)
        {
            return value;
        }

        ModifierKeyframeMaps maps = env.maps();
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        FormulaEvaluation evaluation = null;
        double current = value;

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.NUMERIC_TRACK || !trackId.equals(binding.targetPath.get()))
            {
                continue;
            }

            String channel = selectedChannel(binding.channels.get(), trackId);

            if (channel == null)
            {
                continue;
            }

            float weight = ModifierReplayOverlay.resolveChannelWeight(binding, env.keyContext(), maps, instanceId, bank, env.tick(), channel);

            if (weight <= ModifierChannelOverlay.APPLY_EPSILON)
            {
                continue;
            }

            evaluation = evaluation == null ? modifier.evaluation(env) : evaluation;
            current = combine(modifier.operation(), current, evaluation, axisOf(trackId), strength * weight);
        }

        return current;
    }

    /** The value of a numeric channel of a clip after this modifier (its clip-track bindings aimed at it; Clip scope only). */
    public static double applyClipTrack(FormulaModifier modifier, String clipUid, String trackId, double value, ModifierEnv env)
    {
        float strength = strength(modifier, env, ModifierScope.CLIP);

        if (strength <= 0F)
        {
            return value;
        }

        ModifierKeyframeMaps maps = env.maps();
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        FormulaEvaluation evaluation = null;
        double current = value;

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.CLIP_NUMERIC_TRACK
                || !clipUid.equals(binding.clipId.get())
                || !ModifierClipBindingEligibility.matchesTrack(binding.targetPath.get(), trackId))
            {
                continue;
            }

            String channel = selectedChannel(binding.channels.get(), trackId);

            if (channel == null)
            {
                continue;
            }

            float weight = ModifierClipOverlay.resolveChannelWeight(binding, maps, instanceId, bank, env.tick(), channel);

            if (weight <= ModifierChannelOverlay.APPLY_EPSILON)
            {
                continue;
            }

            evaluation = evaluation == null ? modifier.evaluation(env) : evaluation;
            current = combine(modifier.operation(), current, evaluation, axisOf(trackId), strength * weight);
        }

        return current;
    }

    /** The channel whose weight a scalar binding reads: {@code *} when the binding selects all, the track when it selects it, else none. */
    private static String selectedChannel(Set<String> selected, String trackId)
    {
        if (selected == null || selected.isEmpty())
        {
            return null;
        }

        if (selected.contains(KeyframeOverlayChannels.SCALAR))
        {
            return KeyframeOverlayChannels.SCALAR;
        }

        return selected.contains(trackId) ? trackId : null;
    }
}
