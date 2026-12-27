package mchorse.bbs_mod.modifiers.runtime;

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
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.effects.ParticleEffectsTarget;
import mchorse.bbs_mod.modifiers.effects.RopeTarget;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The capabilities that collect into a table of the form. The ones here came first; a new one is registered from the package of its type, which
 * keeps its interface, its target and its table, and nothing of the core changes:
 *
 * <pre>public static final ModifierCapability&lt;SmearTable&gt; SMEAR = ModifierCapabilities.register("smear", ISmearModifier.class, SmearTable::new, ..., ...);</pre>
 *
 * <p>The constant has to exist before the first form with that modifier is drawn, so the class of the type should name it. Internal until one more
 * type has used it. Zero-UI.</p>
 */
public final class ModifierCapabilities
{
    private static final List<ModifierCapability<?>> ALL = new CopyOnWriteArrayList<>();
    /** The capabilities each class of modifier has, worked out once. */
    private static final Map<Class<?>, List<ModifierCapability<?>>> BY_CLASS = new ConcurrentHashMap<>();

    public static final ModifierCapability<ColorPassPlan> COLOR = register(
        "color", IColorModifier.class, ColorTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeColor(new ColorTarget(pass.form(), table, place.prefix()), env),
        (table, pass) -> table.plan(pass.limits())
    );
    public static final ModifierCapability<GlintTable> GLINT = register(
        "glint", IGlintModifier.class, GlintTable::new, ModifierCapabilities::contributeGlint, unless(GlintTable::isEmpty)
    );
    public static final ModifierCapability<MaterialTable> MATERIAL = register(
        "material", IMaterialModifier.class, MaterialTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeMaterial(new MaterialTarget(pass.form(), table, place.prefix()), env),
        unless(MaterialTable::isEmpty)
    );
    public static final ModifierCapability<OutlineTable> OUTLINE = register(
        "outline", IOutlineModifier.class, OutlineTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeOutline(new OutlineTarget(pass.form(), table, place.prefix()), env),
        unless(OutlineTable::isEmpty)
    );
    public static final ModifierCapability<OutlineGeometryTable> OUTLINE_GEOMETRY = register(
        "outline_geometry", IOutlineGeometryModifier.class, OutlineGeometryTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeOutlineGeometry(new OutlineGeometryTarget(pass.form(), table, place.prefix()), env),
        unless(OutlineGeometryTable::isEmpty)
    );
    public static final ModifierCapability<RopeTable> ROPE = register(
        "rope", IRopeModifier.class, RopeTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeRope(new RopeTarget(pass.form(), table, place.prefix()), env),
        unless(RopeTable::isEmpty)
    );
    public static final ModifierCapability<ParticleEffectsTable> PARTICLE_EFFECTS = register(
        "particle_effects", IParticleEffectsModifier.class, ParticleEffectsTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeParticleEffects(new ParticleEffectsTarget(pass.form(), table, place.prefix()), env),
        unless(ParticleEffectsTable::isEmpty)
    );

    private ModifierCapabilities()
    {}

    /**
     * @param id          a name of its own
     * @param marker      what a modifier implements to take part
     * @param table       makes an empty table
     * @param contributor writes one modifier on the table
     * @param finisher    gives what the draws read, or {@code null} when the table says nothing
     */
    public static synchronized <M, T, R> ModifierCapability<R> register(
        String id, Class<M> marker, Supplier<T> table, ModifierCapability.Contributor<M, T> contributor, ModifierCapability.Finisher<T, R> finisher
    )
    {
        for (ModifierCapability<?> capability : ALL)
        {
            if (capability.id().equals(id))
            {
                throw new IllegalArgumentException("Duplicate modifier capability: " + id);
            }
        }

        ModifierCapability<R> capability = new ModifierCapability<>(id, ALL.size(), marker, table, contributor, finisher);

        ALL.add(capability);
        BY_CLASS.clear();

        return capability;
    }

    /** A finisher for a table that is read as it is. */
    public static <T> ModifierCapability.Finisher<T, T> unless(Predicate<T> empty)
    {
        return (table, pass) -> empty.test(table) ? null : table;
    }

    /** The capabilities a modifier collects into a table; empty for most types. */
    static List<ModifierCapability<?>> of(Modifier modifier)
    {
        List<ModifierCapability<?>> found = BY_CLASS.get(modifier.getClass());

        return found == null ? find(modifier.getClass()) : found;
    }

    static int size()
    {
        return ALL.size();
    }

    private static synchronized List<ModifierCapability<?>> find(Class<?> type)
    {
        List<ModifierCapability<?>> found = ALL.stream().<ModifierCapability<?>>filter((capability) -> capability.accepts(type)).toList();

        BY_CLASS.put(type, found);

        return found;
    }

    private static void contributeGlint(IGlintModifier modifier, GlintTable table, ModifierStackPlace place, ModifierEnv env, ModifierCapability.Pass pass)
    {
        int before = table.size();

        modifier.contributeGlint(new GlintTarget(pass.form(), table, place.prefix()), env);

        /* The wall clock has no tick to step, so it is put back by how far the time of this modifier is behind the real one: a Step
         * before it (a Trail copy: the time of the copy as well) leaves the glint at the time it shows, which only moves with the step */
        if (pass.realTick() > env.tick())
        {
            table.delayFrom(before, (pass.realTick() - env.tick()) * GlintClock.TICK_MS / 1000F);
        }
    }
}
