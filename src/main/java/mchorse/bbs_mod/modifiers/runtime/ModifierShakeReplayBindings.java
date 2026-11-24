package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPhaseExtras;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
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
 * Evaluates {@link ShakeModifier} replay bindings onto poses, form properties, and numeric tracks
 * for {@link ModifierReplayOverlay}.
 */
final class ModifierShakeReplayBindings
{
    private ModifierShakeReplayBindings()
    {}

    static void applyPoseBindings(
        Pose pose,
        ShakeModifier shake,
        ModifierReplayShakeSample sample,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        String hostPath
    )
    {
        if (pose == null || shake == null || sample == null || pose.transforms.isEmpty())
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        List<String> defaults = ModifierReplayOverlay.poseMaskDefaults(shake);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.POSE_TRACK)
            {
                continue;
            }

            if (!ModifierReplayOverlay.matchesPoseTargetPath(binding.targetPath.get(), hostPath))
            {
                continue;
            }

            Set<String> bones = binding.bones.get();

            if (bones == null || bones.isEmpty())
            {
                continue;
            }

            ToDoubleFunction<String> maskWeights = ModifierReplayOverlay.poseMaskWeights(
                binding, context, maps, instanceId, bank, tick, defaults
            );
            String bindingId = binding.bindingId.get();

            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                String bone = entry.getKey();

                if (!bones.contains(bone))
                {
                    continue;
                }

                float boneW = ModifierReplayOverlay.resolveBoneWeight(binding, context, maps, instanceId, bank, tick, bone);
                float scale = sample.strength * boneW;

                if (scale <= ModifierReplayOverlay.APPLY_EPSILON)
                {
                    continue;
                }

                float phaseExtra = ModifierPhaseExtras.resolvePoseBoneExtra(
                    context, maps, instanceId, bindingId, bone, tick
                );
                ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);

                ModifierTransformShakeApply.apply(
                    entry.getValue(),
                    maskWeights,
                    local.dx * scale,
                    local.dy * scale,
                    local.dz * scale
                );
            }
        }
    }

    static void applyShakeProperties(ShakeModifier shake, Form form, ModifierEnv env)
    {
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(shake, context, maps, tick);

        if (sample == null)
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            ModifierReplayBindingKind kind = binding.getKind();

            if (kind != ModifierReplayBindingKind.NUMERIC_TRACK
                && kind != ModifierReplayBindingKind.FORM_VALUE)
            {
                /* Pose bindings apply via ModifierPosePlayback. */
                continue;
            }

            applyNumericBinding(form, binding, sample, context, maps, instanceId, bank, tick);
        }
    }

    static double shakeTrackDelta(ShakeModifier shake, String trackId, ModifierEnv env)
    {
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        double total = 0D;
        ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(shake, context, maps, tick);

        if (sample == null)
        {
            return 0D;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.NUMERIC_TRACK)
            {
                continue;
            }

            if (!trackId.equals(binding.targetPath.get()))
            {
                continue;
            }

            Set<String> selected = binding.channels.get();

            if (selected == null || selected.isEmpty())
            {
                continue;
            }

            if (!selected.contains(KeyframeOverlayChannels.SCALAR) && !selected.contains(trackId))
            {
                continue;
            }

            String weightChannel = selected.contains(KeyframeOverlayChannels.SCALAR)
                ? KeyframeOverlayChannels.SCALAR
                : trackId;
            float weight = ModifierReplayOverlay.resolveChannelWeight(
                binding, context, maps, instanceId, bank, tick, weightChannel
            );

            if (weight <= ModifierReplayOverlay.APPLY_EPSILON)
            {
                continue;
            }

            float phaseExtra = ModifierPhaseExtras.resolveBinding(
                context, maps, instanceId, binding.bindingId.get(), tick
            );
            ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);

            total += ModifierChannelOverlay.scaledDelta(
                local.scalarWave(), local.strength, weight
            );
        }

        return total;
    }

    @SuppressWarnings("rawtypes")
    private static void applyNumericBinding(
        Form form,
        ModifierReplayBinding binding,
        ModifierReplayShakeSample sample,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick
    )
    {
        String path = binding.targetPath.get();

        if (path == null || path.isEmpty())
        {
            return;
        }

        BaseValueBasic property = FormPropertyPaths.getProperty(form, path);

        if (property == null)
        {
            return;
        }

        IOverlayChannelProvider provider = KeyframeFactories.resolveOverlayProvider(property);

        if (provider == null || !provider.supportsKeyframeOverlay())
        {
            return;
        }

        /* FORM_DEFAULTS: always overlay from stored value so runtime does not
         * accumulate across frames. Film/state already refresh runtime via
         * FormProperties.applyProperties before this hook. */
        Object runtime = context == ModifierKeyframeContext.FORM_DEFAULTS
            ? property.getOriginalValue()
            : property.get();

        if (runtime == null)
        {
            return;
        }

        Set<String> selected = binding.channels.get();

        if (selected == null || selected.isEmpty())
        {
            return;
        }

        boolean allKeys = selected.contains(KeyframeOverlayChannels.SCALAR);
        float phaseExtra = ModifierPhaseExtras.resolveBinding(
            context, maps, instanceId, binding.bindingId.get(), tick
        );
        ModifierReplayShakeSample local = sample.withPhaseExtra(phaseExtra);
        Object next = ModifierChannelOverlay.applyShakeChannels(
            provider,
            runtime,
            selected,
            local,
            (channelId) -> ModifierReplayOverlay.resolveChannelWeight(
                binding,
                context,
                maps,
                instanceId,
                bank,
                tick,
                allKeys ? KeyframeOverlayChannels.SCALAR : channelId
            )
        );

        if (next != null && !Objects.equals(runtime, next))
        {
            property.setRuntimeValue(next);
        }
    }
}
