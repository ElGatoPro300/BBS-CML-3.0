package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.resources.Link;

/**
 * Adds the result of its formula to the base values of its targets, as the Shake adds its wave ({@link FormulaMath#add}). The default
 * formula is 0, which adds nothing.
 */
public class MathModifier extends FormulaModifier
{
    public MathModifier()
    {
        super("0");
    }

    @Override
    public FormulaPoseApplier.Operation operation()
    {
        return FormulaPoseApplier.Operation.ADD;
    }

    @Override
    public Link getType()
    {
        return MathModifierType.ID;
    }
}
