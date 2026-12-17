package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Applies the live edits of the players to the copies of a film that the server keeps in memory. The disk is written
 * only by whole films: these copies follow single values and can lag behind the editors.
 */
public final class CollabFilmLiveEdits
{
    private static final Map<String, FilmEditLog> LOGS = new ConcurrentHashMap<>();

    public static void apply(String filmId, String branch, List<String> path, BaseType data)
    {
        for (Film film : copies(filmId, branch))
        {
            FilmPathResolver.applyToServerCopy(film, path, data);
        }
    }

    public static void moveReplay(String filmId, String branch, UUID player, int from, int to)
    {
        for (Film film : copies(filmId, branch))
        {
            film.replays.move(from, to);
        }

        record(filmId, branch, List.of("replays"), player);
    }

    public static void record(String filmId, String branch, List<String> relative, UUID player)
    {
        LOGS.computeIfAbsent(filmId + "|" + branch, (key) -> new FilmEditLog()).record(relative, player);
    }

    public static boolean isChangedByOther(String filmId, String branch, List<String> relative, UUID player)
    {
        FilmEditLog log = LOGS.get(filmId + "|" + branch);

        return log != null && log.isChangedByOther(relative, player);
    }

    public static void forget(String filmId)
    {
        LOGS.keySet().removeIf((key) -> key.startsWith(filmId + "|"));
    }

    public static void reset()
    {
        LOGS.clear();
    }

    /** The working film of the live sync and the one of the branch store, which are not always the same object */
    private static List<Film> copies(String filmId, String branch)
    {
        List<Film> films = new ArrayList<>(2);
        Film working = CollabFilmServer.getWorkingFilm(filmId, branch);
        Film stored = CollabFilmBranchBridge.working(filmId, branch);

        if (working != null)
        {
            films.add(working);
        }

        if (stored != null && stored != working)
        {
            films.add(stored);
        }

        return films;
    }

    private CollabFilmLiveEdits()
    {}
}
