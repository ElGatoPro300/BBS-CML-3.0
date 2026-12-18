package mchorse.bbs_mod.forms.forms.particlegroup;

import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;

import java.util.function.Function;

/**
 * What one emitter of a Particle group gives off at a tick, in the terms the emission shared with the Particle effects modifier works
 * in. Each value is the keyed one at that tick when there is a key, else the one the emitter stores. Pure Java.
 */
public final class ParticleGroupSettings
{
    private ParticleGroupSettings()
    {}

    /**
     * @param enabled  whether the emitter is on
     * @param start    the tick it starts at
     * @param settings what it gives off, always with an area of its own: a group has no hitbox to take one from
     */
    public record Resolved(boolean enabled, int start, ParticleEffectsSettings settings)
    {}

    /**
     * The emitter at a tick.
     *
     * @param keyed the keyed value of a track of the emitter at that tick (a number, a boolean or a text), by the name of the value;
     *              {@code null} for a value with no keys, or for no keys at all
     */
    public static Resolved resolve(ParticleEmitterEntry entry, Function<String, Object> keyed)
    {
        Function<String, Object> keys = keyed == null ? (name) -> null : keyed;

        return new Resolved(
            flag(keys, "enabled", entry.enabled.get()), whole(keys, "start", entry.start.get()),
            new ParticleEffectsSettings(
                text(keys, "particle", entry.particle.get()), text(keys, "arguments", entry.arguments.get()),
                flag(keys, "burst", entry.burst.get()), Math.max(0, whole(keys, "count", entry.count.get())),
                Math.max(1, whole(keys, "frequency", entry.frequency.get())), Math.max(0F, Math.min(1F, number(keys, "chance", entry.chance.get()))),
                true, whole(keys, "shape", entry.shape.get()), Math.max(0F, number(keys, "radius", entry.radius.get())),
                Math.max(0F, number(keys, "area_x", entry.areaX.get())), Math.max(0F, number(keys, "area_y", entry.areaY.get())),
                Math.max(0F, number(keys, "area_z", entry.areaZ.get())),
                number(keys, "offset_x", entry.offsetX.get()), number(keys, "offset_y", entry.offsetY.get()), number(keys, "offset_z", entry.offsetZ.get()),
                number(keys, "velocity_x", entry.velocityX.get()), number(keys, "velocity_y", entry.velocityY.get()),
                number(keys, "velocity_z", entry.velocityZ.get()), Math.max(0F, number(keys, "scatter", entry.scatter.get())),
                whole(keys, "seed", entry.seed.get())));
    }

    /**
     * Whether the emitter gives particles off at this tick: it is on, its start has come, and a burst is only at its start.
     *
     * @param burstEvery for a burst that is shown again and again (the editor preview, which has nothing to start it twice), the ticks
     *                   between two; 0 for a burst that happens once
     */
    public static boolean runsAt(Resolved emitter, int tick, int burstEvery)
    {
        if (!emitter.enabled() || tick < emitter.start())
        {
            return false;
        }

        int age = tick - emitter.start();

        return !emitter.settings().burst() || (burstEvery > 0 ? age % burstEvery == 0 : age == 0);
    }

    private static float number(Function<String, Object> keys, String name, float stored)
    {
        return keys.apply(name) instanceof Number number ? number.floatValue() : stored;
    }

    private static int whole(Function<String, Object> keys, String name, int stored)
    {
        return keys.apply(name) instanceof Number number ? Math.round(number.floatValue()) : stored;
    }

    private static boolean flag(Function<String, Object> keys, String name, boolean stored)
    {
        return keys.apply(name) instanceof Boolean value ? value : stored;
    }

    private static String text(Function<String, Object> keys, String name, String stored)
    {
        return keys.apply(name) instanceof String value ? value : stored;
    }
}
