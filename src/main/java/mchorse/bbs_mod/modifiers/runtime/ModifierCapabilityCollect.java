package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
import mchorse.bbs_mod.modifiers.effects.IMaterialModifier;
import mchorse.bbs_mod.modifiers.effects.IOutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.IParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.effects.IRopeModifier;
import mchorse.bbs_mod.modifiers.effects.MaterialTarget;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.effects.ParticleEffectsTarget;
import mchorse.bbs_mod.modifiers.effects.RopeTarget;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

/**
 * Collects in one walk ({@link ModifierStackWalk#walkMask}) what the colour, glint, material, Visual outline and Geometry outline
 * modifiers give a form, each into its own table in stack order, and keeps the result on the form's playback frame so every
 * draw of the same arming in the same frame reads it instead of walking again. Nothing is written onto the form.
 */
public final class ModifierCapabilityCollect
{
    private static final int COLOR = 1;
    private static final int GLINT = 1 << 1;
    private static final int MATERIAL = 1 << 2;
    private static final int OUTLINE = 1 << 3;
    private static final int OUTLINE_GEOMETRY = 1 << 4;
    private static final int ROPE = 1 << 5;
    private static final int PARTICLE_EFFECTS = 1 << 6;

    private ModifierCapabilityCollect()
    {}

    /**
     * The tables of the form for the frame being drawn: the armed playback frame, or the form defaults at {@code defaultTick}
     * when nothing was armed. Reused while the frame of the client and the arming stay the same.
     *
     * @param limits      the sizes the colour shader was compiled with
     * @param defaultTick the tick of a form whose playback frame was not armed (the live clock of its entity)
     */
    public static ModifierCapabilityTables of(Form form, ColorLimits limits, float defaultTick)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;
        boolean explicit = frame.isExplicit();
        float tick = explicit ? frame.getTick() : defaultTick;
        boolean reuse = ModifierFrameCache.enabled();
        long clock = ModifierFrameClock.frame();

        if (reuse)
        {
            ModifierCapabilityTables cached = frame.getCache().tables(clock, frame.getGeneration(), tick, limits);

            if (cached != null)
            {
                ModifierProfiler.count(ModifierProfiler.Section.CAPABILITIES_REUSED);

                return cached;
            }
        }

        ModifierCapabilityTables tables = explicit
            ? collect(form, frame.getContext(), frame.getMaps(), tick, frame.getContextModifiers(), limits, frame.getRealTick())
            : collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, tick, null, limits, Float.NaN);

        if (reuse)
        {
            frame.getCache().storeTables(clock, frame.getGeneration(), tick, limits, tables);
        }

        return tables;
    }

    /**
     * Walks the stacks once and fills the table of every capability.
     *
     * @param realTick the tick of the original when this is a Trail copy ({@code NaN} otherwise): a glint that runs on the wall
     *                 clock is put back by how far its modifier is behind that tick (or behind {@code tick} for the original, which a
     *                 Step before it does), so each copy shows the glint it had then and a Step holds it
     */
    public static ModifierCapabilityTables collect(
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        ColorLimits limits,
        float realTick
    )
    {
        long start = ModifierProfiler.start();
        ColorTable color = new ColorTable();
        GlintTable glint = new GlintTable();
        MaterialTable material = new MaterialTable();
        OutlineTable outline = new OutlineTable();
        OutlineGeometryTable outlineGeometry = new OutlineGeometryTable();
        RopeTable rope = new RopeTable();
        ParticleEffectsTable particleEffects = new ParticleEffectsTable();
        float reference = Float.isNaN(realTick) ? tick : realTick;

        int reached = ModifierStackWalk.walkMask(form, context, maps, tick, contextModifiers, ModifierCapabilityCollect::bits, (modifier, place, env) ->
        {
            String prefix = place.prefix();

            if (modifier instanceof IColorModifier colorModifier)
            {
                colorModifier.contributeColor(new ColorTarget(form, color, prefix), env);
            }

            if (modifier instanceof IGlintModifier glintModifier)
            {
                int before = glint.size();

                glintModifier.contributeGlint(new GlintTarget(form, glint, prefix), env);

                /* The wall clock has no tick to step, so it is put back by how far the time of this modifier is behind the real one: a Step
                 * before it (a Trail copy: the time of the copy as well) leaves the glint at the time it shows, which only moves with the step */
                if (reference > env.tick())
                {
                    glint.delayFrom(before, (reference - env.tick()) * GlintClock.TICK_MS / 1000F);
                }
            }

            if (modifier instanceof IMaterialModifier materialModifier)
            {
                materialModifier.contributeMaterial(new MaterialTarget(form, material, prefix), env);
            }

            if (modifier instanceof IOutlineModifier outlineModifier)
            {
                outlineModifier.contributeOutline(new OutlineTarget(form, outline, prefix), env);
            }

            if (modifier instanceof IOutlineGeometryModifier outlineGeometryModifier)
            {
                outlineGeometryModifier.contributeOutlineGeometry(new OutlineGeometryTarget(form, outlineGeometry, prefix), env);
            }

            if (modifier instanceof IRopeModifier ropeModifier)
            {
                ropeModifier.contributeRope(new RopeTarget(form, rope, prefix), env);
            }

            if (modifier instanceof IParticleEffectsModifier particleModifier)
            {
                particleModifier.contributeParticleEffects(new ParticleEffectsTarget(form, particleEffects, prefix), env);
            }
        });

        ModifierCapabilityTables tables = reached == 0 ? ModifierCapabilityTables.NONE : new ModifierCapabilityTables(
            (reached & COLOR) != 0 ? color.plan(limits) : ColorPassPlan.EMPTY,
            (reached & GLINT) != 0 && !glint.isEmpty() ? glint : null,
            (reached & MATERIAL) != 0 && !material.isEmpty() ? material : null,
            (reached & OUTLINE) != 0 && !outline.isEmpty() ? outline : null,
            (reached & OUTLINE_GEOMETRY) != 0 && !outlineGeometry.isEmpty() ? outlineGeometry : null,
            (reached & ROPE) != 0 && !rope.isEmpty() ? rope : null,
            (reached & PARTICLE_EFFECTS) != 0 && !particleEffects.isEmpty() ? particleEffects : null
        );

        ModifierProfiler.end(ModifierProfiler.Section.CAPABILITY_WALK, start);

        return tables;
    }

    /** The capabilities a modifier collects into a table, as bits. */
    private static int bits(Modifier modifier)
    {
        int bits = 0;

        if (modifier instanceof IColorModifier)
        {
            bits |= COLOR;
        }

        if (modifier instanceof IGlintModifier)
        {
            bits |= GLINT;
        }

        if (modifier instanceof IMaterialModifier)
        {
            bits |= MATERIAL;
        }

        if (modifier instanceof IOutlineModifier)
        {
            bits |= OUTLINE;
        }

        if (modifier instanceof IOutlineGeometryModifier)
        {
            bits |= OUTLINE_GEOMETRY;
        }

        if (modifier instanceof IRopeModifier)
        {
            bits |= ROPE;
        }

        if (modifier instanceof IParticleEffectsModifier)
        {
            bits |= PARTICLE_EFFECTS;
        }

        return bits;
    }
}
