package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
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
        GlintTable table = new GlintTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IGlintModifier,
            (modifier, prefix, env) -> ((IGlintModifier) modifier).contributeGlint(new GlintTarget(form, table, prefix), env)
        );

        return reached && !table.isEmpty() ? table : null;
    }
}
