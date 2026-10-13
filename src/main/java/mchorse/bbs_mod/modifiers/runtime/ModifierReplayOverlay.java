package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Additive Replay/Properties overlays for Shake (and future types via the same
 * hooks). Never writes keyframes — mutates runtime / pose copies only.
 */
public final class ModifierReplayOverlay
{
    public static final float APPLY_EPSILON = 1.0E-5F;
    public static final float BOOL_THRESHOLD = 0.5F;

    private ModifierReplayOverlay()
    {
    }

    /**
     * After form properties are applied for this tick, overlay numeric / shape-key
     * / bool / int Replay bindings onto runtime values.
     */
    public static void applyPropertyOverlays(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return;
        }

        int[] stackIndex = new int[] {0};

        walkPropertyStack(form, form.modifiers, null, context, maps, tick, stackIndex);
        walkPropertyStack(form, contextModifiers, form.modifiers, context, maps, tick, stackIndex);

        for (BodyPart part : form.parts.getAllTyped())
        {
            applyPropertyOverlays(part.getForm(), context, maps, tick, contextModifiers);
        }
    }

    /**
     * Pose-track Replay bindings onto an ephemeral pose copy (shared mask for
     * all selected bones; multi-binding additive).
     */
    public static void applyPoseBindings(
        Pose pose,
        ShakeModifier shake,
        ModifierReplayShakeSample sample,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        if (pose == null || shake == null || sample == null || pose.transforms.isEmpty())
        {
            return;
        }

        if (shake.targetFilter.getScope() != ModifierScope.REPLAY)
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        List<String> defaults = poseMaskDefaults(shake);

        for (ModifierReplayBinding binding : shake.replayBindings.getAllTyped())
        {
            if (binding.getKind() != ModifierReplayBindingKind.POSE_TRACK)
            {
                continue;
            }

            if (!matchesPoseTargetPath(binding.targetPath.get()))
            {
                continue;
            }

            Set<String> bones = binding.bones.get();

            if (bones == null || bones.isEmpty())
            {
                continue;
            }

            ToDoubleFunction<String> maskWeights = poseMaskWeights(
                binding, context, maps, instanceId, bank, tick, defaults
            );

            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                String bone = entry.getKey();

                if (!bones.contains(bone))
                {
                    continue;
                }

                float boneW = resolveBoneWeight(binding, context, maps, instanceId, bank, tick, bone);
                float scale = sample.strength * boneW;

                if (scale <= APPLY_EPSILON)
                {
                    continue;
                }

                ModifierTransformShakeApply.apply(
                    entry.getValue(),
                    maskWeights,
                    sample.dx * scale,
                    sample.dy * scale,
                    sample.dz * scale
                );
            }
        }
    }

    private static void walkPropertyStack(
        Form form,
        ModifierStack stack,
        ModifierStack skipIfAlsoIn,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        int[] stackIndex
    )
    {
        if (stack == null || stack.size() == 0)
        {
            return;
        }

        for (Modifier modifier : stack.getAllTyped())
        {
            if (skipIfAlsoIn != null && skipIfAlsoIn.findByInstanceId(modifier.instanceId.get()) != null)
            {
                continue;
            }

            int index = stackIndex[0]++;

            if (!(modifier instanceof ShakeModifier shake))
            {
                continue;
            }

            if (shake.targetFilter.getScope() != ModifierScope.REPLAY)
            {
                continue;
            }

            ModifierReplayShakeSample sample = ModifierReplayShakeSample.resolve(
                shake, context, maps, tick, index
            );

            if (sample == null)
            {
                continue;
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
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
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

        BaseValueBasic property = FormUtils.getProperty(form, path);

        if (property == null)
        {
            return;
        }

        /* FORM_DEFAULTS: always overlay from stored value so runtime does not
         * accumulate across frames. Film/state already refresh runtime via
         * FormProperties.applyProperties before this hook. */
        Object runtime = context == ModifierKeyframeContext.FORM_DEFAULTS
            ? property.getOriginalValue()
            : property.get();

        if (runtime instanceof ShapeKeys shapeKeys)
        {
            ShapeKeys copy = shapeKeys.copy();
            boolean changed = false;
            Set<String> channelIds = binding.channels.get();
            boolean allKeys = channelIds != null && channelIds.contains("*");
            Iterable<String> ids = allKeys ? copy.shapeKeys.keySet() : channelIds;

            if (ids != null)
            {
                for (String channelId : ids)
                {
                    if (channelId == null || channelId.isEmpty() || "*".equals(channelId))
                    {
                        continue;
                    }

                    float weight = resolveChannelWeight(
                        binding, context, maps, instanceId, bank, tick,
                        allKeys ? "*" : channelId
                    );

                    if (weight <= APPLY_EPSILON)
                    {
                        continue;
                    }

                    float base = copy.shapeKeys.getOrDefault(channelId, 0F);
                    float delta = sample.dx * sample.strength * weight;

                    copy.shapeKeys.put(channelId, base + delta);
                    changed = true;
                }
            }

            if (changed)
            {
                property.setRuntimeValue(copy);
            }

            return;
        }

        Set<String> channels = binding.channels.get();

        if (channels == null || channels.isEmpty())
        {
            return;
        }

        float weight = 0F;

        for (String channelId : channels)
        {
            if (channelId == null || channelId.isEmpty())
            {
                continue;
            }

            weight = Math.max(
                weight,
                resolveChannelWeight(binding, context, maps, instanceId, bank, tick, channelId)
            );
        }

        if (weight <= APPLY_EPSILON)
        {
            return;
        }

        float delta = sample.dx * sample.strength * weight;
        Object overlaid = overlayScalar(runtime, delta);

        if (overlaid != null)
        {
            property.setRuntimeValue(overlaid);
        }
    }

    private static Object overlayScalar(Object base, float delta)
    {
        if (base instanceof Float)
        {
            return ((Float) base) + delta;
        }

        if (base instanceof Double)
        {
            return ((Double) base) + delta;
        }

        if (base instanceof Integer)
        {
            return Math.round(((Integer) base) + delta);
        }

        if (base instanceof Long)
        {
            return (long) Math.round(((Long) base) + delta);
        }

        if (base instanceof Boolean)
        {
            float v = ((Boolean) base) ? 1F : 0F;

            return (v + delta) >= BOOL_THRESHOLD;
        }

        return null;
    }

    private static float resolveChannelWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        String channelId
    )
    {
        if (!binding.channels.get().contains(channelId) && !binding.channels.get().contains("*"))
        {
            return 0F;
        }

        String path = ModifierKeyframePaths.replayChannelPath(instanceId, bank, binding.bindingId.get(), channelId);

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);
    }

    private static float resolveBoneWeight(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        String bone
    )
    {
        String path = ModifierKeyframePaths.replayBonePath(
            instanceId, bank, binding.bindingId.get(), bone
        );

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);
    }

    private static ToDoubleFunction<String> poseMaskWeights(
        ModifierReplayBinding binding,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        List<String> defaults
    )
    {
        Set<String> selected = binding.channels.get();
        Set<String> effective = selected == null || selected.isEmpty()
            ? Set.copyOf(defaults)
            : selected;

        return (componentId) ->
        {
            if (componentId == null || !effective.contains(componentId))
            {
                return 0D;
            }

            String path = ModifierKeyframePaths.replayMaskPath(
                instanceId, bank, binding.bindingId.get(), componentId
            );

            return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 1F);
        };
    }

    private static List<String> poseMaskDefaults(ShakeModifier shake)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(shake.getType());

        return type == null
            ? ModifierTransformComponent.SHAKE_DEFAULT_IDS
            : type.getDefaultComponentMask();
    }

    public static boolean matchesPoseTargetPath(String path)
    {
        if (path == null || path.isEmpty())
        {
            return true;
        }

        return "pose".equals(path)
            || "pose_overlay".equals(path)
            || path.endsWith("/pose")
            || path.endsWith("/pose_overlay");
    }
}
