package mchorse.bbs_mod.collab.film;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who is recording each film and which replay a finished take belongs to, without anything of the game (checked in
 * {@code tools/check_recording_takes.py}). A take starts by sending the film as the server must hold it, which replaces the
 * working film: while another player's take of the same film is running that would throw away what the first one has sent, so
 * a second take is not given the baseline. A take that never finishes (a player that left) stops counting after a while.
 */
public final class RecordingTakes
{
    /** A take that sent no baseline or finish for this long is taken as abandoned. */
    public static final long STALE_MS = 15L * 60L * 1000L;

    private final Map<String, Map<UUID, Long>> takes = new HashMap<>();

    /**
     * @return whether the player may start a take of the film: false when another player has one running
     */
    public synchronized boolean begin(String filmId, UUID player, long now)
    {
        Map<UUID, Long> film = this.takes.computeIfAbsent(filmId, (key) -> new HashMap<>());

        film.values().removeIf((started) -> now - started > STALE_MS);

        for (UUID other : film.keySet())
        {
            if (!other.equals(player))
            {
                return false;
            }
        }

        film.put(player, now);

        return true;
    }

    public synchronized void end(String filmId, UUID player)
    {
        Map<UUID, Long> film = this.takes.get(filmId);

        if (film != null)
        {
            film.remove(player);

            if (film.isEmpty())
            {
                this.takes.remove(filmId);
            }
        }
    }

    /** The player is gone, and so is any take they had running. */
    public synchronized void endAll(UUID player)
    {
        this.takes.values().forEach((film) -> film.remove(player));
        this.takes.values().removeIf(Map::isEmpty);
    }

    public synchronized void clear()
    {
        this.takes.clear();
    }

    /**
     * The index of the replay a finished take belongs to. The take names the replay by its uid, which does not move when
     * another player adds or removes replays while it runs; the index of the client is the way only for a replay that has
     * no uid yet (the server holds none for it) and still stands where the client saw it.
     *
     * @param uids the uid of each replay of the film of the server, empty for a replay that has none
     * @return the index, or -1 when the replay is not there any more
     */
    public static int resolve(List<String> uids, int index, String uid)
    {
        int found = uid == null || uid.isEmpty() ? -1 : uids.indexOf(uid);

        if (found >= 0)
        {
            return found;
        }

        return index >= 0 && index < uids.size() && uids.get(index).isEmpty() ? index : -1;
    }
}
