package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Consumer;

/** The film an editor is in and the choice of one of its replays, for what refers to a replay by its uid (the replay a colour mask follows). */
public final class ReplayChoice
{
    private ReplayChoice()
    {}

    /** @return the film the editor is in, or {@code null} outside one */
    public static Film filmOf(UIContext context)
    {
        UIFilmPanel panel = panelOf(context);

        return panel == null ? null : panel.getData();
    }

    /** @return the panel of the film the editor is in, or {@code null} outside one */
    public static UIFilmPanel panelOf(UIContext context)
    {
        if (context == null || context.menu == null || context.menu.main == null)
        {
            return null;
        }

        for (UIFilmPanel filmPanel : context.menu.main.getChildren(UIFilmPanel.class))
        {
            if (filmPanel.getData() != null)
            {
                return filmPanel;
            }
        }

        return null;
    }

    /** @return the replay of the film with that uid, or {@code null} when there is none */
    public static Replay find(Film film, String uid)
    {
        if (film == null || uid == null || uid.isEmpty())
        {
            return null;
        }

        for (Replay replay : film.replays.getList())
        {
            if (uid.equals(replay.uid.get()))
            {
                return replay;
            }
        }

        return null;
    }

    /** @return the label of the button that chooses a replay: the name of the one with that uid, or the invitation to choose */
    public static IKey label(Film film, String uid)
    {
        Replay replay = find(film, uid);

        return replay == null ? UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_REPLAY_NONE : IKey.constant(replay.getName());
    }

    /** Lists the replays of the film; the uid of the one chosen (given one first if it had none) goes to {@code chosen}. */
    public static void open(UIContext context, Film film, Consumer<String> chosen)
    {
        if (context == null || film == null)
        {
            return;
        }

        context.replaceContextMenu((menu) ->
        {
            for (Replay replay : film.replays.getList())
            {
                menu.action(Icons.PLAYER, IKey.constant(replay.getName()), () -> chosen.accept(replay.ensureUid()));
            }
        });
    }
}
