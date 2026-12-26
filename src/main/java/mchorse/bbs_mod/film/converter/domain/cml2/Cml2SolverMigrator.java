package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.cubic.constraints.BoneConstraintsIO;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.cubic.physics.BonePhysicsIO;
import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.settings.values.core.ValueWindControl;

import java.util.Map;

/** The inverse kinematics, the springs, the wind and the joint limits of a model, which 3.0 keeps in each bone. */
public final class Cml2SolverMigrator
{
    private static final Map<String, String> SPRING = Map.ofEntries(
        Map.entry("end_bone", "end"), Map.entry("pin_target", "target_bone"), Map.entry("pull_strength", "gravity"),
        Map.entry("drag", "damping"), Map.entry("spring_return", "stiffness"), Map.entry("relax_steps", "iterations"),
        Map.entry("body_relative_pull", "relative_gravity"), Map.entry("pull_rot_x", "relative_gravity_rotate_x"),
        Map.entry("pull_rot_y", "relative_gravity_rotate_y"), Map.entry("pull_rot_z", "relative_gravity_rotate_z"),
        Map.entry("hit_detection", "collisions"), Map.entry("hit_radius", "radius"), Map.entry("influence", "weight")
    );

    private static final Map<String, String> WIND = Map.of(
        "power", "strength", "dir_x", "x", "dir_y", "y", "dir_z", "z", "gustiness", "turbulence", "gust_speed", "turbulence_speed",
        "gust_scale", "turbulence_scale", "model_relative", "local"
    );

    private static final Map<String, String> LIMB = Map.of(
        "controller", "target", "pole_bone", "pole_target", "influence", "weight", "active", "enabled",
        "orient_tip", "tip_rotation", "extensible", "stretch"
    );

    /** What CML 2 took for the values a spring or a wind did not say. */
    private static final Map<String, Float> SPRING_DEFAULTS = Map.of(
        "gravity", 1F, "damping", 0.15F, "stiffness", 0F, "iterations", 4F, "radius", 0.1F, "weight", 1F
    );
    private static final Map<String, Float> WIND_DEFAULTS = Map.of("strength", 0F, "x", 1F, "turbulence", 0.5F, "turbulence_speed", 1F, "turbulence_scale", 1F);

    private static final float FLEXIBILITY = 0.05F;

    public static void migrate(MapType form, MigrationContext context)
    {
        MapType limbs = form.getMap("ik");
        MapType springs = form.getMap("springs");
        MapType limits = form.getMap("constraints");

        form.remove("ik");
        form.remove("springs");
        form.remove("constraints");

        if (limbs.isEmpty() && springs.isEmpty() && limits.isEmpty())
        {
            return;
        }

        ValueBones bones = new ValueBones("bones");
        ValueWindControl wind = new ValueWindControl("wind", new WindControl());
        MapType ik = new MapType();
        MapType physics = new MapType();
        MapType constraints = new MapType();

        ik.put("chains", each(limbs, (tip, limb) -> limb(tip, limb, context)));
        physics.put("bones", each(springs.getMap("chains"), (root, chain) -> renamed(chain, SPRING, SPRING_DEFAULTS)));
        constraints.put("bones", each(limits.getMap("joints"), (joint, limit) -> limit(limit)));

        if (!springs.getMap("wind").isEmpty())
        {
            physics.put("wind", renamed(springs.getMap("wind"), WIND, WIND_DEFAULTS));
        }

        BoneIKIO.read(ik, bones, false);
        BonePhysicsIO.read(physics, bones, wind, false);
        BoneConstraintsIO.read(constraints, bones, false);

        if (bones.toData() instanceof MapType data && !data.isEmpty())
        {
            form.put("bones", data);
        }

        if (!wind.get().isDefault())
        {
            form.put("wind", wind.toData());
        }
    }

    private static MapType limb(String tip, MapType limb, MigrationContext context)
    {
        MapType chain = renamed(limb, LIMB, Map.of());
        int depth = limb.getInt("depth");

        /* A negative one goes down from the bone instead of up */
        if (depth < 0)
        {
            context.issue("archived_field", "ik." + tip + ".depth");
        }

        chain.putInt("chain_length", Math.max(0, depth));
        chain.putBool("pole", limb.getBool("pole_enabled", true));
        chain.putDouble("pole_angle", Math.toDegrees(limb.getDouble("bend_offset")));
        chain.putDouble("softness", limb.getDouble("flexibility", FLEXIBILITY));
        chain.putBool("classic", true);

        return chain;
    }

    private static MapType limit(MapType limit)
    {
        MapType result = new MapType();

        result.putBool("enabled", limit.getBool("active", true));
        result.put("min", limit.getList("lower"));
        result.put("max", limit.getList("upper"));

        return result;
    }

    private static MapType renamed(MapType source, Map<String, String> names, Map<String, Float> defaults)
    {
        MapType result = new MapType();

        defaults.forEach(result::putFloat);

        for (Map.Entry<String, String> entry : names.entrySet())
        {
            if (source.has(entry.getKey()))
            {
                result.put(entry.getValue(), source.get(entry.getKey()));
            }
        }

        return result;
    }

    private interface Entry
    {
        MapType convert(String name, MapType entry);
    }

    private static MapType each(MapType source, Entry conversion)
    {
        MapType result = new MapType();

        for (Map.Entry<String, BaseType> entry : source)
        {
            if (entry.getValue() instanceof MapType map)
            {
                result.put(entry.getKey(), conversion.convert(entry.getKey(), map));
            }
        }

        return result;
    }

    private Cml2SolverMigrator()
    {}
}
