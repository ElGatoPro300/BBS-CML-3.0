package mchorse.bbs_mod.film.converter.io.mineimator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds what follows in circles. Two actors can follow each other, as in the project, but for a body part or a bone in a circle none of them would know
 * where the other one is, so those stay as keyframes.
 */
final class MineimatorTangle
{
    /** @param limb the bone that follows, or {@code null} for the whole form of the host */
    private record Follower(MineimatorHost host, MineimatorLimb limb, List<MineimatorLink> links)
    {
        private boolean carries(MineimatorTarget target)
        {
            return this.limb == null ? target.host().isHeldBy(this.host) : this.limb.carries(target.host(), target.bone());
        }

        /** Whether where another one is depends on this one. */
        boolean moves(Follower other)
        {
            boolean above = this.limb == null
                ? other.host.isHeldBy(this.host)
                : this.limb.carries(other.host, other.limb == null ? null : other.limb.getBone());

            return above || other.links.stream().flatMap((link) -> link.getTargets().stream()).anyMatch(this::carries);
        }
    }

    private final Collection<MineimatorHost> hosts;

    private MineimatorTangle(Collection<MineimatorHost> hosts)
    {
        this.hosts = hosts;
    }

    /** Forgets what the body parts and the bones in a circle follow. */
    static void remove(Collection<MineimatorHost> hosts)
    {
        MineimatorTangle tangle = new MineimatorTangle(hosts);

        for (Follower follower : tangle.getFollowers())
        {
            if ((follower.limb != null || follower.host.holder != null) && tangle.isTangled(follower))
            {
                if (follower.limb == null)
                {
                    follower.host.follower = null;
                }
                else
                {
                    follower.host.limbs.remove(follower.limb);
                }
            }
        }
    }

    /** All the ones that still follow something. */
    private List<Follower> getFollowers()
    {
        List<Follower> followers = new ArrayList<>();

        for (MineimatorHost host : this.hosts)
        {
            if (host.follower != null)
            {
                followers.add(new Follower(host, null, host.follower.getLinks()));
            }

            host.limbs.forEach((limb) -> followers.add(new Follower(host, limb, limb.getLinks())));
        }

        return followers;
    }

    private boolean isTangled(Follower follower)
    {
        List<Follower> followers = this.getFollowers();
        MineimatorHost root = follower.host.getRoot();
        List<Follower> own = followers.stream().filter((other) -> other.host.getRoot() == root).toList();

        if (this.needs(follower, follower, own, new HashSet<>()))
        {
            return true;
        }

        /* An actor is asked for as a whole */
        return getRoots(List.of(follower)).stream().anyMatch((other) -> other != root && this.needs(other, root, followers, new HashSet<>()));
    }

    private boolean needs(Follower follower, Follower other, List<Follower> own, Set<Follower> seen)
    {
        for (Follower next : own)
        {
            if (next.moves(follower) && (next.equals(other) ? follower != other : seen.add(next) && this.needs(next, other, own, seen)))
            {
                return true;
            }
        }

        return false;
    }

    private boolean needs(MineimatorHost actor, MineimatorHost other, List<Follower> followers, Set<MineimatorHost> seen)
    {
        for (MineimatorHost next : getRoots(followers.stream().filter((follower) -> follower.host.getRoot() == actor).toList()))
        {
            if (next == other || seen.add(next) && this.needs(next, other, followers, seen))
            {
                return true;
            }
        }

        return false;
    }

    /** The actors that some follow. */
    private static Set<MineimatorHost> getRoots(List<Follower> followers)
    {
        Set<MineimatorHost> roots = new HashSet<>();

        followers.forEach((follower) -> follower.links.forEach((link) -> link.getTargets().forEach((target) -> roots.add(target.host().getRoot()))));

        return roots;
    }
}
