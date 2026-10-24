package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;

/** What the colour modifiers share when they take part in a frame: whether they reach the form, and their keyed values. */
public abstract class ColorModifier extends Modifier
{
    /** Whether a Color Mask may point at this modifier. Masks and the alpha are not masked. */
    public boolean canBeMasked()
    {
        return true;
    }

    /**
     * Whether this modifier colours the form being drawn: it is not muted, its (keyed) {@code enabled} is on, and the
     * form is the one that owns its stack (the Form scope; the Limb scope arrives with its own phase).
     */
    protected boolean reaches(ColorTarget target, ModifierEnv env)
    {
        if (this.muted.get() || !target.prefix().isEmpty() || this.targetFilter.getScope() != ModifierScope.FORM)
        {
            return false;
        }

        return ModifierParamResolver.resolveBooleanHost(
            env.keyContext(), env.maps(), this.instanceId.get(), "enabled", env.tick(), this.enabled.get()
        );
    }

    /** The value of a keyed parameter at the tick of this evaluation, with the Variables rules in force. */
    protected float value(ModifierEnv env, String id, float stored)
    {
        return ModifierParamResolver.resolveFloatHost(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }

    protected boolean flag(ModifierEnv env, String id, boolean stored)
    {
        return ModifierParamResolver.resolveBooleanHost(env.keyContext(), env.maps(), this.instanceId.get(), id, env.tick(), stored);
    }
}
