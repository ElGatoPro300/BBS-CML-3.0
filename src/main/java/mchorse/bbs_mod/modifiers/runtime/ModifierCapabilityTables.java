package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

/**
 * What the modifiers that collect into a table of the form give it for one evaluation, gathered by one walk ({@link ModifierCapabilityCollect}).
 * Each table is read with its capability; the ones of {@link ModifierCapabilities} have a method too. The tables are read, never changed, by the
 * draws that use them.
 */
public final class ModifierCapabilityTables
{
    /** A form no modifier with a table reaches. */
    public static final ModifierCapabilityTables NONE = new ModifierCapabilityTables(new Object[0]);

    /** By the index of the capability; shorter than the list of capabilities when one was registered later. */
    private final Object[] tables;

    ModifierCapabilityTables(Object[] tables)
    {
        this.tables = tables;
    }

    /** @return the table of a capability, or {@code null} when no modifier gives anything to it */
    @SuppressWarnings("unchecked")
    public <R> R get(ModifierCapability<R> capability)
    {
        return capability.index() < this.tables.length ? (R) this.tables[capability.index()] : null;
    }

    /** @return the colour plan ({@link ColorPassPlan#EMPTY} when no colour modifier reaches the form) */
    public ColorPassPlan color()
    {
        ColorPassPlan plan = this.get(ModifierCapabilities.COLOR);

        return plan == null ? ColorPassPlan.EMPTY : plan;
    }

    /** @return the glints, or {@code null} when none draws anything */
    public GlintTable glint()
    {
        return this.get(ModifierCapabilities.GLINT);
    }

    /** @return the material overrides, or {@code null} when there are none */
    public MaterialTable material()
    {
        return this.get(ModifierCapabilities.MATERIAL);
    }

    /** @return the Visual outlines, or {@code null} when none outlines anything */
    public OutlineTable outline()
    {
        return this.get(ModifierCapabilities.OUTLINE);
    }

    /** @return the Geometry outlines, or {@code null} when none outlines anything */
    public OutlineGeometryTable outlineGeometry()
    {
        return this.get(ModifierCapabilities.OUTLINE_GEOMETRY);
    }

    /** @return the ropes, or {@code null} when no rope modifier draws one */
    public RopeTable rope()
    {
        return this.get(ModifierCapabilities.ROPE);
    }

    /** @return the particle emitters, or {@code null} when no Particle effects modifier gives any */
    public ParticleEffectsTable particleEffects()
    {
        return this.get(ModifierCapabilities.PARTICLE_EFFECTS);
    }
}
