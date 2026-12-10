package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import org.joml.Vector3d;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The sound of the bite of the fishing lines of a film, at their bobber. It happens on the film
 * tick, so a parked playhead does not repeat it.
 */
final class FilmRopeSounds
{
    private static final float BITE_VOLUME = 0.25F;
    private static final float BITE_PITCH_SPREAD = 0.4F;
    /** The sound is of the moment of the bite: a playhead that lands later in it stays silent. */
    private static final float SOUND_TICKS = 2F;

    /** The last tick each line was looked at, by replay and modifier. */
    private final Map<String, Integer> lastTicks = new HashMap<>();
    /** The lines that are in a bite, so its sound plays once. */
    private final Set<String> biting = new HashSet<>();

    void clear()
    {
        this.lastTicks.clear();
        this.biting.clear();
    }

    void play(Replay replay, int ticks, IEntity entity, IntObjectMap<IEntity> entities, List<Replay> replays, boolean paused)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (paused || world == null || !replay.enabled.get() || !GroupApplication.isVisible(replay, ticks))
        {
            return;
        }

        FilmReplayPlaces places = new FilmReplayPlaces(replays, entities, 1F);

        FishingLines.forEach(entity.getForm(), entity, (form, holder, entry) ->
        {
            FishingParticles particles = entry.settings().particles();
            String key = replay.getId() + "/" + entry.instanceId();
            Integer last = this.lastTicks.put(key, ticks);

            if (particles.phase().state() != FishState.BITE)
            {
                this.biting.remove(key);

                return;
            }

            if ((last != null && last == ticks) || !this.biting.add(key) || particles.phase().elapsed() >= SOUND_TICKS)
            {
                return;
            }

            Identifier sound = particles.biteSound().isEmpty() ? null : Identifier.tryParse(particles.biteSound());
            Vector3d bobber = sound == null ? null : RopeRenderer.bobberPlace(form, holder, entry.settings(), places, 1F);

            if (bobber == null)
            {
                return;
            }

            /* The same bite sounds the same */
            Random random = Random.create(Objects.hash(particles.seed(), entry.instanceId(), particles.phase().start()));
            float pitch = 1F + (random.nextFloat() - random.nextFloat()) * BITE_PITCH_SPREAD;

            world.playSound(bobber.x, bobber.y, bobber.z, SoundEvent.of(sound), SoundCategory.NEUTRAL, BITE_VOLUME, pitch, false);
        });
    }
}
