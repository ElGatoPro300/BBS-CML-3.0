package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;

import java.util.List;

/**
 * What holds an actor somewhere other than where its movement puts it.
 *
 * @param progress how far along it is when what it is anchored to is a path
 * @param links what it takes from other actors after its anchor, or null for nothing
 * @param constraints what its constraints ask for after everything else, in their order
 */
public record ActorHold(Anchor anchor, float progress, ActorLinks links, List<ConstraintRequest> constraints)
{
    public ActorHold(Anchor anchor, float progress, ActorLinks links)
    {
        this(anchor, progress, links, List.of());
    }

    public ActorHold(Anchor anchor, float progress)
    {
        this(anchor, progress, null);
    }

    public ActorHold(Anchor anchor)
    {
        this(anchor, 0F);
    }

    /** Whether something turns it besides its anchor, which leaves the view of a first person alone. */
    public boolean turns()
    {
        return this.links != null || !this.constraints.isEmpty();
    }

    /** The same with other constraints: the ones of another moment. */
    public ActorHold with(List<ConstraintRequest> constraints)
    {
        return new ActorHold(this.anchor, this.progress, this.links, constraints);
    }

    /** The same with another anchor and without links nor constraints: where the anchor alone puts it. */
    public ActorHold with(Anchor anchor)
    {
        return new ActorHold(anchor, this.progress);
    }
}
