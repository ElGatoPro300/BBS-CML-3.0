package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;

/**
 * Collects the Outline modifiers that reach a form into its {@link OutlineTable}, with the walk of
 * {@link ModifierStackWalk}. Nothing is written onto the form.
 */
public final class OutlinePlayback
{
    private OutlinePlayback()
    {}

    /**
     * @return the table of the form for this frame, or {@code null} when no modifier outlines anything
     */
    public static OutlineTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        long start = ModifierProfiler.start();
        OutlineTable table = new OutlineTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IOutlineModifier,
            (modifier, prefix, env) -> ((IOutlineModifier) modifier).contributeOutline(new OutlineTarget(form, table, prefix), env)
        );

        ModifierProfiler.end(ModifierProfiler.Section.OUTLINE_WALK, start);

        return reached && !table.isEmpty() ? table : null;
    }
}
