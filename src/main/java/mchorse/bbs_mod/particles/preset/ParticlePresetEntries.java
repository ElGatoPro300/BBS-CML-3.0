package mchorse.bbs_mod.particles.preset;

import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ValueParticleEmitters;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Between the emitters of a preset and the emitters of a Particle group: the values go from one to the other, and a group takes the
 * emitters of a preset. The keys of the tracks of a preset are not written here, since a track belongs to the replay that holds the group.
 * Pure Java.
 */
public final class ParticlePresetEntries
{
    private ParticlePresetEntries()
    {}

    /** @return the id of a particle with the namespace of the game when it has none */
    public static String particleId(String particle)
    {
        return particle.indexOf(':') < 0 ? "minecraft:" + particle : particle;
    }

    /** Gives an entry the values of an emitter of a preset. */
    public static void write(ParticleEmitterEntry entry, ParticlePreset.Emitter emitter)
    {
        entry.particle.set(particleId(emitter.particle()));
        entry.arguments.set(emitter.arguments());
        entry.enabled.set(true);
        entry.burst.set(emitter.burst());
        entry.count.set(emitter.count());
        entry.frequency.set(emitter.frequency());
        entry.chance.set(emitter.chance());
        entry.start.set(emitter.start());
        entry.shape.set(emitter.shape().ordinal());
        entry.radius.set(emitter.radius());
        entry.areaX.set(emitter.area().x());
        entry.areaY.set(emitter.area().y());
        entry.areaZ.set(emitter.area().z());
        entry.offsetX.set(emitter.offset().x());
        entry.offsetY.set(emitter.offset().y());
        entry.offsetZ.set(emitter.offset().z());
        entry.velocityX.set(emitter.velocity().x());
        entry.velocityY.set(emitter.velocity().y());
        entry.velocityZ.set(emitter.velocity().z());
        entry.scatter.set(emitter.scatter());
    }

    /** @return the emitter of a preset that an entry is, with no tracks */
    public static ParticlePreset.Emitter read(ParticleEmitterEntry entry)
    {
        return read(entry, Map.of());
    }

    public static ParticlePreset.Emitter read(ParticleEmitterEntry entry, Map<String, List<ParticlePreset.Key>> tracks)
    {
        return new ParticlePreset.Emitter(entry.particle.get(), entry.arguments.get(), entry.burst.get(), entry.count.get(), entry.frequency.get(), entry.chance.get(),
            entry.start.get(), false, ParticlePreset.Shape.of(entry.shape.get()), entry.radius.get(),
            new ParticlePreset.Vec(entry.areaX.get(), entry.areaY.get(), entry.areaZ.get()),
            new ParticlePreset.Vec(entry.offsetX.get(), entry.offsetY.get(), entry.offsetZ.get()),
            new ParticlePreset.Vec(entry.velocityX.get(), entry.velocityY.get(), entry.velocityZ.get()), entry.scatter.get(), tracks);
    }

    /** Adds the emitters of a preset to a group, in the order of the preset. */
    public static List<ParticleEmitterEntry> addTo(ValueParticleEmitters group, ParticlePreset preset)
    {
        List<ParticleEmitterEntry> added = new ArrayList<>();

        for (ParticlePreset.Emitter emitter : preset.emitters())
        {
            ParticleEmitterEntry entry = group.addEntry();

            write(entry, emitter);
            added.add(entry);
        }

        return added;
    }
}
