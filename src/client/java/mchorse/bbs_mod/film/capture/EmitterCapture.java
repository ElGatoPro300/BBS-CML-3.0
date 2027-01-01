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

/**
 * Records the emitters the game starts on an entity (the totem of undying, a critical hit). The game makes their particles tick by tick, a
 * few at a time, so what is recorded is the emitter itself: one Particle effects modifier for each effect on the replay of the entity,
 * switched on for the age of the emitter, which makes the same kind of particles from the same place. Only the changes are written.
 */
final class EmitterCapture
{
    /** One effect on one entity: its modifier, whether it is on and until which tick. */
    private static final class Run
    {
        private final Replay owner;
        private final ParticleEffectsModifier modifier;
        private boolean on;
        private int until;

        private Run(Replay owner, ParticleEffectsModifier modifier)
        {
            this.owner = owner;
            this.modifier = modifier;
        }
    }

    private record Key(int entity, String effect)
    {}

    private final Map<Key, Run> runs = new HashMap<>();
    /** The first tick of the take that was looked at, -1 before it. */
    private int startTick = -1;

    void clear()
    {
        this.runs.clear();
        this.startTick = -1;
    }

    /** Notes the first tick of the take, so an emitter found later knows it was not there before. */
    void begin(int tick)
    {
        if (this.startTick < 0)
        {
            this.startTick = tick;
        }
    }

    /** An emitter was started on an entity at a tick, to live {@code age} ticks. */
    void note(Entity entity, ParticleOptions effect, int age, Replay replay, int tick)
    {
        ParticleSettings settings;

        try
        {
            settings = PovClientParticles.settingsOf(effect);
        }
        catch (RuntimeException exception)
        {
            return;
        }

        Key key = new Key(entity.getId(), settings.particle + "\n" + settings.arguments);
        Run run = this.runs.get(key);

        if (run == null)
        {
            run = this.make(replay, settings, entity.getBbHeight(), tick);
            this.runs.put(key, run);
        }

        /* Another emitter before the first one ended goes on from where it was: the off key is written when it is over */
        run.until = Math.max(run.until, tick + Math.max(1, age));

        if (!run.on)
        {
            RopeCaptureWriter.turn(run.owner.modifierKeyframes, run.modifier, tick, true);
            run.on = true;
        }
    }

    /** Switches off the emitters that are over, at the tick they ended. */
    void flush(int tick)
    {
        this.runs.values().forEach((run) ->
        {
            if (run.on && tick >= run.until)
            {
                RopeCaptureWriter.turn(run.owner.modifierKeyframes, run.modifier, run.until, false);
                run.on = false;
            }
        });
    }

    /** The take is over: an emitter still on ends when its age says, and the tracks keep only the keys that tell something. */
    void finish()
    {
        this.runs.values().forEach((run) ->
        {
            if (run.on)
            {
                RopeCaptureWriter.turn(run.owner.modifierKeyframes, run.modifier, run.until, false);
                run.on = false;
            }

            BaseValue.edit(run.owner.modifierKeyframes, (maps) -> ParticleEffectsCaptureWriter.thin(maps, run.modifier));
        });
    }

    private Run make(Replay replay, ParticleSettings settings, float height, int tick)
    {
        Form form = LeashCapture.formOf(replay);
        String particle = settings.particle.toString();
        ParticleEffectsModifier found = ParticleEffectsCaptureWriter.findEmitter(form, particle, settings.arguments);

        if (found != null)
        {
            return new Run(replay, found);
        }

        ParticleEffectsModifier[] made = new ParticleEffectsModifier[1];

        BaseValue.edit(replay.form, (value) -> made[0] = ParticleEffectsCaptureWriter.addEmitter(value.get(), particle, settings.arguments, height,
            replay.actor.get() || replay.fp.get()));

        /* An emitter found in the middle of the take was not there before it */
        if (this.startTick >= 0 && tick > this.startTick)
        {
            RopeCaptureWriter.turn(replay.modifierKeyframes, made[0], this.startTick, false);
        }

        return new Run(replay, made[0]);
    }
}
