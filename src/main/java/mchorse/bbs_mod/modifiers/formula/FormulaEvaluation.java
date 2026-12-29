package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver.StringBlend;
import mchorse.bbs_mod.modifiers.types.variables.ModifierFormulaRuntime;

import java.util.List;

/**
 * One formula of a Math or Replace modifier at one tick, ready to give the value of any axis for any base value: the text of the key
 * before the tick, the text of the key after it, and how far the change between them has gone (0 for a step or a tick that is not
 * between two keys). Both texts are evaluated with the variables the runtime has loaded for the tick, and the value is their mix.
 * Zero-UI.
 */
public final class FormulaEvaluation implements FormulaMath.Values
{
    private final ModifierFormulaRuntime runtime;
    private final List<String> from;
    private final List<String> to;
    private final float mix;

    public FormulaEvaluation(ModifierFormulaRuntime runtime, StringBlend blend)
    {
        this.runtime = runtime;
        this.from = FormulaText.split(blend.from());
        this.mix = Math.max(0F, Math.min(1F, blend.mix()));
        /* A step has one text: nothing to mix, and the second is not evaluated */
        this.to = this.mix <= 0F || blend.to().equals(blend.from()) ? this.from : FormulaText.split(blend.to());
    }

    /**
     * The value of an axis of the formula, for the base value of the component being written ({@code var.value}).
     *
     * @param axis 0 for x, 1 for y, 2 for z
     */
    @Override
    public double value(int axis, double base)
    {
        double a = this.evaluate(this.from, axis, base);

        if (this.to == this.from)
        {
            return a;
        }

        double b = this.evaluate(this.to, axis, base);

        return a + (b - a) * this.mix;
    }

    private double evaluate(List<String> parts, int axis, double base)
    {
        int index = FormulaText.indexFor(parts, axis);

        if (index < 0)
        {
            return 0D;
        }

        this.runtime.setBase(base);

        double value = this.runtime.formula(parts.get(index)).evaluate();

        return Double.isFinite(value) ? value : 0D;
    }
}
