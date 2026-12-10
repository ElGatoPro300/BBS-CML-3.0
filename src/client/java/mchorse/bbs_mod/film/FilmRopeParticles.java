package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.forms.renderers.rope.RopeRenderer;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.FishPhase;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingMotion;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.modifiers.rope.RopeTable;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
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
 * The particles and sounds of the fishing lines of a film, at the bobber of their destination,
 * shaped as the ones of the game: loose splashes while nothing bites, a wake that winds to the
 * bobber while a fish approaches, and a burst with its sound on the bite. They happen once per film
 * tick, so a parked playhead does not repeat them.
 */
final class FilmRopeParticles
{
    /** The splashes of the game while it waits. */
    private static final int SPLASH_COUNT = 2;
    private static final double SPLASH_SPREAD = 0.1D;
    private static final float BITE_VOLUME = 0.25F;
    private static final float BITE_PITCH_SPREAD = 0.4F;
    /** The sound is of the moment of the bite: a playhead that lands later in it stays silent. */
    private static final float SOUND_TICKS = 2F;
    private static final float BUBBLE_CHANCE = 0.15F;
    /** The bite of the game, for a bobber a quarter of a block wide. */
    private static final int BITE_COUNT = 6;
    private static final double BITE_SPREAD = 0.25D;
    private static final double BITE_SPEED = 0.2D;

    /** The last tick each line was emitted at, by replay and modifier. */
    private final Map<String, Integer> lastTicks = new HashMap<>();
    /** The lines that are in a bite, so its sound plays once. */
    private final Set<String> biting = new HashSet<>();

    void clear()
    {
        this.lastTicks.clear();
        this.biting.clear();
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

                if (particles == null)
                {
                    continue;
                }

                String key = replay.getId() + "/" + entry.instanceId();
                Integer last = this.lastTicks.put(key, ticks);

                if (last != null && last == ticks)
                {
                    continue;
                }

                FishState state = particles.phase().state();

                if (state != FishState.BITE)
                {
                    this.biting.remove(key);
                }

                if (state == FishState.NONE)
                {
                    continue;
                }

                Vector3d bobber = RopeRenderer.bobberPlace(form, entity, entry.settings(), places, 1F);

                if (bobber == null)
                {
                    continue;
                }

                if (state == FishState.WAITING)
                {
                    splash(world, bobber, particles);
                }
                else if (state == FishState.APPROACHING)
                {
                    approach(world, bobber, particles, Objects.hash(entry.instanceId(), particles.phase().start()));
                }
                else
                {
                    bite(world, bobber, particles.bite());

                    if (this.biting.add(key) && particles.phase().elapsed() < SOUND_TICKS)
                    {
                        sound(world, bobber, particles.biteSound());
                    }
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

    /** Where the particles of the game show: over the water the bobber floats in, else just over the bobber. */
    private static double surface(ClientWorld world, Vector3d bobber)
    {
        boolean wet = !world.getFluidState(BlockPos.ofFloored(bobber.x, bobber.y, bobber.z)).isEmpty();

        return wet ? Math.floor(bobber.y) + 1D : bobber.y + 0.1D;
    }

    /** Now and then a splash somewhere around, more often as the fish is about to come. */
    private static void splash(ClientWorld world, Vector3d bobber, FishingParticles particles)
    {
        ParticleEffect effect = resolve(particles.waiting());
        FishingParticles.Splashes splashes = particles.splashes();
        Random random = world.random;

        if (effect == null || random.nextFloat() >= FishingMotion.splashChance(splashes.chance(), particles.phase()))
        {
            return;
        }

        float angle = random.nextFloat() * MathUtils.PI * 2F;
        float away = splashes.near() + random.nextFloat() * Math.max(0F, splashes.far() - splashes.near());
        double x = bobber.x + Math.sin(angle) * away;
        double y = surface(world, bobber);
        double z = bobber.z + Math.cos(angle) * away;
        int count = SPLASH_COUNT + random.nextInt(2);

        for (int i = 0; i < count; i++)
        {
            world.addParticle(effect, x + random.nextGaussian() * SPLASH_SPREAD, y, z + random.nextGaussian() * SPLASH_SPREAD, 0D, 0D, 0D);
        }
    }

    /** @param seed the same all along one approach, which keeps its way of coming */
    private static void approach(ClientWorld world, Vector3d bobber, FishingParticles particles, int seed)
    {
        ParticleEffect effect = resolve(particles.approaching());

        if (effect == null)
        {
            return;
        }

        FishingParticles.Wake wake = particles.wake();
        FishPhase phase = particles.phase();
        Random random = world.random;
        float angle = MathUtils.toRad(FishingMotion.angle(seed, wake.randomDirection(), wake.direction(), wake.wiggle(), phase.elapsed()));
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        double distance = FishingMotion.distance(wake.distance(), phase);
        double x = bobber.x + sin * distance;
        double y = surface(world, bobber);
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

    /** Any sound of the game or of a resource pack by its id. */
    private static void sound(ClientWorld world, Vector3d bobber, String id)
    {
        Identifier sound = id.isEmpty() ? null : Identifier.tryParse(id);

        if (sound == null)
        {
            return;
        }

        float pitch = 1F + (world.random.nextFloat() - world.random.nextFloat()) * BITE_PITCH_SPREAD;

        world.playSound(bobber.x, bobber.y, bobber.z, SoundEvent.of(sound), SoundCategory.NEUTRAL, BITE_VOLUME, pitch, false);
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
