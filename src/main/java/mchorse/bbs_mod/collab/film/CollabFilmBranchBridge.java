package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;

import java.util.UUID;

/**
 * Pluggable seam decoupling live film sync/undo/snapshots (Wave 4) from multi-branch working
 * copies (Wave 5). Defaults to reading and writing directly through {@link BBSMod#getFilms()}.
 */
public final class CollabFilmBranchBridge
{
    public static final String DEFAULT_BRANCH = "main";

    private static volatile Handler handler;

    public static void setHandler(Handler customHandler)
    {
        handler = customHandler;
    }

    public static String defaultBranch(String filmId)
    {
        Handler h = handler;

        return h != null ? h.defaultBranch(filmId) : DEFAULT_BRANCH;
    }

    public static String branchOf(String filmId, UUID playerId)
    {
        Handler h = handler;

        if (h == null || playerId == null)
        {
            return defaultBranch(filmId);
        }

        return h.branchOf(filmId, playerId);
    }

    public static Film working(String filmId, String branch)
    {
        Handler h = handler;

        return h != null ? h.working(filmId, branch) : BBSMod.getFilms().load(filmId);
    }

    public static void setWorking(String filmId, String branch, MapType data)
    {
        Handler h = handler;

        if (h != null)
        {
            h.setWorking(filmId, branch, data);
        }
    }

    public static void syncWorkspace(String filmId, String branch, MapType data)
    {
        Handler h = handler;

        if (h != null)
        {
            h.syncWorkspace(filmId, branch, data);
        }
    }

    /** @return whether what is on the disk is the working film */
    public static boolean save(String filmId, String branch, Film workingFilm)
    {
        Handler h = handler;

        if (h != null)
        {
            return h.save(filmId, branch, workingFilm);
        }

        return workingFilm != null && BBSMod.getFilms().save(filmId, workingFilm.toData().asMap());
    }

    public static boolean isDefaultBranch(String filmId, String branch)
    {
        Handler h = handler;

        return h != null ? h.isDefaultBranch(filmId, branch) : DEFAULT_BRANCH.equals(branch) || branch == null || branch.isEmpty();
    }

    private CollabFilmBranchBridge()
    {}

    public interface Handler
    {
        String defaultBranch(String filmId);

        String branchOf(String filmId, UUID playerId);

        boolean isDefaultBranch(String filmId, String branch);

        Film working(String filmId, String branch);

        void setWorking(String filmId, String branch, MapType data);

        default void syncWorkspace(String filmId, String branch, MapType data)
        {
            this.setWorking(filmId, branch, data);
        }

        /** @return whether what is on the disk is the working film, also when it already was */
        boolean save(String filmId, String branch, Film workingFilm);
    }
}
