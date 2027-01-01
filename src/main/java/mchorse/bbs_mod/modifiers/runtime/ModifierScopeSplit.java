package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;

/**
 * The animatable scope of a modifier that contributes to a table (a Glint, a Material): with no keys (the form editor) it
 * reaches what its stored scope says; otherwise the form and the limbs each have a weight, and each part whose weight is above
 * the epsilon is visited with it. Pure Java.
 */
public final class ModifierScopeSplit
{
    /** Receives one part the modifier reaches, with its weight ({@code NaN} for the stored scope, which has none). */
    @FunctionalInterface
    public interface Visitor
    {
        void visit(LimbReach reach, float weight);
    }

    private ModifierScopeSplit()
    {}

    public static void forEach(Modifier modifier, ModifierEnv env, String prefix, Visitor visitor)
    {
        /* A host with no keys (the form editor) reads the scope that is stored */
        if (env.maps() == null || env.keyContext() == ModifierKeyframeContext.FORM_DEFAULTS)
        {
            for (LimbReach.Part part : LimbReach.parts(modifier, env, prefix))
            {
                visitor.visit(part.reach(), part.weight() == 1F ? Float.NaN : part.weight());
            }

            return;
        }

        /* The scope is animatable, as in the Shake: the form and the limbs each have a weight (the stored scope when nothing is
         * keyed), and a modifier with both weights reaches the form and its limbs, each in proportion */
        float epsilon = ModifierScopeWeights.applyEpsilon();
        String id = modifier.instanceId.get();
        float form = ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), id, env.tick(), modifier.targetFilter);
        float limb = ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), id, env.tick(), modifier.targetFilter);

        if (form > epsilon)
        {
            visitor.visit(LimbReach.of(modifier, env, prefix, ModifierScope.FORM), form);
        }

        if (limb > epsilon)
        {
            for (LimbReach.Part part : LimbReach.parts(modifier, env, prefix, ModifierScope.LIMB))
            {
                visitor.visit(part.reach(), limb * part.weight());
            }
        }
    }
}
