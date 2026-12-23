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
 * @param framebufferBoundary whether a framebuffer form lies between the stack of the modifier and the form it is evaluated for: what that form draws is
 *                   another scene, drawn into its own target, so the Form scope with Include body parts does not go in
 * @param fade       how far in the animation state that owns the modifier is, 0 to 1 (1 for the modifiers of anything else); it is part of the
 *                   strength of the modifier ({@link mchorse.bbs_mod.modifiers.model.Modifier#strengthAt})
 */
public record ModifierEnv(float tick, ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, InstanceContext instance, boolean framebufferBoundary, float fade)
{
    public ModifierEnv(float tick, ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, InstanceContext instance)
    {
        this(tick, keyContext, maps, instance, false, 1F);
    }

    /** The rule overrides the host left for this evaluation, or {@code null}. */
    public ModifierOverrides overrides()
    {
        return this.maps == null ? null : this.maps.getEvaluationOverrides();
    }

    public ModifierEnv withTick(float other)
    {
        return new ModifierEnv(other, this.keyContext, this.maps, this.instance, this.framebufferBoundary, this.fade);
    }

    public ModifierEnv withFramebufferBoundary(boolean boundary)
    {
        return new ModifierEnv(this.tick, this.keyContext, this.maps, this.instance, boundary, this.fade);
    }

    public ModifierEnv withInstance(InstanceContext other)
    {
        return new ModifierEnv(this.tick, this.keyContext, this.maps, other, this.framebufferBoundary, this.fade);
    }

    public ModifierEnv withFade(float other)
    {
        return other == this.fade ? this : new ModifierEnv(this.tick, this.keyContext, this.maps, this.instance, this.framebufferBoundary, other);
    }
}
