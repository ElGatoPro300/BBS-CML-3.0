package mchorse.bbs_mod.film.capture;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The particle types a take records from the packets of the server, as the author typed them: ids separated by commas, spaces or
 * semicolons, with or without the {@code minecraft:} namespace. An empty list records every type. Pure Java.
 */
public final class ParticleTypeFilter
{
    private static final String DEFAULT_NAMESPACE = "minecraft:";

    private ParticleTypeFilter()
    {}

    /** @return the ids of the text in their order, each with its namespace; empty for a text with none */
    public static Set<String> parse(String text)
    {
        Set<String> types = new LinkedHashSet<>();

        if (text == null)
        {
            return types;
        }

        for (String part : text.split("[,;\\s]+"))
        {
            String id = part.trim().toLowerCase(Locale.ROOT);

            if (!id.isEmpty())
            {
                types.add(id.indexOf(':') < 0 ? DEFAULT_NAMESPACE + id : id);
            }
        }

        return types;
    }

    /** @param types what {@link #parse} gave; empty accepts every type */
    public static boolean accepts(Set<String> types, String particle)
    {
        return accepts(types, false, particle);
    }

    /** @param exclude whether the types are the ones left out, and not the only ones accepted; with none, every type is accepted either way */
    public static boolean accepts(Set<String> types, boolean exclude, String particle)
    {
        return types.isEmpty() || types.contains(particle) != exclude;
    }
}
