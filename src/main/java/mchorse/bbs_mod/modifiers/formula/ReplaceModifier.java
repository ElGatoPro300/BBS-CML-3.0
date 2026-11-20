package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.types.variables.ModifierFormulaRuntime;
import mchorse.bbs_mod.resources.Link;

/**
 * Replaces the base values of its targets with the result of its formula, mixed by the weight (the envelope and the scope): 0 keeps
 * the base, 1 is the formula ({@link FormulaMath#replace}). The default formula is {@code var.value}, the base value itself, which
 * replaces every component with what it already has.
 */
public class ReplaceModifier extends FormulaModifier
{
    public ReplaceModifier()
    {
        super(ModifierFormulaRuntime.BASE);
    }

    @Override
    public Link getType()
    {
        return ReplaceModifierType.ID;
    }
}
