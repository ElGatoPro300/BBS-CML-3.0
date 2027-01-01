package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Records the particles an entity makes when the server sends it a status (the hearts of a fed animal, the cloud of a villager that is
 * hit, a teleport), which no state of the entity tells. The particles of one status are one burst: it becomes a count keyed on a
 * Particle effects modifier of the replay of the entity, one modifier for each effect, whose area and push are what the take saw. The
 * particles an entity makes in its own tick are not taken: some mobs make them again by themselves in a film (a blaze, an enderman).
 */
final class EntityParticleCapture
{
    /** The statuses whose particles another clip of the take already shows: the death of a mob. */
    private static final Set<Integer> LEFT_TO_OTHERS = Set.of(3, 60);

    /** What one status made in one tick. */
    private static final class Burst
    {
        private int count;
    }

    /** Everything seen of one effect on one entity in the take: the modifier, and how far and how fast the particles went. */
    private static final class Run
    {
        private final Replay owner;
        private final ParticleEffectsModifier modifier;
        private int particles;
        private final double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        private final double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        private final double[] velocity = new double[3];

        private Run(Replay owner, ParticleEffectsModifier modifier)
        {
            this.owner = owner;
            this.modifier = modifier;
        }
    }

    private record Key(int entity, String effect)
    {}

    /** The bursts of the tick that has not been written yet, with the tick they happened at. */
    private final Map<Key, Burst> pending = new HashMap<>();
    private final Map<Key, Integer> pendingTick = new HashMap<>();
    private final Map<Key, Run> runs = new HashMap<>();

    void clear()
    {
        this.pending.clear();
        this.pendingTick.clear();
        this.runs.clear();
    }

    /**
     * Notes a particle of a status.
     *
     * @return whether the take records it, so nothing else does; {@code false} for a status that another clip of the take shows
     */
    boolean note(Entity entity, int status, Replay replay, ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz, int tick)
    {
        if (LEFT_TO_OTHERS.contains(status) || replay == null)
        {
            return false;
        }

        ParticleSettings settings;

        try
        {
            settings = PovClientParticles.settingsOf(effect);
        }
        catch (RuntimeException exception)
        {
            return false;
        }

        Key key = new Key(entity.getId(), settings.particle + "\n" + settings.arguments);
        Run run = this.runs.computeIfAbsent(key, (id) -> this.make(replay, settings));

        this.pending.computeIfAbsent(key, (id) -> new Burst()).count += 1;
        this.pendingTick.put(key, tick);

        run.particles += 1;
        this.spread(run, 0, x - entity.getX(), vx);
        this.spread(run, 1, y - entity.getY(), vy);
        this.spread(run, 2, z - entity.getZ(), vz);

        return true;
    }

    /** Writes the bursts noted since the last time, each at the tick it happened. */
    void flush()
    {
        this.pending.forEach((key, burst) ->
        {
            Run run = this.runs.get(key);
            int tick = this.pendingTick.get(key);

            if (run != null)
            {
                BaseValue.edit(run.owner.modifierKeyframes, (maps) -> ParticleEffectsCaptureWriter.keyBurst(maps, run.modifier, tick, burst.count));
            }
        });
        this.pending.clear();
        this.pendingTick.clear();
    }

    /** The take is over: the area and the push are what it saw, and the tracks keep only the keys that tell something. */
    void finish()
    {
        for (Run run : this.runs.values())
        {
            BurstArea area = BurstArea.estimate(run.particles, run.min[0], run.min[1], run.min[2], run.max[0], run.max[1], run.max[2]);
            float n = Math.max(1, run.particles);

            BaseValue.edit(run.owner.form, (value) -> ParticleEffectsCaptureWriter.applyBursts(run.modifier, area,
                (float) (run.velocity[0] / n), (float) (run.velocity[1] / n), (float) (run.velocity[2] / n)));
            BaseValue.edit(run.owner.modifierKeyframes, (maps) -> ParticleEffectsCaptureWriter.thin(maps, run.modifier));
        }
    }

    private Run make(Replay replay, ParticleSettings settings)
    {
        Form form = LeashCapture.formOf(replay);
        String particle = settings.particle.toString();
        ParticleEffectsModifier found = ParticleEffectsCaptureWriter.findBurst(form, particle, settings.arguments);
        ParticleEffectsModifier[] made = new ParticleEffectsModifier[1];

        if (found != null)
        {
            return new Run(replay, found);
        }

        BaseValue.edit(replay.form, (value) -> made[0] = ParticleEffectsCaptureWriter.addBurst(value.get(), particle, settings.arguments,
            replay.actor.get() || replay.fp.get()));

        return new Run(replay, made[0]);
    }

    private void spread(Run run, int axis, double place, double velocity)
    {
        run.min[axis] = Math.min(run.min[axis], place);
        run.max[axis] = Math.max(run.max[axis], place);
        run.velocity[axis] += velocity;
    }
}
