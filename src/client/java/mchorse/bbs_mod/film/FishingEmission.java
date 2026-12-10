package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.modifiers.rope.FishPhase;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingMotion;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

import org.joml.Vector3d;

/**
 * The particles a fishing line gives off in one tick, shaped as the ones of the game: loose splashes
 * while nothing bites, a wake that winds to the bobber while a fish approaches and a burst on the
 * bite. The random one is handed in, so the same tick can be given off again the same.
 */
final class FishingEmission
{
    /** Where the particles go. */
    @FunctionalInterface
    interface Spawner
    {
        void spawn(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz);
    }

    /** The splashes of the game while it waits. */
    private static final int SPLASH_COUNT = 2;
    private static final double SPLASH_SPREAD = 0.1D;
    private static final float SECONDARY_CHANCE = 0.15F;
    /** The bite of the game, for a bobber a quarter of a block wide. */
    private static final int BITE_COUNT = 6;
    private static final double BITE_SPREAD = 0.25D;
    private static final double BITE_SPEED = 0.2D;

    private FishingEmission()
    {}

    /**
     * @param bobber where the bobber is at that tick
     * @param way    the seed of the way the fish of this approach comes, the same all along it
     */
    static void emit(Spawner out, ClientWorld world, Vector3d bobber, FishingParticles particles, int way, Random random)
    {
        FishState state = particles.phase().state();

        if (state == FishState.WAITING)
        {
            splash(out, world, bobber, particles, random);
        }
        else if (state == FishState.APPROACHING)
        {
            approach(out, world, bobber, particles, way, random);
        }
        else if (state == FishState.BITE)
        {
            burst(out, bobber, resolve(particles.bite().main()), random);
            burst(out, bobber, resolve(particles.bite().secondary()), random);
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

    /** A particle that is not pushed, when there is one. */
    private static void still(Spawner out, ParticleEffect effect, double x, double y, double z)
    {
        if (effect != null)
        {
            out.spawn(effect, x, y, z, 0D, 0D, 0D);
        }
    }

    /** Now and then a splash somewhere around, more often as the fish is about to come. */
    private static void splash(Spawner out, ClientWorld world, Vector3d bobber, FishingParticles particles, Random random)
    {
        FishingParticles.Splashes splashes = particles.splashes();

        if (random.nextFloat() >= FishingMotion.splashChance(splashes.chance(), particles.phase()))
        {
            return;
        }

        ParticleEffect main = resolve(particles.waiting().main());
        ParticleEffect secondary = resolve(particles.waiting().secondary());
        float angle = random.nextFloat() * MathUtils.PI * 2F;
        float away = splashes.near() + random.nextFloat() * Math.max(0F, splashes.far() - splashes.near());
        double x = bobber.x + Math.sin(angle) * away;
        double y = surface(world, bobber);
        double z = bobber.z + Math.cos(angle) * away;
        int count = SPLASH_COUNT + random.nextInt(2);

        for (int i = 0; i < count; i++)
        {
            double atX = x + random.nextGaussian() * SPLASH_SPREAD;
            double atZ = z + random.nextGaussian() * SPLASH_SPREAD;

            still(out, main, atX, y, atZ);
            still(out, secondary, atX, y, atZ);
        }
    }

    private static void approach(Spawner out, ClientWorld world, Vector3d bobber, FishingParticles particles, int way, Random random)
    {
        ParticleEffect main = resolve(particles.approaching().main());
        ParticleEffect secondary = resolve(particles.approaching().secondary());
        FishingParticles.Wake wake = particles.wake();
        FishPhase phase = particles.phase();
        float angle = MathUtils.toRad(FishingMotion.angle(way, wake.randomDirection(), wake.direction(), wake.wiggle(), phase.elapsed()));
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        double distance = FishingMotion.distance(wake.distance(), phase);
        double x = bobber.x + sin * distance;
        double y = surface(world, bobber);
        double z = bobber.z + cos * distance;
        double sideX = cos * 0.04D;
        double sideZ = sin * 0.04D;

        /* Now and then, under the wake: the bubbles of the game */
        if (random.nextFloat() < SECONDARY_CHANCE)
        {
            still(out, secondary, x + random.nextGaussian() * sin, y - 0.1D + random.nextGaussian() * 0.1D, z + random.nextGaussian() * cos);
        }

        if (main != null)
        {
            out.spawn(main, x, y, z, sideX, 0.01D, -sideZ);
            out.spawn(main, x, y, z, -sideX, 0.01D, sideZ);
        }
    }

    private static void burst(Spawner out, Vector3d bobber, ParticleEffect effect, Random random)
    {
        if (effect == null)
        {
            return;
        }

        for (int i = 0; i < BITE_COUNT; i++)
        {
            out.spawn(effect,
                bobber.x + random.nextGaussian() * BITE_SPREAD, bobber.y + 0.5D, bobber.z + random.nextGaussian() * BITE_SPREAD,
                random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED);
        }
    }
}
