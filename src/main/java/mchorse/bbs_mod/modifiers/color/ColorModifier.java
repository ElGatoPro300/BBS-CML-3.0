package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/** What the colour modifiers share when they take part in a frame: whether they reach the form, and their keyed values. */
public abstract class ColorModifier extends Modifier
{
    /** Whether a Color Mask may point at this modifier. Masks and the alpha are not masked. */
    public boolean canBeMasked()
    {
        return true;
    }

    /**
     * What of the form being drawn this modifier colours: nothing when it is muted or its (keyed) {@code enabled} is
     * off; else the whole form (the Form scope, on the form that owns its stack) or the limbs it names (the Limb scope).
     */
    protected LimbReach reach(ColorTarget target, ModifierEnv env)
    {
        if (!this.active(env))
        {
            return LimbReach.NONE;
        }

        return LimbReach.of(this, env, target.prefix());
    }

    /** Whether the modifier takes part: it is not muted and its (keyed) {@code enabled} is on. */
    protected boolean active(ModifierEnv env)
    {
        return !this.isMuted() && ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get());
    }

    /** The limbs to write on a table entry for a reach: none (the whole form) when it covers it. */
    protected static List<String> limbsOf(LimbReach reach)
    {
        return reach.whole() ? List.of() : reach.limbs();
    }

    /** The value of a keyed parameter at the tick of this evaluation, with the Variables rules in force. */
    protected float value(ModifierEnv env, String id, float stored)
    {
        return ModifierParamResolver.resolveFloatHost(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }

    /** The image of a parameter at the tick of this evaluation (the keyed link, or the stored one). */
    protected Link link(ModifierEnv env, String id, Link stored)
    {
        return ModifierParamResolver.resolveLink(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }

    /** A text parameter at the tick as a change between the keys around it. */
    protected ModifierKeyframeResolver.StringBlend blend(ModifierEnv env, String id, String stored)
    {
        return ModifierParamResolver.resolveStringBlend(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }

    protected boolean flag(ModifierEnv env, String id, boolean stored)
    {
        return ModifierParamResolver.resolveBooleanHost(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }

    /**
     * The place this effect takes in the colour shader, judged from its stored values ({@link ColorLimitOverflow}), or {@code null}
     * when it does not run in the shader (a mask, a glow, an alpha, a luminous paint).
     */
    public ColorPassPlan.Kind shaderKind()
    {
        return null;
    }

    /** Whether the stored values of this effect change nothing: such an effect takes no place in the shader. */
    public boolean isNeutral()
    {
        return false;
    }
}
