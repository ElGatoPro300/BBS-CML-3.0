package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import org.joml.Vector3d;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The sounds of the fishing lines of a film: casting them, their bobber going into the water, the
 * bite and reeling them in, with the volumes of the game. They happen on the film tick, so a parked
 * playhead does not repeat them.
 */
final class FilmRopeSounds
{
    private static final float BITE_VOLUME = 0.25F;
    private static final float CAST_VOLUME = 0.5F;
    private static final float REEL_VOLUME = 1F;
    private static final float PITCH_SPREAD = 0.4F;
    /** The sound is of the moment of the bite: a playhead that lands later in it stays silent. */
    private static final float SOUND_TICKS = 2F;

    /** What was seen of a line the last time it was there. */
    private static final class Line
    {
        private int tick = Integer.MIN_VALUE;
        private boolean biting;
        private Vector3d bobber;
        private Vector3d holder;
        private FishingParticles particles;
    }

    /** By replay and modifier. */
    private final Map<String, Line> lines = new HashMap<>();

    void clear()
    {
        this.lines.clear();
    }

    void play(Replay replay, int ticks, IEntity entity, IntObjectMap<IEntity> entities, List<Replay> replays, boolean paused)
    {
        ClientLevel world = Minecraft.getInstance().level;

        if (paused || world == null || !replay.enabled.get() || !GroupApplication.isVisible(replay, ticks))
        {
            return;
        }

        FilmReplayPlaces places = new FilmReplayPlaces(replays, entities, 1F);
        String prefix = replay.getId() + "/";
        Set<String> shown = new HashSet<>();

        FishingLines.forEach(entity.getForm(), entity, (form, holder, entry) ->
        {
            String key = prefix + entry.instanceId();
            Line line = this.lines.computeIfAbsent(key, (id) -> new Line());

            shown.add(key);

            if (line.tick == ticks)
            {
                return;
            }

            boolean next = line.tick == ticks - 1;
            FishingParticles particles = entry.settings().particles();
            Vector3d bobber = RopeRenderer.bobberPlace(form, holder, entry.settings(), places, 1F);
            Vector3d before = next ? line.bobber : null;

            line.holder = new Vector3d(holder.getX(), holder.getY(), holder.getZ());

            /* Switched on in this tick: it is cast */
            if (!next && entry.tick() >= 1F && entry.at().apply(entry.tick() - 1F) == null)
            {
                sound(world, particles.sounds().cast(), line.holder, CAST_VOLUME, rodPitch(random(particles, entry.instanceId(), ticks)));
            }

            if (bobber != null && FishingEmission.entered(world, before, bobber))
            {
                Vector3d moved = new Vector3d(bobber).sub(before);
                /* The faster it goes in, the louder, as in the game */
                float volume = (float) Math.min(1D, Math.sqrt(moved.x * moved.x * 0.2D + moved.y * moved.y + moved.z * moved.z * 0.2D) * 0.2D);

                sound(world, particles.sounds().entry(), bobber, volume, splashPitch(random(particles, entry.instanceId(), ticks)));
            }

            boolean biting = particles.phase().state() == FishState.BITE;

            if (biting && !line.biting && particles.phase().elapsed() < SOUND_TICKS && bobber != null)
            {
                /* The same bite sounds the same */
                sound(world, particles.sounds().bite(), bobber, BITE_VOLUME,
                    splashPitch(random(particles, entry.instanceId(), particles.phase().start())));
            }

            line.tick = ticks;
            line.biting = biting;
            line.bobber = bobber;
            line.particles = particles;
        });

        this.lines.entrySet().removeIf((entry) ->
        {
            if (!entry.getKey().startsWith(prefix) || shown.contains(entry.getKey()))
            {
                return false;
            }

            Line line = entry.getValue();

            /* Switched off in this tick: it is reeled in */
            if (line.tick == ticks - 1)
            {
                sound(world, line.particles.sounds().reel(), line.holder, REEL_VOLUME, rodPitch(random(line.particles, entry.getKey(), ticks)));
            }

            return true;
        });
    }

    private static RandomSource random(FishingParticles particles, String line, float tick)
    {
        return RandomSource.create(ParticleSeeds.scramble(Objects.hash(particles.seed(), line, tick)));
    }

    private static float splashPitch(RandomSource random)
    {
        return 1F + (random.nextFloat() - random.nextFloat()) * PITCH_SPREAD;
    }

    private static float rodPitch(RandomSource random)
    {
        return 0.4F / (random.nextFloat() * 0.4F + 0.8F);
    }

    private static void sound(ClientLevel world, String id, Vector3d place, float volume, float pitch)
    {
        ResourceLocation sound = id.isEmpty() ? null : ResourceLocation.tryParse(id);

        if (sound != null)
        {
            world.playLocalSound(place.x, place.y, place.z, SoundEvent.createVariableRangeEvent(sound), SoundSource.NEUTRAL, volume, pitch, false);
        }
    }
}
