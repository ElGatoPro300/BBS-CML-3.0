package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.utils.Anchor;

/**
 * What holds an actor somewhere other than where its movement puts it.
 *
 * @param progress how far along it is when what it is anchored to is a path
 * @param links what it takes from other actors after its anchor, or null for nothing
 */
public record ActorHold(Anchor anchor, float progress, ActorLinks links)
{
    public ActorHold(Anchor anchor, float progress)
    {
        this(anchor, progress, null);
    }

    public ActorHold(Anchor anchor)
    {
        this(anchor, 0F);
    }

    /** The same with another anchor and without links: where the anchor alone puts it. */
    public ActorHold with(Anchor anchor)
    {
        return new ActorHold(anchor, this.progress);
    }
}
