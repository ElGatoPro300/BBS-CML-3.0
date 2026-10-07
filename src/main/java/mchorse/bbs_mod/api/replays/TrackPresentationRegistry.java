package mchorse.bbs_mod.api.replays;

import mchorse.bbs_mod.api.FormPropertyAliases;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Instance-owned registry with explicit replacements and hierarchy validation. */
public final class TrackPresentationRegistry
{
    private final Map<String, TrackPresentation> entries = new LinkedHashMap<>();
    private boolean frozen;

    public void register(TrackPresentation presentation)
    {
        if (this.entries.containsKey(presentation.id()))
        {
            throw new IllegalArgumentException("Duplicate track presentation: " + presentation.id());
        }

        this.replace(presentation);
    }

    public void replace(TrackPresentation presentation)
    {
        if (this.frozen)
        {
            throw new IllegalStateException("Track presentation registration is closed");
        }

        this.entries.put(presentation.id(), presentation);
    }

    public TrackPresentation get(String id)
    {
        if (this.entries.isEmpty())
        {
            return null;
        }

        String canonical = FormPropertyAliases.resolvePath(id);
        TrackPresentation result = this.entries.get(canonical);

        if (result == null)
        {
            /* Remove only numeric bodypart prefixes; bone paths remain intact. */
            result = this.entries.get(canonical.replaceFirst("^(?:[0-9]+/)+", ""));
        }

        return result;
    }

    public void freeze()
    {
        this.entries.values().forEach(this::validate);
        this.frozen = true;
    }

    /** Startup hosts can reject malformed hierarchies without preventing unrelated addons from loading. */
    public Map<String, String> freezeValid()
    {
        Map<String, String> failures = new LinkedHashMap<>();
        boolean changed;

        do
        {
            changed = false;

            for (TrackPresentation entry : List.copyOf(this.entries.values()))
            {
                try
                {
                    this.validate(entry);
                }
                catch (IllegalArgumentException e)
                {
                    failures.put(entry.id(), e.getMessage());
                    this.entries.remove(entry.id());
                    changed = true;
                }
            }
        }
        while (changed);

        this.frozen = true;

        return Collections.unmodifiableMap(failures);
    }

    private void validate(TrackPresentation entry)
    {
        Set<String> visited = new HashSet<>();
        TrackPresentation current = entry;

        while (current != null && !current.parentId().isEmpty())
        {
            if (!visited.add(current.id()))
            {
                throw new IllegalArgumentException("Cyclic track hierarchy: " + entry.id());
            }

            current = this.entries.get(current.parentId());

            if (current == null)
            {
                throw new IllegalArgumentException("Missing parent presentation: " + entry.parentId());
            }

            if (!current.groupId().equals(entry.groupId()))
            {
                throw new IllegalArgumentException("Parent and child must share a track group: " + entry.id());
            }
        }
    }
}
