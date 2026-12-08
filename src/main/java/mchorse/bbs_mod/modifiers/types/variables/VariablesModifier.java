package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;

import java.util.ArrayList;
import java.util.List;

/**
 * Driver modifier: declares variables (own tracks, keyed in the replay / state)
 * that rules and formulas read. It adds nothing to the evaluation by itself;
 * its position only orders it against other Variables modifiers. Rules arrive
 * in V1.
 */
public class VariablesModifier extends Modifier
{
    public static final String DEFAULT_NAME = "Variables";

    /** Name used to qualify published variables: {@code var.<name>.<variable>}. */
    public final ValueString name = new ValueString("name", DEFAULT_NAME);
    public final DeclaredVariables variables = new DeclaredVariables("variables");
    public final VariableRules rules = new VariableRules("rules");

    private RuleRuntime runtime;

    public VariablesModifier()
    {
        this.add(this.name);
        this.add(this.variables);
        this.add(this.rules);
    }

    /** Evaluation cache (formulas, visible names); created on first use, never saved. */
    RuleRuntime runtime()
    {
        if (this.runtime == null)
        {
            this.runtime = new RuleRuntime();
        }

        return this.runtime;
    }

    /**
     * Checks a formula of one of this modifier's rules against the variables
     * visible in {@code host}, for the red mark in the editor.
     *
     * @return the error, or {@code null} when valid
     */
    public ModifierFormula.Error validateFormula(String text, List<Modifier> host)
    {
        RuleRuntime runtime = this.runtime();

        runtime.sync(this, host);

        return runtime.formula(text).getError();
    }

    /** Whether every entry of a pattern text is a number. */
    public static boolean isValidPattern(String text)
    {
        return RuleRuntime.isValidPattern(text);
    }

    @Override
    public Link getType()
    {
        return VariablesModifierType.ID;
    }

    @Override
    public void appendTrackShape(StringBuilder shape)
    {
        for (DeclaredVariable variable : this.variables.getAllTyped())
        {
            shape.append('V').append(variable.uid.get()).append(':').append(variable.name.get()).append('\n');
        }
    }

    /**
     * Formula names of one variable: {@code var.<variable>} for this
     * modifier's own rules and {@code var.<modifier>.<variable>} (the
     * qualified name) when it is published.
     */
    public List<String> formulaNames(DeclaredVariable variable)
    {
        List<String> names = new ArrayList<>();
        String own = variable.name.get();

        if (own.isEmpty())
        {
            return names;
        }

        names.add("var." + own);

        if (variable.published.get())
        {
            names.add("var." + this.name.get() + "." + own);
        }

        return names;
    }
}
