package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.resources.Link;

/**
 * Adds the result of its formula to the base values of its targets, as the Shake adds its wave ({@link FormulaMath#add}). The default
 * formula is 0, which adds nothing.
 */
public class MathModifier extends FormulaModifier implements IPoseModifier
{
    public MathModifier()
    {
        super("0");
    }

    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        FormulaPoseApplier.apply(this, FormulaPoseApplier.Operation.ADD, target, env);
    }

    @Override
    public Link getType()
    {
        return MathModifierType.ID;
    }
}
