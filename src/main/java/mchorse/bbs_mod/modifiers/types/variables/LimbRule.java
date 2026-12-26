package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;

import java.util.ArrayList;
import java.util.List;

/**
 * A rule that gives a limb of a modifier the value of one variable and does nothing else: the shape {@link LimbRulesEdit} makes. A rule the author changed into
 * something more is not one. Zero-UI.
 *
 * @param owner    the Variables modifier that has the rule and the variable
 * @param limb     the target id of the limb
 * @param param    which of its values
 */
public record LimbRule(VariablesModifier owner, VariableRule rule, DeclaredVariable variable, String limb, String param)
{
    /** @return the ones of a modifier, in the order they run */
    public static List<LimbRule> of(Modifier target, List<Modifier> host)
    {
        List<LimbRule> rules = new ArrayList<>();

        for (Modifier modifier : host)
        {
            if (modifier instanceof VariablesModifier variables)
            {
                for (VariableRule rule : variables.rules.getAllTyped())
                {
                    LimbRule found = read(target, variables, rule);

                    if (found != null)
                    {
                        rules.add(found);
                    }
                }
            }
        }

        return rules;
    }

    /** @return whether a rule the author wrote writes a value of a limb, so it is already decided */
    public static boolean isByHand(Modifier target, List<Modifier> host, String limb, String param)
    {
        String id = ModifierTargetOverrides.limbId(limb, param);

        for (Modifier modifier : host)
        {
            if (modifier instanceof VariablesModifier variables)
            {
                for (VariableRule rule : variables.rules.getAllTyped())
                {
                    if (rule.targetModifier.get().equals(target.instanceId.get()) && rule.targetParam.get().equals(id) && read(target, variables, rule) == null)
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static LimbRule read(Modifier target, VariablesModifier owner, VariableRule rule)
    {
        RuleLink link = rule.targetModifier.get().equals(target.instanceId.get()) ? RuleLink.read(owner, rule, RuleShape.VALUE) : null;
        ModifierRuleTargets.LimbMatch match = link == null ? null : ModifierRuleTargets.matchLimb(target, rule.targetParam.get());
        LimbTarget limb = match == null ? null : match.id().toTarget();

        return limb == null ? null : new LimbRule(owner, rule, link.variable(), limb.format(), match.id().param());
    }

    static VariableRule create(Modifier target, String limb, String param, DeclaredVariable variable)
    {
        return RuleLink.create(target.instanceId.get(), ModifierTargetOverrides.limbId(limb, param), RuleShape.VALUE, variable);
    }

    RuleLink link()
    {
        return new RuleLink(this.owner, this.rule, this.variable);
    }
}
