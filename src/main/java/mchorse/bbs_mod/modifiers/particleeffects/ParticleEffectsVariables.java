package mchorse.bbs_mod.modifiers.particleeffects;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * The variables a Particle effects modifier exposes: every keyed number. The particle itself is a text, which no rule writes.
 * Names that mean the same elsewhere reuse the strings that exist; the descriptions are the tips of the panel.
 */
public final class ParticleEffectsVariables
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.particle_effects.";
    private static final String TIP = PREFIX + "tip.";
    private static final String PARTICLE = "bbs.ui.forms.editors.vanilla_particle.";
    private static final String POSITION = "bbs.ui.forms.editors.modifiers.var.color.position_";

    /** What the rules read to colour each particle by how long it has lived: the same as the life of a copy of a generator. */
    public static final ExposedVariable PARTICLE_AGE = ExposedVariable.context(
        "particle.age", ValueType.FLOAT, PREFIX + "var.particle_age", PREFIX + "var.particle_age.description"
    );

    private ParticleEffectsVariables()
    {}

    public static List<ExposedVariable> of(ParticleEffectsModifier defaults)
    {
        List<ExposedVariable> variables = new ArrayList<>();

        variables.add(variable("mode", ValueType.FLOAT, defaults.mode.get(), PREFIX + "mode", "mode"));
        variables.add(variable("count", ValueType.FLOAT, defaults.count.get(), PARTICLE + "count", "count"));
        variables.add(variable("frequency", ValueType.FLOAT, defaults.frequency.get(), PARTICLE + "frequency", "frequency"));
        variables.add(variable("chance", ValueType.FLOAT, defaults.chance.get(), PREFIX + "chance", "chance"));
        variables.add(variable("area_mode", ValueType.FLOAT, defaults.areaMode.get(), PREFIX + "area_mode", "area_mode"));
        variables.add(variable("shape", ValueType.FLOAT, defaults.shape.get(), PARTICLE + "shape", "shape"));
        variables.add(variable("radius", ValueType.FLOAT, defaults.radius.get(), PARTICLE + "shape.radius", "radius"));

        for (String axis : new String[] {"x", "y", "z"})
        {
            variables.add(variable("area_" + axis, ValueType.FLOAT, 0.5D, PREFIX + "area_" + axis, "area_size"));
            variables.add(variable("offset_" + axis, ValueType.FLOAT, 0D, POSITION + axis, "offset"));
            variables.add(variable("velocity_" + axis, ValueType.FLOAT, 0D, PREFIX + "velocity_" + axis, "velocity"));
        }

        variables.add(variable("scatter", ValueType.FLOAT, 0D, PARTICLE + "scatter", "scatter"));
        variables.add(variable("seed", ValueType.FLOAT, 0D, "bbs.ui.forms.editors.modifiers.rope.particle_seed", "seed"));
        variables.add(ExposedVariable.envelope());
        variables.add(variable("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "enabled"));
        variables.add(PARTICLE_AGE);

        return List.copyOf(variables);
    }

    private static ExposedVariable variable(String id, ValueType type, double value, String name, String tip)
    {
        return ExposedVariable.instance(id, type, value, name, TIP + tip);
    }
}
