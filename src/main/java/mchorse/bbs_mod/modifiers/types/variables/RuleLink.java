package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.overrides.OverrideOp;

/**
 * A rule that always gives its target what one variable says, as the guided menus make them. One the author changed into something more is not one. Zero-UI.
 *
 * @param owner the Variables modifier that has the rule and the variable
 */
public record RuleLink(VariablesModifier owner, VariableRule rule, DeclaredVariable variable)
{
    private static final String ALWAYS = "1";

    /** @return {@code null} when the rule does something else */
    public static RuleLink read(VariablesModifier owner, VariableRule rule, RuleShape shape)
    {
        if (rule.getMode() != RuleMode.EXPRESSION || rule.getOp() != OverrideOp.SET || rule.stop.get() || !rule.condition.get().trim().equals(ALWAYS))
        {
            return null;
        }

        DeclaredVariable variable = owner.variables.findByName(shape.read(rule.expression.get()));

        return variable == null ? null : new RuleLink(owner, rule, variable);
    }

    public static VariableRule create(String modifier, String param, RuleShape shape, DeclaredVariable variable)
    {
        VariableRule rule = new VariableRule();

        rule.mode.set(RuleMode.EXPRESSION.id);
        rule.targetModifier.set(modifier);
        rule.targetParam.set(param);
        rule.setOp(OverrideOp.SET);
        rule.condition.set(ALWAYS);
        rule.expression.set(shape.write(variable.name.get()));

        return rule;
    }
}
