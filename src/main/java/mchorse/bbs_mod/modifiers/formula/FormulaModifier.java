package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver.StringBlend;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.types.variables.ModifierFormulaRuntime;

import java.util.List;

/**
 * The shared base of the Math and Replace modifiers: a Shake-like modifier (the same scopes, component mask, targets and replay
 * bindings of {@link Modifier}) whose value is a formula instead of a wave. The formula is a keyed text ({@link ValueFormula}); this
 * class holds what both types do with it and nothing about what they do with the result, which is the one thing in which they differ
 * (see {@link FormulaMath}).
 *
 * <p>The evaluation cache (the builder with the visible variables, the compiled formulas) is a {@link ModifierFormulaRuntime} owned
 * by the modifier instance: not saved, not thread-safe, used by the host that evaluates it.</p>
 */
public abstract class FormulaModifier extends Modifier
{
    public static final String FORMULA = "formula";

    public final ValueFormula formula;

    private final ModifierFormulaRuntime runtime = new ModifierFormulaRuntime(true);
    private boolean synced;

    protected FormulaModifier(String defaultFormula)
    {
        this.formula = new ValueFormula(FORMULA, defaultFormula);

        this.componentMask.setSelected(ModifierTransformComponent.SHAKE_DEFAULT_IDS);
        this.add(this.formula);
    }

    public ModifierFormulaRuntime runtime()
    {
        return this.runtime;
    }

    /** Tells the runtime which variables the host offers (the published ones of its Variables modifiers); call it once per walk. */
    public void sync(List<Modifier> ordered)
    {
        this.runtime.sync(null, ordered);
        this.synced = true;
    }

    /**
     * The formula at the tick of {@code env}: the keys around the tick (or the stored text where the host has none), the variables
     * of that tick and of the instance loaded into the runtime, and the change between the two keys. Call it once per target and ask
     * the result for as many axes and base values as needed.
     */
    public FormulaEvaluation evaluation(ModifierEnv env)
    {
        /* A walk that did not prepare the host (the form editor) still knows the built-ins and var.value */
        if (!this.synced)
        {
            this.sync(List.of());
        }

        this.runtime.load(this.instanceId.get().hashCode(), env.instance(), env.keyContext(), env.maps(), env.tick());

        StringBlend blend = ModifierParamResolver.resolveStringBlend(
            env.keyContext(), env.maps(), this.instanceId.get(), FORMULA, env.tick(), this.formula.get()
        );

        return new FormulaEvaluation(this.runtime, blend);
    }
}
