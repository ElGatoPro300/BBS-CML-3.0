package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.FormulaPoseApplier.Operation;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierChannelOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * What a Math or Replace modifier does to the replay bindings that are not a plain numeric track: the pose-track bindings (the bones
 * of a pose, with the mask of components of the binding) and the form-value and numeric-property bindings (any property with an
 * overlay provider). Same weights as the Shake's bindings: the keyed weight of the bone, of the component and of the channel, times
 * the strength of the modifier ({@link FormulaChannelApplier#strength}).
 */
public final class FormulaBindingApplier
{
    private FormulaBindingApplier()
    {
    }

    /** The pose-track bindings of the modifier onto an ephemeral pose; {@code hostPath} is the path from the stack owner to the form of the pose. */
    public static void applyPose(FormulaModifier modifier, Operation operation, Pose pose, String hostPath, ModifierEnv env)
    {
        if (pose == null || pose.transforms.isEmpty() || modifier.replayBindings.getAllTyped().isEmpty())
        {
            return;
        }

        float strength = FormulaChannelApplier.strength(modifier, env, ModifierScope.REPLAY);

        if (strength <= 0F)
        {
            return;
        }

        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        List<String> defaults = ModifierReplayOverlay.poseMaskDefaults(modifier);
        FormulaEvaluation evaluation = null;

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            Set<String> bones = binding.bones.get();

            if (binding.getKind() != ModifierReplayBindingKind.POSE_TRACK
                || !ModifierReplayOverlay.matchesPoseTargetPath(binding.targetPath.get(), hostPath)
                || bones == null || bones.isEmpty())
            {
                continue;
            }

            ToDoubleFunction<String> mask = ModifierReplayOverlay.poseMaskWeights(binding, context, maps, instanceId, bank, tick, defaults);

            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                if (!bones.contains(entry.getKey()))
                {
                    continue;
                }

                float scale = strength * ModifierReplayOverlay.resolveBoneWeight(binding, context, maps, instanceId, bank, tick, entry.getKey());

                if (scale <= ModifierChannelOverlay.APPLY_EPSILON)
                {
                    continue;
                }

                evaluation = evaluation == null ? modifier.evaluation(env) : evaluation;
                FormulaPoseApplier.operate(operation, entry.getValue(), mask, evaluation, scale);
            }
        }
    }

    /** The form-value and numeric-property bindings of the modifier onto the runtime values of the form. */
    public static void applyProperties(FormulaModifier modifier, Operation operation, Form form, ModifierEnv env)
    {
        if (modifier.replayBindings.getAllTyped().isEmpty())
        {
            return;
        }

        float strength = FormulaChannelApplier.strength(modifier, env, ModifierScope.REPLAY);

        if (strength <= 0F)
        {
            return;
        }

        FormulaEvaluation evaluation = null;

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            ModifierReplayBindingKind kind = binding.getKind();

            /* The pose bindings are applied by the pose walk, the clip ones by the clip overlay */
            if (kind != ModifierReplayBindingKind.NUMERIC_TRACK && kind != ModifierReplayBindingKind.FORM_VALUE)
            {
                continue;
            }

            evaluation = evaluation == null ? modifier.evaluation(env) : evaluation;
            applyBinding(modifier, operation, form, binding, evaluation, strength, env);
        }
    }

    @SuppressWarnings("rawtypes")
    private static void applyBinding(
        FormulaModifier modifier,
        Operation operation,
        Form form,
        ModifierReplayBinding binding,
        FormulaEvaluation evaluation,
        float strength,
        ModifierEnv env
    )
    {
        String path = binding.targetPath.get();
        Set<String> selected = binding.channels.get();

        if (path == null || path.isEmpty() || selected == null || selected.isEmpty())
        {
            return;
        }

        BaseValueBasic property = FormPropertyPaths.getProperty(form, path);
        IOverlayChannelProvider provider = property == null ? null : KeyframeFactories.resolveOverlayProvider(property);

        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return;
        }

        /* FORM_DEFAULTS: always from the stored value, so the runtime does not accumulate across frames */
        Object runtime = env.keyContext() == ModifierKeyframeContext.FORM_DEFAULTS ? property.getOriginalValue() : property.get();

        if (runtime == null)
        {
            return;
        }

        ModifierKeyframeMaps maps = env.maps();
        String instanceId = modifier.instanceId.get();
        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        boolean allKeys = selected.contains(KeyframeOverlayChannels.SCALAR);
        Object current = runtime;

        for (String channelId : ModifierChannelOverlay.resolveApplyChannelIds(provider, runtime, selected))
        {
            if (channelId == null || channelId.isEmpty())
            {
                continue;
            }

            float weight = ModifierReplayOverlay.resolveChannelWeight(
                binding, env.keyContext(), maps, instanceId, bank, env.tick(), allKeys ? KeyframeOverlayChannels.SCALAR : channelId
            );

            if (weight <= ModifierChannelOverlay.APPLY_EPSILON)
            {
                continue;
            }

            float base = provider.readOverlayChannel(current, channelId);
            double next = FormulaChannelApplier.combine(operation, base, evaluation, FormulaChannelApplier.axisOf(channelId), strength * weight);
            Object written = provider.writeOverlayChannel(current, channelId, (float) next);

            current = written == null ? current : written;
        }

        if (!Objects.equals(runtime, current))
        {
            property.setRuntimeValue(current);
        }
    }
}
