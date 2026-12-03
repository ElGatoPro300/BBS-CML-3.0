package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Collects the Glint modifiers that reach a form into its {@link GlintTable}, with the walk of
 * {@link ModifierStackWalk}. Nothing is written onto the form.
 */
public final class GlintPlayback
{
    private GlintPlayback()
    {}

    /**
     * @return the table of the form for this frame, or {@code null} when no modifier draws a glint
     */
    public static GlintTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        return collect(form, context, maps, tick, contextModifiers, Float.NaN);
    }

    /**
     * @param realTick the tick of the original when this is a Trail copy ({@code NaN} otherwise): a glint that runs on the wall
     *                 clock is put back by how far its modifier is behind that tick (or behind {@code tick} for the original, which
     *                 a Step before it does), so each copy shows the glint it had then and a Step holds it
     */
    public static GlintTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        float realTick
    )
    {
        long start = ModifierProfiler.start();
        GlintTable table = new GlintTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IGlintModifier,
            (modifier, prefix, env) ->
            {
                int before = table.size();

                ((IGlintModifier) modifier).contributeGlint(new GlintTarget(form, table, prefix), env);

                /* The wall clock has no tick to step, so it is put back by how far the time of this modifier is behind the real one: a Step
                 * before it (a Trail copy: the time of the copy as well) leaves the glint at the time it shows, which only moves with the step */
                float reference = Float.isNaN(realTick) ? tick : realTick;

                if (reference > env.tick())
                {
                    table.delayFrom(before, (reference - env.tick()) * GlintClock.TICK_MS / 1000F);
                }
            }
        );

        ModifierProfiler.end(ModifierProfiler.Section.GLINT_WALK, start);

        return reached && !table.isEmpty() ? table : null;
    }
}
