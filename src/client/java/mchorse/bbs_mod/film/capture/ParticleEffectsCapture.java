package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.mixin.LivingEntityAccessor;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.CollectionUtils;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Records the potion swirls of the captured entities of a take. They are not particles the game sends: the entity keeps the list
 * of their effects in its synced data and makes them itself, so what is recorded is that list. Each effect becomes a Particle
 * effects modifier on the replay of the entity, switched on while the entity has it, with the chance the game gives it keyed when it
 * changes. Only the changes are written.
 */
final class ParticleEffectsCapture
{
    /** One effect of one entity: the modifier that shows it, and what it was last written as. */
    private static final class Run
    {
        private final Replay owner;
        private final ParticleEffectsModifier modifier;
        private Float chance;
        private boolean on;

        private Run(Replay owner, ParticleEffectsModifier modifier)
        {
            this.owner = owner;
            this.modifier = modifier;
        }
    }

    /** The effects each entity has, by the id of the entity and then by the effect. */
    private final Map<Integer, Map<String, Run>> runs = new HashMap<>();
    /** The first tick of the take that was looked at, -1 before it. */
    private int startTick = -1;

    void clear()
    {
        this.runs.clear();
        this.startTick = -1;
    }

    /** The take is over: the tracks keep only the keys that tell something. */
    void finish()
    {
        this.runs.values().forEach((effects) -> effects.values().forEach((run) -> BaseValue.edit(run.owner.modifierKeyframes,
            (maps) -> ParticleEffectsCaptureWriter.thin(maps, run.modifier))));
    }

    /** @param targets the captured living entities, each with the index of its replay */
    void record(Film film, int tick, Map<LivingEntity, Integer> targets)
    {
        if (film == null || tick < 0)
        {
            return;
        }

        if (this.startTick < 0)
        {
            this.startTick = tick;
        }

        for (Map.Entry<LivingEntity, Integer> target : targets.entrySet())
        {
            Replay replay = CollectionUtils.getSafe(film.replays.getList(), target.getValue());

            if (replay != null)
            {
                this.follow(film, tick, target.getKey(), replay);
            }
        }

        /* An entity that is gone, or not captured any more, has no effects */
        this.runs.forEach((id, effects) ->
        {
            if (targets.keySet().stream().noneMatch((entity) -> entity.getId() == id))
            {
                effects.values().forEach((run) -> this.turn(run, tick, false));
            }
        });
    }

    private void follow(Film film, int tick, LivingEntity entity, Replay replay)
    {
        Map<String, Run> known = this.runs.computeIfAbsent(entity.getId(), (id) -> new HashMap<>());
        Map<String, ParticleSettings> settings = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        int color = entity.getEntityData().get(LivingEntityAccessor.bbs$getPotionSwirlsColor());
        boolean ambient = entity.getEntityData().get(LivingEntityAccessor.bbs$getPotionSwirlsAmbient());
        List<ParticleOptions> swirls = color > 0 ? List.of(ambient ? ParticleTypes.AMBIENT_ENTITY_EFFECT : ParticleTypes.ENTITY_EFFECT) : List.of();

        for (ParticleOptions effect : swirls)
        {
            ParticleSettings particle;

            try
            {
                particle = PovClientParticles.settingsOf(effect);
            }
            catch (RuntimeException exception)
            {
                /* An effect that does not encode is left out, and does not stop the take */
                continue;
            }

            String key = particle.particle + "\n" + particle.arguments;

            settings.putIfAbsent(key, particle);
            counts.merge(key, 1, Integer::sum);
        }

        for (Map.Entry<String, ParticleSettings> effect : settings.entrySet())
        {
            float chance = ParticleEffectsCaptureWriter.swirlChance(entity.isInvisible(), ambient, swirls.size(), counts.get(effect.getKey()));
            Run run = known.get(effect.getKey());

            if (run == null)
            {
                run = this.make(film, tick, replay, effect.getValue());
                known.put(effect.getKey(), run);
            }

            this.write(run, tick, chance);
        }

        known.forEach((key, run) ->
        {
            if (!settings.containsKey(key))
            {
                this.turn(run, tick, false);
            }
        });
    }

    /** The modifier of an effect: the one an earlier take made, or a new one. */
    private Run make(Film film, int tick, Replay replay, ParticleSettings settings)
    {
        Form form = LeashCapture.formOf(replay);
        String particle = settings.particle.toString();
        ParticleEffectsModifier modifier = ParticleEffectsCaptureWriter.find(form, particle, settings.arguments);
        Run[] made = new Run[1];

        if (modifier == null)
        {
            BaseValue.edit(replay.form, (value) -> made[0] = new Run(replay, ParticleEffectsCaptureWriter.add(value.get(), particle,
                settings.arguments, 0F, replay.actor.get() || replay.fp.get())));
            MobCaptureRecorder.refreshFilmUi(film);

            /* An effect found in the middle of the take was not there before it */
            if (tick > this.startTick)
            {
                RopeCaptureWriter.turn(replay.modifierKeyframes, made[0].modifier, this.startTick, false);
            }

            return made[0];
        }

        if (modifier.isMuted())
        {
            BaseValue.edit(replay.form, (value) -> RopeCaptureWriter.show(modifier));
            MobCaptureRecorder.refreshFilmUi(film);
        }

        return new Run(replay, modifier);
    }

    private void write(Run run, int tick, float chance)
    {
        if (run.chance == null || run.chance != chance)
        {
            Float before = run.chance;

            BaseValue.edit(run.owner.modifierKeyframes, (maps) -> ParticleEffectsCaptureWriter.keyChance(maps, run.modifier, tick, before, chance));
            run.chance = chance;
        }

        this.turn(run, tick, true);
    }

    private void turn(Run run, int tick, boolean on)
    {
        if (run.on != on)
        {
            RopeCaptureWriter.turn(run.owner.modifierKeyframes, run.modifier, tick, on);
            run.on = on;
        }
    }
}
