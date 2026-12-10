package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

import org.joml.Vector3d;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The particles of the fishing lines of a film, at the bobber of their destination, shaped as the
 * ones of the game: a wake that comes to the bobber while a fish approaches, and a burst on the
 * bite. They are emitted once per film tick, so a parked playhead does not repeat them.
 */
final class FilmRopeParticles
{
    /** Blocks the wake of a fish is away for each tick it has left. */
    private static final double BLOCKS_PER_TICK = 0.1D;
    /** The ticks left a wake is drawn with when the track does not say when the fish arrives. */
    private static final int OPEN_APPROACH = 20;
    private static final float BUBBLE_CHANCE = 0.15F;
    /** The bite of the game, for a bobber a quarter of a block wide. */
    private static final int BITE_COUNT = 6;
    private static final double BITE_SPREAD = 0.25D;
    private static final double BITE_SPEED = 0.2D;

    /** The last tick each line was emitted at, by replay and modifier. */
    private final Map<String, Integer> lastTicks = new HashMap<>();

    void clear()
    {
        this.lastTicks.clear();
    }

    void emit(Replay replay, int ticks, IEntity entity, IntObjectMap<IEntity> entities, List<Replay> replays, boolean paused)
    {
        ClientWorld world = MinecraftClient.getInstance().world;
        Form form = entity.getForm();

        if (paused || world == null || form == null || !replay.enabled.get() || !GroupApplication.isVisible(replay, ticks))
        {
            return;
        }

        this.emit(world, replay, ticks, entity, form, new FilmReplayPlaces(replays, entities, 1F));
    }

    private void emit(ClientWorld world, Replay replay, int ticks, IEntity entity, Form form, FilmReplayPlaces places)
    {
        if (!form.visible.get())
        {
            return;
        }

        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table != null)
        {
            for (RopeTable.Entry entry : table.entries())
            {
                FishingParticles particles = entry.settings().particles();

                if (particles == null || particles.state() == FishState.NONE)
                {
                    continue;
                }

                String key = replay.getId() + "/" + entry.instanceId();
                Integer last = this.lastTicks.put(key, ticks);

                if (last != null && last == ticks)
                {
                    continue;
                }

                Vector3d bobber = RopeRenderer.bobberPlace(form, entity, entry.settings(), places, 1F);

                if (bobber == null)
                {
                    continue;
                }

                if (particles.state() == FishState.BITE)
                {
                    bite(world, bobber, particles.bite());
                }
                else
                {
                    approach(world, bobber, particles, Objects.hash(entry.instanceId(), particles.ticksLeft() < 0 ? 0 : particles.end()));
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.emit(world, replay, ticks, part.useTarget.get() ? entity : part.getEntity(), part.getForm(), places);
            }
        }
    }

    /** The particle of the game for the stored one, {@code null} when it does not name one. */
    private static ParticleEffect resolve(FishingParticles.Particle particle)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = Identifier.tryParse(particle.id());
        settings.arguments = particle.arguments();

        return VanillaParticleEffects.resolve(settings);
    }

    /** @param seed the same all along one approach, which keeps its direction */
    private static void approach(ClientWorld world, Vector3d bobber, FishingParticles particles, int seed)
    {
        ParticleEffect effect = resolve(particles.approaching());

        if (effect == null)
        {
            return;
        }

        Random random = world.random;
        double angle = Random.create(seed).nextDouble() * Math.PI * 2D;
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        double distance = (particles.ticksLeft() < 0 ? OPEN_APPROACH : particles.ticksLeft()) * BLOCKS_PER_TICK;
        double x = bobber.x + sin * distance;
        double y = bobber.y + 0.1D;
        double z = bobber.z + cos * distance;
        double sideX = cos * 0.04D;
        double sideZ = sin * 0.04D;

        /* The bubbles that go with the wake of the game */
        if (effect.getType() == ParticleTypes.FISHING && random.nextFloat() < BUBBLE_CHANCE)
        {
            world.addParticle(ParticleTypes.BUBBLE, x + random.nextGaussian() * sin, y - 0.1D + random.nextGaussian() * 0.1D,
                z + random.nextGaussian() * cos, 0D, 0D, 0D);
        }

        world.addParticle(effect, x, y, z, sideX, 0.01D, -sideZ);
        world.addParticle(effect, x, y, z, -sideX, 0.01D, sideZ);
    }

    private static void bite(ClientWorld world, Vector3d bobber, FishingParticles.Particle particle)
    {
        ParticleEffect effect = resolve(particle);

        if (effect == null)
        {
            return;
        }

        burst(world, bobber, effect);

        if (effect.getType() == ParticleTypes.FISHING)
        {
            burst(world, bobber, ParticleTypes.BUBBLE);
        }
    }

    private static void burst(ClientWorld world, Vector3d bobber, ParticleEffect effect)
    {
        Random random = world.random;

        for (int i = 0; i < BITE_COUNT; i++)
        {
            world.addParticle(effect,
                bobber.x + random.nextGaussian() * BITE_SPREAD, bobber.y + 0.5D, bobber.z + random.nextGaussian() * BITE_SPREAD,
                random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED);
        }
    }
}
