package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.CollectionUtils;

/**
 * Ordered rules of a {@link VariablesModifier}; index 0 runs first.
 */
public class VariableRules extends ValueList<VariableRule>
{
    public VariableRules(String id)
    {
        super(id);
    }

    public int size()
    {
        return this.list.size();
    }

    public void addRule(VariableRule rule)
    {
        if (rule == null || this.list.contains(rule))
        {
            return;
        }

        this.preNotify();

        for (VariableRule other : this.list)
        {
            if (other.ruleId.get().equals(rule.ruleId.get()))
            {
                rule.regenerateRuleId();

                break;
            }
        }

        this.add(rule);
        this.sync();
        this.postNotify();
    }

    public void removeRule(VariableRule rule)
    {
        if (rule == null || !this.list.contains(rule))
        {
            return;
        }

        this.preNotify();
        this.list.remove(rule);
        this.sync();
        this.postNotify();
    }

    public void moveRule(int from, int to)
    {
        if (from == to || !CollectionUtils.inRange(this.list, from) || !CollectionUtils.inRange(this.list, to))
        {
            return;
        }

        this.preNotify();
        this.list.add(to, this.list.remove(from));
        this.sync();
        this.postNotify();
    }

    @Override
    protected VariableRule create(String id)
    {
        return new VariableRule(id);
    }
}
