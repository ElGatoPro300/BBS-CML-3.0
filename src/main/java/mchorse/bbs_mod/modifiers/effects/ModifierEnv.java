package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

/**
 * What a modifier is given when it takes part in an evaluation, already
 * resolved for it: its own tick (the stack position and any Trail timing are
 * applied by the caller), where its keys live, the instance of the generator
 * it runs for, and the rule overrides in force. A modifier reads nothing else
 * from the consumer. Zero-UI.
 *
 * @param tick       the tick this modifier is evaluated at
 * @param keyContext which keys apply (form defaults, a film replay, a clip, ...)
 * @param maps       the keyframe maps of the host, or {@code null} without keys (form editor, live entities)
 * @param instance   the instance of the generator above the modifier ({@link InstanceContext#ROOT} when none)
 */
public record ModifierEnv(float tick, ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, InstanceContext instance)
{
    /** The rule overrides the host left for this evaluation, or {@code null}. */
    public ModifierOverrides overrides()
    {
        return this.maps == null ? null : this.maps.getEvaluationOverrides();
    }

    public ModifierEnv withTick(float other)
    {
        return new ModifierEnv(other, this.keyContext, this.maps, this.instance);
    }

    public ModifierEnv withInstance(InstanceContext other)
    {
        return new ModifierEnv(this.tick, this.keyContext, this.maps, other);
    }
}
