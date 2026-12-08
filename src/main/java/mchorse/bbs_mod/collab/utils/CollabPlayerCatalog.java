package mchorse.bbs_mod.collab.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Pure domain player entry filtering and ordering shared by collaborative pickers
 * (Co-op invites, asset lock whitelists/blacklists, and presence lists).
 */
public final class CollabPlayerCatalog
{
    public static final class Entry
    {
        public final UUID id;
        public final String name;
        public final boolean online;
        public final String detail;

        public Entry(UUID id, String name, boolean online, String detail)
        {
            this.id = id;
            this.name = name == null ? "" : name;
            this.online = online;
            this.detail = detail == null ? "" : detail;
        }
    }

    public static List<Entry> filterAndSort(Collection<Entry> entries, String query)
    {
        List<Entry> result = new ArrayList<>();

        if (entries == null || entries.isEmpty())
        {
            return result;
        }

        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        for (Entry entry : entries)
        {
            if (entry == null || entry.id == null)
            {
                continue;
            }

            if (needle.isEmpty()
                || entry.name.toLowerCase(Locale.ROOT).contains(needle)
                || entry.detail.toLowerCase(Locale.ROOT).contains(needle))
            {
                result.add(entry);
            }
        }

        result.sort((a, b) ->
        {
            if (a.online != b.online)
            {
                return a.online ? -1 : 1;
            }

            return a.name.compareToIgnoreCase(b.name);
        });

        return result;
    }

    public static int countSelected(Collection<Entry> entries, Set<UUID> selected)
    {
        if (entries == null || selected == null || selected.isEmpty())
        {
            return 0;
        }

        int count = 0;

        for (Entry entry : entries)
        {
            if (entry != null && entry.id != null && selected.contains(entry.id))
            {
                count += 1;
            }
        }

        return count;
    }

    private CollabPlayerCatalog()
    {}
}
