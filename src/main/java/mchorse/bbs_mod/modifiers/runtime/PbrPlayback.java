package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IPbrModifier;
import mchorse.bbs_mod.modifiers.effects.PbrTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.pbr.PbrTable;

/**
 * Collects {@link IPbrModifier} contributions reaching a form into a {@link PbrTable}
 * using the ordered {@link ModifierStackWalk}.
 */
public final class PbrPlayback
{
    private PbrPlayback()
    {}

    public static PbrTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        PbrTable table = new PbrTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IPbrModifier,
            (modifier, prefix, env) -> ((IPbrModifier) modifier).contributePbr(new PbrTarget(form, table, prefix), env)
        );

        return reached && !table.isEmpty() ? table : null;
    }
}
