package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Collects the colour modifiers that reach a form into its {@link ColorTable} and turns it into a plan, with the walk of
 * {@link ModifierStackWalk}. Nothing is written onto the form.
 */
public final class ColorPlayback
{
    private ColorPlayback()
    {}

    /**
     * @return the plan of the form for this frame ({@link ColorPassPlan#EMPTY} when no modifier colours anything)
     */
    public static ColorPassPlan collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        return collect(form, context, maps, tick, contextModifiers, ColorLimits.DEFAULT);
    }

    /**
     * @param limits the sizes the colour shader was compiled with
     */
    public static ColorPassPlan collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        ColorLimits limits
    )
    {
        long start = ModifierProfiler.start();
        ColorTable table = new ColorTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IColorModifier,
            (modifier, prefix, env) -> ((IColorModifier) modifier).contributeColor(new ColorTarget(form, table, prefix), env)
        );
        ColorPassPlan plan = reached ? table.plan(limits) : ColorPassPlan.EMPTY;

        ModifierProfiler.end(ModifierProfiler.Section.COLOR_WALK, start);

        return plan;
    }
}
