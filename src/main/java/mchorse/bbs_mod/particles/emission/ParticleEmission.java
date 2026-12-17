package mchorse.bbs_mod.particles.emission;

import mchorse.bbs_mod.forms.forms.utils.ParticleShapeSampler;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What an emitter gives off at one tick: the same tick of the same emitter always gives the same particles. Places and
 * pushes are relative to the emitter. Pure Java.
 */
public final class ParticleEmission
{
    private ParticleEmission()
    {}

    /**
     * @param seed what the game's own random of the particle is made from, so it grows the same way every time
     */
    public record Spawn(float x, float y, float z, float vx, float vy, float vz, long seed)
    {}

    public static List<Spawn> spawns(ParticleEmitterSpec spec, int tick)
    {
        int age = tick - spec.startTick();

        boolean due = spec.burst() ? age == 0 : age >= 0 && age % spec.frequency() == 0;

        if (!due || spec.count() == 0)
        {
            return List.of();
        }

        Random random = new Random(ParticleSeeds.tick(spec.seed(), tick));

        if (spec.chance() < 1F && random.nextFloat() >= spec.chance())
        {
            return List.of();
        }

        List<Spawn> spawns = new ArrayList<>(spec.count());
        float[] offset = new float[3];

        for (int i = 0; i < spec.count(); i++)
        {
            ParticleShapeSampler.sampleOffset(spec.shape(), spec.radius(), spec.shell(),
                spec.areaX(), spec.areaY(), spec.areaZ(), random, offset);

            spawns.add(new Spawn(offset[0], offset[1], offset[2],
                scatter(spec.velocityX(), spec.scatterX(), random),
                scatter(spec.velocityY(), spec.scatterY(), random),
                scatter(spec.velocityZ(), spec.scatterZ(), random),
                random.nextLong()));
        }

        return spawns;
    }

    private static float scatter(float velocity, float scatter, Random random)
    {
        return scatter == 0F ? velocity : velocity + (random.nextFloat() * 2F - 1F) * scatter;
    }
}
