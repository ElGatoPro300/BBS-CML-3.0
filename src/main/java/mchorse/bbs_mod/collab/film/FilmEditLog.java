package mchorse.bbs_mod.collab.film;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who changed which parts of one film last, to tell an undo that would revert the work of another player from one
 * whose server copy merely lags behind the editor. Paths are relative to the film.
 */
public final class FilmEditLog
{
    private final Map<List<String>, Edit> edits = new HashMap<>();
    private long sequence;

    public void record(List<String> path, UUID player)
    {
        /* A newer write of a part covers the older ones inside it */
        this.edits.keySet().removeIf((other) -> other.size() >= path.size() && FilmSyncPaths.overlaps(other, path));
        this.edits.put(new ArrayList<>(path), new Edit(player, ++this.sequence));
    }

    /** Whether another player wrote something of this path since the given player last wrote all of it */
    public boolean isChangedByOther(List<String> path, UUID player)
    {
        long own = 0L;

        for (Map.Entry<List<String>, Edit> entry : this.edits.entrySet())
        {
            if (entry.getValue().player.equals(player) && entry.getKey().size() <= path.size() && FilmSyncPaths.overlaps(entry.getKey(), path))
            {
                own = Math.max(own, entry.getValue().sequence);
            }
        }

        for (Map.Entry<List<String>, Edit> entry : this.edits.entrySet())
        {
            if (!entry.getValue().player.equals(player) && entry.getValue().sequence > own && FilmSyncPaths.overlaps(entry.getKey(), path))
            {
                return true;
            }
        }

        return false;
    }

    private record Edit(UUID player, long sequence)
    {}
}
