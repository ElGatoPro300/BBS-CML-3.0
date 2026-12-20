package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

/**
 * What the modifiers that collect into a per-form table give a form for one evaluation, gathered by one walk
 * ({@link ModifierCapabilityCollect}). The tables are read, never changed, by the draws that use them.
 *
 * @param color           the colour plan ({@link ColorPassPlan#EMPTY} when no colour modifier reaches the form)
 * @param glint           the glints, or {@code null} when none draws anything
 * @param material        the material overrides, or {@code null} when there are none
 * @param outline         the Visual outlines, or {@code null} when none outlines anything
 * @param outlineGeometry the Geometry outlines, or {@code null} when none outlines anything
 * @param rope            the ropes, or {@code null} when no rope modifier draws one
 * @param particleEffects the particle emitters, or {@code null} when no Particle effects modifier gives any
 */
public record ModifierCapabilityTables(
    ColorPassPlan color,
    GlintTable glint,
    MaterialTable material,
    OutlineTable outline,
    OutlineGeometryTable outlineGeometry,
    RopeTable rope,
    ParticleEffectsTable particleEffects
)
{
    /** A form no modifier of these capabilities reaches. */
    public static final ModifierCapabilityTables NONE = new ModifierCapabilityTables(ColorPassPlan.EMPTY, null, null, null, null, null, null);
}
