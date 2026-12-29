package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;

/** The links of an actor at a moment. */
public record ActorLinks(ActorLink turn, ActorLink place, ActorLink look, ActorLink size)
{
    /** What a link does, in the order they are applied: looking goes after the turn and the place, as it depends on both. */
    public enum Kind
    {
        TURN("link_turn"), PLACE("link_place"), LOOK("link_look"), SIZE("link_size");

        public final String track;

        private Kind(String track)
        {
            this.track = track;
        }

        /** The kind of a track, or null when it is not the one of a link. */
        public static Kind of(String track)
        {
            for (Kind kind : values())
            {
                if (kind.track.equals(track))
                {
                    return kind;
                }
            }

            return null;
        }
    }

    /** The links a form has now, or null when none of them does something. */
    public static ActorLinks of(Form form)
    {
        ActorLinks links = new ActorLinks(form.linkTurn.get(), form.linkPlace.get(), form.linkLook.get(), form.linkSize.get());

        return links.turn.isActive() || links.place.isActive() || links.look.isActive() || links.size.isActive() ? links : null;
    }

    public ActorLink get(Kind kind)
    {
        return switch (kind)
        {
            case TURN -> this.turn;
            case PLACE -> this.place;
            case LOOK -> this.look;
            case SIZE -> this.size;
        };
    }

    public ActorLinks with(Kind kind, ActorLink link)
    {
        return new ActorLinks(kind == Kind.TURN ? link : this.turn, kind == Kind.PLACE ? link : this.place,
            kind == Kind.LOOK ? link : this.look, kind == Kind.SIZE ? link : this.size);
    }
}
