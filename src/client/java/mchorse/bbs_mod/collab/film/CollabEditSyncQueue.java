package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Debounced outbound value-edit queue for live collaborative film synchronization.
 *
 * <p>Local undo-tracked edits collect here and flush on {@code UIFilmUndoHandler} timer
 * ticks or explicitly before saves/undo sealing so peers receive compact incremental diffs
 * without flooding the server during continuous dragging.</p>
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabEditSyncQueue
{
    private static final Set<BaseValue> PENDING = new LinkedHashSet<>();
    private static boolean dirtySinceLastSave;
    private static long editVersion;

    public static void add(BaseValue value)
    {
        if (value == null)
        {
            return;
        }

        PENDING.add(value);
        dirtySinceLastSave = true;
        editVersion++;
    }

    public static void markChanged()
    {
        dirtySinceLastSave = true;
        editVersion++;
    }

    public static void markCommitted()
    {
        dirtySinceLastSave = false;
        editVersion++;
    }

    public static long editVersion()
    {
        return editVersion;
    }

    public static void flushNow(UIFilmPanel panel)
    {
        flush(panel);
    }

    public static boolean hasDirtyEdits()
    {
        return dirtySinceLastSave;
    }

    public static boolean contains(BaseValue value)
    {
        return value != null && PENDING.contains(value);
    }

    public static void removeAll(Collection<BaseValue> values)
    {
        if (values != null && !values.isEmpty())
        {
            PENDING.removeAll(values);
        }
    }

    public static void flush(UIFilmPanel panel)
    {
        if (PENDING.isEmpty() || panel == null || panel.getData() == null)
        {
            PENDING.clear();

            return;
        }

        Film film = panel.getData();
        String filmId = film.getId();

        if (filmId == null || filmId.isEmpty() || film.getEditBinding() != null)
        {
            PENDING.clear();

            return;
        }

        for (BaseValue value : PENDING)
        {
            if (!FilmPathResolver.isIgnoredEditPath(value))
            {
                CollabFilmClientNetwork.sendFilmDataSync(filmId, value);
            }
        }

        PENDING.clear();
    }

    public static void clear()
    {
        PENDING.clear();
    }

    public static void reset()
    {
        PENDING.clear();
        dirtySinceLastSave = false;
        editVersion++;
    }

    private CollabEditSyncQueue()
    {}
}
