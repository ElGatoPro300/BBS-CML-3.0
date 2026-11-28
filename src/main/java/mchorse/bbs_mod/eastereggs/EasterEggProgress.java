package mchorse.bbs_mod.eastereggs;

import mchorse.bbs_mod.BBSSettings;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Domain persistence for unlocked easter eggs / achievements.
 *
 * <p>Backed by a single comma-separated {@code ValueString} in {@link BBSSettings}
 * (same pattern as {@code ProjectTrail}) so progress survives restarts without
 * custom NBT/JSON boilerplate.</p>
 */
public final class EasterEggProgress
{
    private static final String SEPARATOR = ",";

    private EasterEggProgress()
    {}

    public static boolean isUnlocked(String id)
    {
        return id != null && !id.isEmpty() && getUnlockedIds().contains(id);
    }

    /**
     * Marks an easter egg as unlocked.
     *
     * @return {@code true} if this was the first time it was unlocked.
     */
    public static boolean unlock(String id)
    {
        if (id == null || id.isEmpty())
        {
            return false;
        }

        Set<String> ids = getUnlockedIds();

        if (!ids.add(id))
        {
            return false;
        }

        save(ids);

        return true;
    }

    public static Set<String> getUnlockedIds()
    {
        Set<String> ids = new LinkedHashSet<>();

        if (BBSSettings.unlockedEasterEggs == null)
        {
            return ids;
        }

        String raw = BBSSettings.unlockedEasterEggs.get();

        if (raw == null || raw.isEmpty())
        {
            return ids;
        }

        for (String token : raw.split(SEPARATOR))
        {
            String trimmed = token.trim();

            if (!trimmed.isEmpty())
            {
                ids.add(trimmed);
            }
        }

        return ids;
    }

    public static int getUnlockedCount()
    {
        int count = 0;
        Set<String> unlocked = getUnlockedIds();

        for (EasterEggDefinition definition : EasterEggRegistry.all())
        {
            if (unlocked.contains(definition.id()))
            {
                count += 1;
            }
        }

        return count;
    }

    public static int getTotalCount()
    {
        return EasterEggRegistry.all().size();
    }

    private static void save(Set<String> ids)
    {
        if (BBSSettings.unlockedEasterEggs != null)
        {
            BBSSettings.unlockedEasterEggs.set(String.join(SEPARATOR, ids));
        }
    }
}
