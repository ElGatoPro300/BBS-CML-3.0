package mchorse.bbs_mod.modifiers.overrides;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.resources.Link;

/**
 * Effective value of a modifier parameter or instance variable: the default,
 * then the keys, then the overrides in force ({@link ModifierOverrides}, may be
 * {@code null}). Keys stay in charge underneath: a rule that adds 0.1 to a keyed
 * parameter adds it to whatever the keys give at that tick. Zero-UI.
 *
 * <p>Enums and bools are read from float channels when keyed (rounded / non-zero,
 * held between keys by the channel's own interpolation); colors have no keyed
 * source yet and start from the default (the first color parameter wires it).</p>
 */
public final class ModifierParamResolver
{
    private ModifierParamResolver()
    {
    }

    public static float resolveFloat(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        ModifierOverrides overrides,
        String instanceId,
        String paramId,
        float tick,
        float formDefault
    )
    {
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path(maps, instanceId, paramId), tick, formDefault);

        return overrides == null ? keyed : (float) overrides.apply(instanceId, paramId, ValueType.FLOAT, keyed);
    }

    /** {@link #resolveFloat} with the overrides the host evaluation left on {@code maps}. */
    public static float resolveFloatHost(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String paramId,
        float tick,
        float formDefault
    )
    {
        return resolveFloat(
            context, maps, maps == null ? null : maps.getEvaluationOverrides(), instanceId, paramId, tick, formDefault
        );
    }

    /** {@link #resolveBoolean} with the overrides the host evaluation left on {@code maps}. */
    public static boolean resolveBooleanHost(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String paramId,
        float tick,
        boolean formDefault
    )
    {
        return resolveBoolean(
            context, maps, maps == null ? null : maps.getEvaluationOverrides(), instanceId, paramId, tick, formDefault
        );
    }

    public static int resolveInt(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        ModifierOverrides overrides,
        String instanceId,
        String paramId,
        float tick,
        int formDefault
    )
    {
        float keyed = ModifierKeyframeResolver.resolveFloat(context, maps, path(maps, instanceId, paramId), tick, formDefault);
        double value = overrides == null ? keyed : overrides.apply(instanceId, paramId, ValueType.INT, keyed);

        return (int) Math.round(value);
    }

    public static boolean resolveBoolean(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        ModifierOverrides overrides,
        String instanceId,
        String paramId,
        float tick,
        boolean formDefault
    )
    {
        boolean keyed = ModifierKeyframeResolver.resolveBoolean(
            context, maps, path(maps, instanceId, paramId), tick, formDefault
        );

        return overrides == null ? keyed : overrides.apply(instanceId, paramId, ValueType.BOOL, keyed ? 1D : 0D) != 0D;
    }

    /**
     * @param optionCount number of options (clamps the index; 0 = unknown)
     */
    public static int resolveEnum(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        ModifierOverrides overrides,
        String instanceId,
        String paramId,
        float tick,
        int formDefault,
        int optionCount
    )
    {
        double keyed = Math.round(ModifierKeyframeResolver.resolveFloat(
            context, maps, path(maps, instanceId, paramId), tick, formDefault
        ));
        double value = overrides == null
            ? keyed
            : overrides.apply(instanceId, paramId, ValueType.ENUM, keyed, optionCount);

        return (int) value;
    }

    /** The keyed link of an image parameter at the tick, or the stored one; rules do not reach it (a link is not a variable). */
    public static Link resolveLink(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String paramId,
        float tick,
        Link stored
    )
    {
        return ModifierKeyframeResolver.resolveLink(context, maps, path(maps, instanceId, paramId), tick, stored);
    }

    /** The text of a parameter at the tick: the key before it, or the stored one; rules do not reach it. */
    public static String resolveString(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String paramId,
        float tick,
        String stored
    )
    {
        return ModifierKeyframeResolver.resolveString(context, maps, path(maps, instanceId, paramId), tick, stored);
    }

    /** The text of a parameter as a change between the keys around the tick (see ModifierKeyframeResolver#resolveStringBlend); rules do not reach it. */
    public static ModifierKeyframeResolver.StringBlend resolveStringBlend(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String paramId,
        float tick,
        String stored
    )
    {
        return ModifierKeyframeResolver.resolveStringBlend(context, maps, path(maps, instanceId, paramId), tick, stored);
    }

    /** Packed ARGB: the default, then the overrides (no keyed source yet). */
    public static int resolveColor(ModifierOverrides overrides, String instanceId, String paramId, int formDefault)
    {
        return overrides == null
            ? formDefault
            : (int) (long) overrides.apply(instanceId, paramId, ValueType.COLOR, formDefault & 0xFFFFFFFFL);
    }

    /**
     * Value of an instance variable of a generator for one instance: the
     * default the generator put in the context (or the variable's own default),
     * then the overrides. Enum and color variables use their own rules.
     *
     * @param generatorInstanceId instance id of the generator that owns the variable
     */
    public static double resolveInstanceValue(
        InstanceContext context,
        ModifierOverrides overrides,
        String generatorInstanceId,
        ExposedVariable variable
    )
    {
        double base = context == null ? variable.defaultValue() : context.get(variable.id(), variable.defaultValue());

        if (overrides == null)
        {
            return base;
        }

        return overrides.apply(generatorInstanceId, variable.id(), variable.type(), base, variable.enumOptions().size());
    }

    private static String path(ModifierKeyframeMaps maps, String instanceId, String paramId)
    {
        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);

        return ModifierKeyframePaths.path(instanceId, bank, paramId);
    }
}
