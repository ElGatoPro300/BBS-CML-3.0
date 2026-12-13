package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Follows a mob that turns into another one (a zombie villager that is cured): the replay of
 * the old entity is hidden and the successor is captured under the same group as soon as it
 * shows up. Three things are tracked, each for {@link #PENDING_TICKS} ticks: successors the
 * server announced by id, searches around the place where a mob vanished, and the mobs that
 * vanished in silence (so a late announcement can still be matched with them).
 */
public final class ConversionTracker
{
    public static final int PENDING_TICKS = 40;
    public static final double SCAN_RADIUS = 1.5D;
    public static final int SUCCESSOR_MAX_AGE = 5;

    /** What the successor inherits from the replay of the old entity. */
    public record Inherit(String group, boolean vanillaPlayback)
    {
        public Inherit
        {
            group = group == null ? "" : group;
        }
    }

    /** The world queries the tracker needs, given by the adapter. */
    public interface Resolver
    {
        boolean exists(int entityId);

        /** The id of the best successor candidate around a point, or -1. */
        int findNear(double x, double y, double z);
    }

    /** What happens to a successor that was found. */
    public interface Sink
    {
        void capture(int entityId, Inherit inherit);
    }

    private static final class Pending
    {
        final Inherit inherit;
        int ticksRemaining = PENDING_TICKS;

        Pending(Inherit inherit)
        {
            this.inherit = inherit;
        }
    }

    private static final class Scan
    {
        final double x;
        final double y;
        final double z;
        final Inherit inherit;
        int ticksRemaining = PENDING_TICKS;

        Scan(double x, double y, double z, Inherit inherit)
        {
            this.x = x;
            this.y = y;
            this.z = z;
            this.inherit = inherit;
        }
    }

    private final Map<Integer, Pending> successors = new HashMap<>();
    private final List<Scan> scans = new ArrayList<>();
    private final Map<Integer, Pending> recentRemovals = new HashMap<>();

    public boolean isEmpty()
    {
        return this.successors.isEmpty() && this.scans.isEmpty();
    }

    /** A candidate is fresh when it spawned a moment ago: an old mob is not a successor. */
    public static boolean isFreshSuccessor(int entityAge)
    {
        return entityAge <= SUCCESSOR_MAX_AGE;
    }

    /** The server said the old entity became this one, which is not in the world yet. */
    public void expectSuccessor(int newEntityId, Inherit inherit)
    {
        this.successors.put(newEntityId, new Pending(inherit));
    }

    /** A mob vanished at a place: look around it for a successor in the next ticks. */
    public void searchAround(double x, double y, double z, Inherit inherit)
    {
        this.scans.add(new Scan(x, y, z, inherit));
    }

    /** A mob vanished in silence; remembered in case the server announces its conversion later. */
    public void rememberRemoval(int oldEntityId, Inherit inherit)
    {
        this.recentRemovals.put(oldEntityId, new Pending(inherit));
    }

    /** Takes back what the removed mob passes on, if it was remembered. */
    public Inherit takeRemoval(int oldEntityId)
    {
        Pending pending = this.recentRemovals.remove(oldEntityId);

        return pending == null ? null : pending.inherit;
    }

    public void forgetRemoval(int oldEntityId)
    {
        this.recentRemovals.remove(oldEntityId);
    }

    /** One tick: capture what showed up and let the rest run out of time. */
    public void tick(Resolver resolver, Sink sink)
    {
        Iterator<Map.Entry<Integer, Pending>> successorIterator = this.successors.entrySet().iterator();

        while (successorIterator.hasNext())
        {
            Map.Entry<Integer, Pending> entry = successorIterator.next();
            Pending pending = entry.getValue();

            if (resolver.exists(entry.getKey()))
            {
                sink.capture(entry.getKey(), pending.inherit);
                successorIterator.remove();
            }
            else if (--pending.ticksRemaining <= 0)
            {
                successorIterator.remove();
            }
        }

        Iterator<Scan> scanIterator = this.scans.iterator();

        while (scanIterator.hasNext())
        {
            Scan scan = scanIterator.next();
            int found = resolver.findNear(scan.x, scan.y, scan.z);

            if (found >= 0)
            {
                sink.capture(found, scan.inherit);
                scanIterator.remove();
            }
            else if (--scan.ticksRemaining <= 0)
            {
                scanIterator.remove();
            }
        }

        this.recentRemovals.values().removeIf((pending) -> --pending.ticksRemaining <= 0);
    }

    public void clear()
    {
        this.successors.clear();
        this.scans.clear();
        this.recentRemovals.clear();
    }
}
