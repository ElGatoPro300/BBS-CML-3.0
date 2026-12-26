package mchorse.bbs_mod.film.converter.domain.bbs2;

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

/**
 * Migrates BBS 2 form-level {@code ik}, {@code physics} and {@code constraints} blobs into 3.0's {@code bones.<bone>}
 * structure and {@code wind} control using the domain exchange readers ({@link BoneIKIO}, {@link BonePhysicsIO},
 * {@link BoneConstraintsIO}).
 */
public final class Bbs2SolverMigrator
{
    private static final int WHITE = 0xffffff;

    /** Migrates {@code ik}, {@code physics} and {@code constraints} on {@code form} into {@code form.bones} and {@code form.wind}. */
    public static void migrate(MapType form, MigrationContext context)
    {
        boolean hasIk = form.get("ik") instanceof MapType ik && !ik.isEmpty();
        boolean hasPhysics = form.get("physics") instanceof MapType physics && !physics.isEmpty();
        boolean hasConstraints = form.get("constraints") instanceof MapType constraints && !constraints.isEmpty();

        if (!hasIk && !hasPhysics && !hasConstraints)
        {
            form.remove("ik");
            form.remove("physics");
            form.remove("constraints");

            return;
        }

        ValueBones bones = new ValueBones("bones");
        ValueWindControl wind = new ValueWindControl("wind", new WindControl());

        if (form.get("bones") instanceof MapType existingBones)
        {
            bones.fromData(existingBones);
        }

        if (form.get("wind") instanceof MapType existingWind)
        {
            wind.fromData(existingWind);
        }

        if (hasIk)
        {
            reportChains(form.getMap("ik"), context);
            BoneIKIO.read(form.getMap("ik"), bones, false);
        }

        if (hasPhysics)
        {
            BonePhysicsIO.read(form.getMap("physics"), bones, wind, false);
        }

        if (hasConstraints)
        {
            BoneConstraintsIO.read(form.getMap("constraints"), bones, false);
        }

        form.remove("ik");
        form.remove("physics");
        form.remove("constraints");

        BaseType bonesData = bones.toData();

        if (bonesData instanceof MapType bonesMap && !bonesMap.isEmpty())
        {
            form.put("bones", bonesMap);
        }

        if (!wind.get().isDefault())
        {
            form.put("wind", wind.toData());
        }
    }

    /** The marks of the controllers, their colors and keeping the chain out of the blocks have no place in 3.0. */
    private static void reportChains(MapType chains, MigrationContext context)
    {
        for (Map.Entry<String, BaseType> entry : chains)
        {
            if (entry.getValue() instanceof MapType chain)
            {
                if (chain.getBool("controller") || (chain.getInt("color", WHITE) & WHITE) != WHITE)
                {
                    context.issue("archived_field", "ik." + entry.getKey() + ".controller");
                }

                if (chain.getBool("depenetrate"))
                {
                    context.issue("archived_field", "ik." + entry.getKey() + ".depenetrate");
                }
            }
        }
    }

    private Bbs2SolverMigrator()
    {}
}
