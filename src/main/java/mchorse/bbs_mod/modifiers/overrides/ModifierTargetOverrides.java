package mchorse.bbs_mod.modifiers.overrides;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

/**
 * Variables Rules reach for the values a modifier reads per target: the extra of a
 * parameter on a limb or on a Replay binding, the scope weights, the weights of a
 * binding's channels, bones and mask components, and the component mask. Each value
 * starts from what the keyframes give and the rules of the host decide on top, as for
 * the basic parameters. Weights are clamped to 0..1 once a rule touches them, so a
 * value without rules is the one the keyframes gave. Zero-UI.
 *
 * <p>Ids (the name a rule targets, formula {@code var.<id>}):</p>
 * <ul>
 *   <li>{@code [bp.<uid>.]* limb.<bone>.<param>}: extra of a parameter on a limb</li>
 *   <li>{@code binding.<id>.<param>} and {@code binding.<id>.bone.<bone>.<param>}: extra on a Replay binding</li>
 *   <li>{@code weight.form}, {@code weight.limb}, {@code weight.replay}: scope weights</li>
 *   <li>{@code binding.<id>.weight.channel.<channel>}, {@code ...weight.bone.<bone>}, {@code ...weight.mask.<component>}:
 *       weights of a Replay binding</li>
 *   <li>{@code mask.<component>}: component mask</li>
 * </ul>
 */
public final class ModifierTargetOverrides
{
    public static final String WEIGHT_FORM = "weight.form";
    public static final String WEIGHT_LIMB = "weight.limb";
    public static final String WEIGHT_REPLAY = "weight.replay";

    private static final String BINDING = "binding.";
    private static final String MASK = "mask.";

    private ModifierTargetOverrides()
    {
    }

    /** Id of the extra of {@code param} on the limb at {@code limbPath}, or {@code null} when it is not a limb path. */
    public static String limbId(String limbPath, String param)
    {
        LimbTarget target = LimbTarget.parse(limbPath);

        if (target == null)
        {
            return null;
        }

        return LimbVariableId.id(target.getChain(), target.isSelf() ? LimbVariableId.SELF : target.getBone(), param);
    }

    public static String bindingId(String bindingId, String param)
    {
        return BINDING + bindingId + "." + param;
    }

    public static String bindingBoneId(String bindingId, String bone, String param)
    {
        return BINDING + bindingId + ".bone." + bone + "." + param;
    }

    public static String channelWeightId(String bindingId, String channelId)
    {
        return BINDING + bindingId + ".weight.channel." + channelId;
    }

    public static String boneWeightId(String bindingId, String bone)
    {
        return BINDING + bindingId + ".weight.bone." + bone;
    }

    public static String maskWeightId(String bindingId, String componentId)
    {
        return BINDING + bindingId + ".weight.mask." + componentId;
    }

    public static String componentMaskId(String componentId)
    {
        return MASK + componentId;
    }

    /** The extra of a parameter on a limb: the keyed value, then the rules. */
    public static float applyLimb(ModifierKeyframeMaps maps, String instanceId, String limbPath, String param, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, limbId(limbPath, param), keyed, false);
    }

    /** The extra of a parameter on a Replay binding (or on one of its bones when {@code bone} is not empty). */
    public static float applyBinding(ModifierKeyframeMaps maps, String instanceId, String bindingId, String bone, String param, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        if (overrides == null)
        {
            return keyed;
        }

        String id = bone == null || bone.isEmpty() ? bindingId(bindingId, param) : bindingBoneId(bindingId, bone, param);

        return apply(overrides, instanceId, id, keyed, false);
    }

    /** A weight (0..1) with a fixed id, e.g. {@link #WEIGHT_FORM}; the id is built only when rules exist. */
    public static float applyWeight(ModifierKeyframeMaps maps, String instanceId, String id, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, id, keyed, true);
    }

    public static float applyChannelWeight(ModifierKeyframeMaps maps, String instanceId, String bindingId, String channelId, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, channelWeightId(bindingId, channelId), keyed, true);
    }

    public static float applyBoneWeight(ModifierKeyframeMaps maps, String instanceId, String bindingId, String bone, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, boneWeightId(bindingId, bone), keyed, true);
    }

    public static float applyMaskWeight(ModifierKeyframeMaps maps, String instanceId, String bindingId, String componentId, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, maskWeightId(bindingId, componentId), keyed, true);
    }

    public static float applyComponentMask(ModifierKeyframeMaps maps, String instanceId, String componentId, float keyed)
    {
        ModifierOverrides overrides = active(maps);

        return overrides == null ? keyed : apply(overrides, instanceId, componentMaskId(componentId), keyed, true);
    }

    /** The rules of the host evaluation, or {@code null} when there are none (the common case: nothing is built). */
    private static ModifierOverrides active(ModifierKeyframeMaps maps)
    {
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        return overrides == null || overrides.isEmpty() ? null : overrides;
    }

    private static float apply(ModifierOverrides overrides, String instanceId, String id, float keyed, boolean weight)
    {
        if (id == null || !overrides.has(instanceId, id))
        {
            return keyed;
        }

        float value = (float) overrides.apply(instanceId, id, ValueType.FLOAT, keyed);

        return weight ? Math.max(0F, Math.min(1F, value)) : value;
    }
}
