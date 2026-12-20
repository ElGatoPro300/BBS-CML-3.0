package mchorse.bbs_mod.particles.preset;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * What Record event needs that does not depend on the game: the keys of the tracks made relative to the first of them, the id a name gives
 * to a file, and a free id when that one is taken. Pure Java.
 */
public final class ParticlePresetRecorder
{
    /** The id used when a name has no letter or digit in it. */
    public static final String FALLBACK_ID = "preset";

    private ParticlePresetRecorder()
    {}

    /**
     * Puts keys at ticks relative to the first of all of them: the earliest key of any track is tick 0, and the rest keep their distance to it.
     * The tracks come out with their keys in the order of their ticks, and a track with no keys is left out.
     */
    public static Map<String, List<ParticlePreset.Key>> relative(Map<String, List<ParticlePreset.Key>> absolute)
    {
        return relativeAll(List.of(absolute)).get(0);
    }

    /** Same for the tracks of several emitters: the first key of all of them is tick 0, so the emitters keep their distance in time. */
    public static List<Map<String, List<ParticlePreset.Key>>> relativeAll(List<Map<String, List<ParticlePreset.Key>>> absolute)
    {
        int first = Integer.MAX_VALUE;

        for (Map<String, List<ParticlePreset.Key>> emitter : absolute)
        {
            for (List<ParticlePreset.Key> keys : emitter.values())
            {
                for (ParticlePreset.Key key : keys)
                {
                    first = Math.min(first, key.tick());
                }
            }
        }

        List<Map<String, List<ParticlePreset.Key>>> all = new ArrayList<>();

        for (Map<String, List<ParticlePreset.Key>> emitter : absolute)
        {
            all.add(shift(emitter, first));
        }

        return all;
    }

    private static Map<String, List<ParticlePreset.Key>> shift(Map<String, List<ParticlePreset.Key>> absolute, int first)
    {
        Map<String, List<ParticlePreset.Key>> tracks = new LinkedHashMap<>();

        for (Map.Entry<String, List<ParticlePreset.Key>> track : absolute.entrySet())
        {
            if (track.getValue().isEmpty())
            {
                continue;
            }

            List<ParticlePreset.Key> keys = new ArrayList<>();

            for (ParticlePreset.Key key : track.getValue())
            {
                keys.add(new ParticlePreset.Key(key.tick() - first, key.value()));
            }

            keys.sort(Comparator.comparingInt(ParticlePreset.Key::tick));
            tracks.put(track.getKey(), keys);
        }

        return tracks;
    }

    /** @return the name written as the id of a file: lower case, with letters and digits, and an underscore between the words */
    public static String idOf(String name)
    {
        StringBuilder id = new StringBuilder();
        boolean gap = false;

        for (char character : name.trim().toLowerCase(Locale.ROOT).toCharArray())
        {
            if ((character >= 'a' && character <= 'z') || (character >= '0' && character <= '9'))
            {
                if (gap && id.length() > 0)
                {
                    id.append('_');
                }

                id.append(character);
                gap = false;
            }
            else
            {
                gap = true;
            }
        }

        return id.length() == 0 ? FALLBACK_ID : id.toString();
    }

    /** @return the id itself, or the id with the first number from 2 that is not taken */
    public static String freeId(String id, Predicate<String> taken)
    {
        String free = id;

        for (int number = 2; taken.test(free); number++)
        {
            free = id + "_" + number;
        }

        return free;
    }

    /** @return the preset of some emitters, with the name as the author typed it and no translation */
    public static ParticlePreset build(String category, String name, List<ParticlePreset.Emitter> emitters)
    {
        return new ParticlePreset(category.trim(), name.trim(), "", List.copyOf(emitters.subList(0, Math.min(emitters.size(), ParticlePreset.MAX_EMITTERS))));
    }
}
