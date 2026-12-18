package mchorse.bbs_mod.modifiers.particleeffects;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.particles.emission.ParticleEmitterSpec;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;

import java.util.Objects;

/** Turns the settings of the modifier into the emitter of the shared engine, with where it is. Pure Java. */
public final class ParticleEffectsSpecs
{
    private ParticleEffectsSpecs()
    {}

    /**
     * Where the particles are made from and how, relative to the foot of the form.
     *
     * @param spec    the emitter, with its places relative to {@code (x, y, z)}
     * @param x       where the area is centred, from the foot of the form
     */
    public record Emitter(ParticleEmitterSpec spec, float x, float y, float z)
    {}

    /**
     * @param hitboxWidth  the width of the hitbox of the form, used by an area that is not the own one
     * @param hitboxHeight the height of the hitbox
     * @param startTick    the tick a burst happens at; a continuous emitter counts from tick 0
     * @param atBone       whether the emitter is at a bone: without an own area it is a cube of the width of the hitbox around that
     *                     point, not the hitbox standing on the feet
     */
    public static Emitter of(ParticleEffectsSettings settings, String instanceId, float hitboxWidth, float hitboxHeight, int startTick, boolean atBone)
    {
        return of(settings, instanceId, hitboxWidth, hitboxHeight, startTick, 0, atBone);
    }

    /**
     * @param phase the tick a continuous emitter counts its frequency from (0 for one that follows the clock of the film, the start of an
     *              emitter of a Particle group)
     */
    public static Emitter of(ParticleEffectsSettings settings, String instanceId, float hitboxWidth, float hitboxHeight, int startTick, int phase, boolean atBone)
    {
        long seed = ParticleSeeds.scramble(Objects.hash(settings.seed(), instanceId));
        int start = settings.burst() ? startTick : phase;

        if (settings.ownArea())
        {
            return new Emitter(build(settings, seed, start, settings.shape(), settings.radius(), settings.areaX(), settings.areaY(), settings.areaZ()),
                settings.offsetX(), settings.offsetY(), settings.offsetZ());
        }

        float half = Math.max(0F, hitboxWidth) / 2F;
        float tall = atBone ? half : Math.max(0F, hitboxHeight) / 2F;

        return new Emitter(build(settings, seed, start, VanillaParticleForm.SHAPE_BOX, 0F, half, tall, half),
            settings.offsetX(), (atBone ? 0F : tall) + settings.offsetY(), settings.offsetZ());
    }

    /** Whether a burst happens at the tick of {@code now}: its count goes above 0 where it was 0 (or not a burst) before. */
    public static boolean burstStarts(ParticleEffectsSettings now, ParticleEffectsSettings before)
    {
        return now != null && now.burst() && now.count() > 0 && (before == null || !before.burst() || before.count() <= 0);
    }

    private static ParticleEmitterSpec build(ParticleEffectsSettings settings, long seed, int start, int shape, float radius,
        float areaX, float areaY, float areaZ)
    {
        return new ParticleEmitterSpec(settings.particle(), settings.arguments(), shape, radius, false, areaX, areaY, areaZ,
            settings.velocityX(), settings.velocityY(), settings.velocityZ(), settings.scatter(), settings.scatter(), settings.scatter(),
            settings.burst(), settings.count(), settings.frequency(), settings.chance(), start, seed);
    }
}
