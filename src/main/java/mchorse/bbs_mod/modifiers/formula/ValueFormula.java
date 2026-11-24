package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The formula of a Math or Replace modifier: a keyed text. The stored text is what a host without keys (the form editor, a live form)
 * evaluates and what a new key starts from; where the host has keys, they rule.
 */
public class ValueFormula extends BaseKeyframeFactoryValue<String>
{
    public ValueFormula(String id, String value)
    {
        super(id, KeyframeFactories.FORMULA, value);
    }

    @Override
    public String toString()
    {
        return this.value;
    }
}
