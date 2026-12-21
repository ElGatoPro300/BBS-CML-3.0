package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleGroupSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the emitters of a Particle group into the events of a Particle stream: each tick an emitter gives particles off at is an event with
 * the place, the count and the spread of that tick, so keys, windows and paths are all baked in. An emitter as the capture writes it (a
 * point with an area, or one particle with a push) comes back as the packet it was; anything else (a box, a sphere, a ring or a cone, a
 * chance, a push with a spread) is read as the nearest packet, and the result says how many emitters were approximate. Pure Java.
 */
public final class ParticleGroupStreams
{
    /** The most events a stream made from a group holds. */
    public static final int LIMIT = 400_000;

    /** The value of a track of an emitter at a tick, or {@code null} when the track has no keys. */
    public interface Keyed
    {
        Object at(ParticleEmitterEntry entry, String name, int tick);
    }

    /**
     * What a conversion makes.
     *
     * @param approximate how many of the emitters that gave particles off were not a packet and were read as the nearest one
     * @param emitters    how many emitters gave particles off at least once
     * @param cut         whether the events reached {@link #LIMIT} and the rest was left out
     */
    public record Result(ParticleStream stream, int emitters, int approximate, boolean cut)
    {}

    private ParticleGroupStreams()
    {}

    /**
     * @param entries the emitters to convert
     * @param keyed   the keyed value of a track at a tick
     * @param endTick the last tick looked at, which is where an emitter with no end stops
     */
    public static Result convert(List<ParticleEmitterEntry> entries, Keyed keyed, int endTick)
    {
        Map<String, Integer> indices = new LinkedHashMap<>();
        List<ParticleStream.Kind> kinds = new ArrayList<>();
        List<ParticleStream.Event> events = new ArrayList<>();
        int made = 0;
        int approximate = 0;
        boolean cut = false;

        for (ParticleEmitterEntry entry : entries)
        {
            int before = events.size();
            boolean[] rough = {false};

            for (int tick = 0; tick <= endTick && !cut; tick++)
            {
                int at = tick;
                ParticleGroupSettings.Resolved resolved = ParticleGroupSettings.resolve(entry, (name) -> keyed.at(entry, name, at));
                ParticleEffectsSettings settings = resolved.settings();

                if (!ParticleGroupSettings.runsAt(resolved, tick, 0) || !settings.burst() && (tick - resolved.start()) % settings.frequency() != 0)
                {
                    continue;
                }

                String key = settings.particle() + '\u0000' + settings.arguments();
                Integer index = indices.get(key);

                if (index == null)
                {
                    index = kinds.size();
                    indices.put(key, index);
                    kinds.add(new ParticleStream.Kind(settings.particle(), settings.arguments()));
                }

                fire(events, settings, tick, index, rough);
                cut = events.size() >= LIMIT;
            }

            if (events.size() > before)
            {
                made += 1;
                approximate += rough[0] ? 1 : 0;
            }
        }

        return new Result(ParticleStream.of(kinds, events), made, approximate, cut);
    }

    /** The events of one tick of an emitter; {@code rough} is set when the emitter is not a packet. */
    private static void fire(List<ParticleStream.Event> events, ParticleEffectsSettings s, int tick, int kind, boolean[] rough)
    {
        int count = s.count();
        float box = PacketParticleEvent.BOX_PER_SIGMA;
        boolean point = s.shape() == VanillaParticleForm.SHAPE_POINT && s.radius() == 0F;
        float areaX = s.areaX();
        float areaY = s.areaY();
        float areaZ = s.areaZ();

        if (!point)
        {
            /* A box, a sphere, a ring or a cone is read as a point that spreads over the box it fills */
            rough[0] = true;
            if (s.shape() != VanillaParticleForm.SHAPE_BOX)
            {
                areaX = s.radius();
                areaY = s.shape() == VanillaParticleForm.SHAPE_SPHERE ? s.radius() : 0F;
                areaZ = s.radius();
            }
        }

        if (s.chance() < 1F)
        {
            rough[0] = true;
            count = Math.round(count * s.chance());
        }

        if (count <= 0)
        {
            return;
        }

        boolean spread = areaX != 0F || areaY != 0F || areaZ != 0F || s.scatter() != 0F;
        boolean push = s.velocityX() != 0F || s.velocityY() != 0F || s.velocityZ() != 0F;

        if (!spread)
        {
            /* Particles that all go the same way: one packet for each, which a packet with a count cannot say */
            for (int i = 0; i < count; i++)
            {
                events.add(new ParticleStream.Event(tick, kind, s.offsetX(), s.offsetY(), s.offsetZ(), s.velocityX(), s.velocityY(), s.velocityZ(), 1F, 0));
            }

            return;
        }

        if (push)
        {
            /* A push with a spread is not a packet: the push is left out */
            rough[0] = true;
        }

        events.add(new ParticleStream.Event(tick, kind, s.offsetX(), s.offsetY(), s.offsetZ(), areaX / box, areaY / box, areaZ / box, s.scatter() / box, count));
    }
}
