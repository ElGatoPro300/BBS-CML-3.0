package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.effects.IMaterialModifier;
import mchorse.bbs_mod.modifiers.effects.MaterialTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Collects {@link IMaterialModifier} contributions reaching a form into a {@link MaterialTable}
 * using the ordered {@link ModifierStackWalk}.
 */
public final class MaterialPlayback
{
    private MaterialPlayback()
    {}

    public static MaterialTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        long start = ModifierProfiler.start();
        MaterialTable table = new MaterialTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IMaterialModifier,
            (modifier, prefix, env) -> ((IMaterialModifier) modifier).contributeMaterial(new MaterialTarget(form, table, prefix), env)
        );

        ModifierProfiler.end(ModifierProfiler.Section.MATERIAL_WALK, start);

        return reached && !table.isEmpty() ? table : null;
    }
}
