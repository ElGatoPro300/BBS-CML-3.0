package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.utils.Anchor;

/**
 * What holds an actor somewhere other than where its movement puts it.
 *
 * @param progress how far along it is when what it is anchored to is a path
 */
public record ActorHold(Anchor anchor, float progress)
{
    public ActorHold(Anchor anchor)
    {
        this(anchor, 0F);
    }

    public ActorHold with(Anchor anchor)
    {
        return new ActorHold(anchor, this.progress);
    }
}
