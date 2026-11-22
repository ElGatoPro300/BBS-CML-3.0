package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.types.variables.ModifierFormulaRuntime;
import mchorse.bbs_mod.resources.Link;

/**
 * Replaces the base values of its targets with the result of its formula, mixed by the weight (the envelope and the scope): 0 keeps
 * the base, 1 is the formula ({@link FormulaMath#replace}). The default formula is {@code var.value}, the base value itself, which
 * replaces every component with what it already has.
 *
 * <p>After a Trail there is no base to replace: the modifiers after a generator are walked onto an empty pose (and the form
 * transform onto the frame of the group) and reduced to deltas that go on top of every copy, so a Replace there sets the value
 * <em>relative to the identity</em> (translate and rotate are added, scale is multiplied) and {@code var.value} reads the identity.
 * Before a Trail it is exact, inside the copied form.</p>
 */
public class ReplaceModifier extends FormulaModifier implements IPoseModifier
{
    public ReplaceModifier()
    {
        super(ModifierFormulaRuntime.BASE);
    }

    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        FormulaPoseApplier.apply(this, FormulaPoseApplier.Operation.REPLACE, target, env);
    }

    @Override
    public Link getType()
    {
        return ReplaceModifierType.ID;
    }
}
