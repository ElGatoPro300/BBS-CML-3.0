package mchorse.bbs_mod.modifiers.color;

import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;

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
        return LimbReach.of(this, env, target.prefix());
    }

    /** Receives a part of the form this modifier colours, with how strong it is there, 0 to 1. */
    @FunctionalInterface
    protected interface PartVisitor
    {
        void visit(LimbReach reach, float strength);
    }

    /** Every part of the form being drawn this modifier colours, with its strength: the envelope times the weight of the limbs. */
    protected void eachPart(ColorTarget target, ModifierEnv env, PartVisitor visitor)
    {
        float strength = this.strengthAt(env);

        for (LimbReach.Part part : LimbReach.parts(this, env, target.prefix()))
        {
            visitor.visit(part.reach(), part.weight() * strength);
        }
    }

    /** The limbs to write on a table entry for a reach: none (the whole form) when it covers it. */
    protected static List<String> limbsOf(LimbReach reach)
    {
        return reach.whole() ? List.of() : reach.limbs();
    }

    /**
     * What this effect is for the colour shader, judged from its stored values ({@link ColorLimitOverflow}), or {@code null}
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
