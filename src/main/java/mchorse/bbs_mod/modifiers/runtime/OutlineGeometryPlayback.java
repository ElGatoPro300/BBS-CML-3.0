package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.effects.IOutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;

/**
 * Collects the Outline (Geometry) modifiers that reach a form into its {@link OutlineGeometryTable}, with the walk of
 * {@link ModifierStackWalk}. Nothing is written onto the form.
 */
public final class OutlineGeometryPlayback
{
    private OutlineGeometryPlayback()
    {}

    /**
     * @return the table of the form for this frame, or {@code null} when no modifier outlines anything
     */
    public static OutlineGeometryTable collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        long start = ModifierProfiler.start();
        OutlineGeometryTable table = new OutlineGeometryTable();
        boolean reached = ModifierStackWalk.walk(
            form, context, maps, tick, contextModifiers,
            (modifier) -> modifier instanceof IOutlineGeometryModifier,
            (modifier, prefix, env) -> ((IOutlineGeometryModifier) modifier).contributeOutlineGeometry(new OutlineGeometryTarget(form, table, prefix), env)
        );

        ModifierProfiler.end(ModifierProfiler.Section.OUTLINE_GEOMETRY_WALK, start);

        return reached && !table.isEmpty() ? table : null;
    }
}
