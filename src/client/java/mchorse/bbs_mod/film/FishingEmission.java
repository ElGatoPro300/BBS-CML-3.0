package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.modifiers.rope.FishPhase;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingHabitat;
import mchorse.bbs_mod.modifiers.rope.FishingMotion;
import mchorse.bbs_mod.modifiers.rope.FishingParticles;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import org.joml.Vector3d;

/**
 * The particles a fishing line gives off in one tick, shaped as the ones of the game: loose splashes
 * while nothing bites, a wake that winds to the bobber while a fish approaches and a burst on the
 * bite. As in the game, the splashes and the wake only appear where the line lets them live, and
 * the second particle of each state is a bubble, which dies out of there. The random one is handed in, so the same tick can be given off again the same.
 */
final class FishingEmission
{
    /** Where the particles go. */
    @FunctionalInterface
    interface Spawner
    {
        /** @param bubble whether it only lives where the line lets its bubbles */
        void spawn(boolean bubble, ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz);
    }

    /** The splashes of the game while it waits. */
    private static final int SPLASH_COUNT = 2;
    private static final double SPLASH_SPREAD = 0.1D;
    private static final float SECONDARY_CHANCE = 0.15F;
    /** The bite of the game, for a bobber a quarter of a block wide. */
    private static final int BITE_COUNT = 6;
    private static final double BITE_SPREAD = 0.25D;
    private static final double BITE_SPEED = 0.2D;
    /** What the game gives off when a bobber goes into the water. */
    private static final int ENTRY_COUNT = 6;
    private static final double ENTRY_SPREAD = 0.25D;
    private static final double ENTRY_DRIFT = 0.2D;
    /** Slower than this in a tick, a bobber that floats up and down makes no splash. */
    private static final double ENTRY_SPEED = 0.08D;
    /** How far up the surface is looked for from a bobber under it. */
    private static final int SURFACE_SEARCH = 8;

    private FishingEmission()
    {}

    /**
     * @param bobber where the bobber is at that tick
     * @param way    the seed of the way the fish of this approach comes, the same all along it
     */
    static void emit(Spawner out, ClientLevel world, Vector3d bobber, FishingParticles particles, int way, RandomSource random)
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
        /* Once, as in the game: the bite lasts, its burst does not */
        else if (state == FishState.BITE && particles.phase().elapsed() < 1F)
        {
            burst(out, bobber, resolve(particles.bite().main()), false, random);
            burst(out, bobber, resolve(particles.bite().secondary()), true, random);
        }
    }

    /** Whether a bobber at the place is in the water, as the game tells it: its bottom under the surface. */
    static boolean wet(ClientLevel world, Vector3d place)
    {
        BlockPos pos = BlockPos.containing(place.x, place.y, place.z);
        FluidState fluid = world.getFluidState(pos);

        return fluid.is(FluidTags.WATER) && place.y + 0.001D < pos.getY() + fluid.getHeight(world, pos);
    }

    /**
     * Whether the bobber went into the water between the places of two ticks, fast enough to splash.
     *
     * @param before the place of the tick before, {@code null} when the line was not there
     */
    static boolean entered(ClientLevel world, Vector3d before, Vector3d now)
    {
        return before != null && before.distanceSquared(now) > ENTRY_SPEED * ENTRY_SPEED && !wet(world, before) && wet(world, now);
    }

    /** @param velocity how far the bobber went in the tick that took it into the water */
    static void enter(Spawner out, Vector3d bobber, Vector3d velocity, FishingParticles particles, RandomSource random)
    {
        splashIn(out, bobber, velocity, resolve(particles.entry().secondary()), true, ENTRY_DRIFT, random);
        splashIn(out, bobber, velocity, resolve(particles.entry().main()), false, 0D, random);
    }

    private static void splashIn(Spawner out, Vector3d bobber, Vector3d velocity, ParticleOptions effect, boolean bubble, double drift, RandomSource random)
    {
        if (effect == null)
        {
            return;
        }

        double y = Math.floor(bobber.y) + 1D;

        for (int i = 0; i < ENTRY_COUNT; i++)
        {
            double x = bobber.x + (random.nextDouble() * 2D - 1D) * ENTRY_SPREAD;
            double z = bobber.z + (random.nextDouble() * 2D - 1D) * ENTRY_SPREAD;

            out.spawn(bubble, effect, x, y, z, velocity.x, velocity.y - random.nextDouble() * drift, velocity.z);
        }
    }

    /** Whether the line lets its bubbles live at a place of the world. */
    static boolean lets(ClientLevel world, FishingHabitat habitat, double x, double y, double z)
    {
        BlockState state = world.getBlockState(BlockPos.containing(x, y, z));
        Fluid fluid = state.getFluidState().getType();
        String block = state.isAir() ? "minecraft:air" : BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

        if (fluid instanceof FlowingFluid flowing)
        {
            FluidState source = flowing.getSource();

            if (!source.isEmpty())
            {
                fluid = source.getType();
            }
        }

        return habitat.lets(block, state.getFluidState().isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(fluid).toString());
    }

    /** The particle of the game for the stored one, {@code null} when it does not name one. */
    static ParticleOptions resolve(FishingParticles.Particle particle)
    {
        ParticleSettings settings = new ParticleSettings();

        settings.particle = Identifier.tryParse(particle.id());
        settings.arguments = particle.arguments();

        return VanillaParticleEffects.resolve(settings);
    }

    /** Where the particles of the game show: over the water the bobber is in, else just over the bobber. */
    private static double surface(ClientLevel world, Vector3d bobber)
    {
        BlockPos.MutableBlockPos pos = BlockPos.containing(bobber.x, bobber.y, bobber.z).mutable();

        if (world.getFluidState(pos).isEmpty())
        {
            return bobber.y + 0.1D;
        }

        for (int i = 0; i < SURFACE_SEARCH && !world.getFluidState(pos.above()).isEmpty(); i++)
        {
            pos.move(0, 1, 0);
        }

        return pos.getY() + 1D;
    }

    /** A particle that is not pushed, when there is one. */
    private static void still(Spawner out, boolean bubble, ParticleOptions effect, double x, double y, double z)
    {
        if (effect != null)
        {
            out.spawn(bubble, effect, x, y, z, 0D, 0D, 0D);
        }
    }

    /** Now and then a splash somewhere around, more often as the fish is about to come. */
    private static void splash(Spawner out, ClientLevel world, Vector3d bobber, FishingParticles particles, RandomSource random)
    {
        FishingParticles.Splashes splashes = particles.splashes();

        if (random.nextFloat() >= FishingMotion.splashChance(splashes.chance(), particles.phase()))
        {
            return;
        }

        ParticleOptions main = resolve(particles.waiting().main());
        ParticleOptions secondary = resolve(particles.waiting().secondary());
        float angle = random.nextFloat() * MathUtils.PI * 2F;
        float away = splashes.near() + random.nextFloat() * Math.max(0F, splashes.far() - splashes.near());
        double x = bobber.x + Math.sin(angle) * away;
        double y = surface(world, bobber);
        double z = bobber.z + Math.cos(angle) * away;
        int count = SPLASH_COUNT + random.nextInt(2);

        /* The game looks under the splash for the water it is of */
        if (!lets(world, particles.habitat(), x, y - 1D, z))
        {
            return;
        }

        for (int i = 0; i < count; i++)
        {
            double atX = x + random.nextGaussian() * SPLASH_SPREAD;
            double atZ = z + random.nextGaussian() * SPLASH_SPREAD;

            still(out, false, main, atX, y, atZ);
            still(out, true, secondary, atX, y, atZ);
        }
    }

    private static void approach(Spawner out, ClientLevel world, Vector3d bobber, FishingParticles particles, int way, RandomSource random)
    {
        ParticleOptions main = resolve(particles.approaching().main());
        ParticleOptions secondary = resolve(particles.approaching().secondary());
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

        if (!lets(world, particles.habitat(), x, y - 1D, z))
        {
            return;
        }

        /* Now and then, under the wake: the bubbles of the game */
        if (random.nextFloat() < SECONDARY_CHANCE)
        {
            still(out, true, secondary, x + random.nextGaussian() * sin, y - 0.1D + random.nextGaussian() * 0.1D, z + random.nextGaussian() * cos);
        }

        if (main != null)
        {
            out.spawn(false, main, x, y, z, sideX, 0.01D, -sideZ);
            out.spawn(false, main, x, y, z, -sideX, 0.01D, sideZ);
        }
    }

    private static void burst(Spawner out, Vector3d bobber, ParticleOptions effect, boolean bubble, RandomSource random)
    {
        if (effect == null)
        {
            return;
        }

        for (int i = 0; i < BITE_COUNT; i++)
        {
            out.spawn(bubble, effect,
                bobber.x + random.nextGaussian() * BITE_SPREAD, bobber.y + 0.5D, bobber.z + random.nextGaussian() * BITE_SPREAD,
                random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED, random.nextGaussian() * BITE_SPEED);
        }
    }
}
