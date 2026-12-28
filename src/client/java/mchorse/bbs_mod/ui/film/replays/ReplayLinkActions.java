package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** The links of an actor to others: their names, and adding one. */
public final class ReplayLinkActions
{
    private ReplayLinkActions()
    {}

    public static IKey getName(ActorLinks.Kind kind)
    {
        return switch (kind)
        {
            case TURN -> UIKeys.FILM_REPLAY_LINK_TURN;
            case PLACE -> UIKeys.FILM_REPLAY_LINK_PLACE;
            case LOOK -> UIKeys.FILM_REPLAY_LINK_LOOK;
            case SIZE -> UIKeys.FILM_REPLAY_LINK_SIZE;
        };
    }

    public static Icon getIcon(ActorLinks.Kind kind)
    {
        return switch (kind)
        {
            case TURN -> Icons.REFRESH;
            case PLACE -> Icons.ALL_DIRECTIONS;
            case LOOK -> Icons.VISIBLE;
            case SIZE -> Icons.SCALE;
        };
    }

    /** Gives a replay the track of a link, with a keyframe that has no actor yet. A track that is there already stays as it is. */
    @SuppressWarnings("unchecked")
    public static void add(Replay replay, ActorLinks.Kind kind, float tick)
    {
        KeyframeChannel<?> channel = replay.form.get() == null ? null : replay.properties.getOrCreate(replay.form.get(), kind.track);

        if (channel != null && channel.isEmpty() && channel.getFactory() == KeyframeFactories.ACTOR_LINK)
        {
            BaseValue.edit((KeyframeChannel<ActorLink>) channel, IValueListener.FLAG_UNMERGEABLE, (target) -> target.insert(tick, new ActorLink(), false));
        }
    }
}
