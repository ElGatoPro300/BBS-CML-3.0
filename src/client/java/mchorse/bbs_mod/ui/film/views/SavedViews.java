package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmView;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** The menu with the places to look from that were saved with the film, for any view. */
public final class SavedViews
{
    private SavedViews()
    {}

    /**
     * @param context of the window the menu is in
     * @param current where the view is
     * @param go puts the view in a saved place
     */
    public static void fill(ContextMenuManager menu, UIContext context, UIFilmPanel panel, Supplier<Position> current, Consumer<Position> go)
    {
        Film film = panel.getData();

        if (film == null)
        {
            return;
        }

        boolean editable = BbsOpClientState.canEditPanel(panel);

        if (editable)
        {
            menu.action(Icons.ADD, UIKeys.FILM_VIEW_SAVE, () -> save(context, film, current.get().copy()));
        }

        for (FilmView view : film.views.getList())
        {
            menu.action(Icons.CAMERA, IKey.constant(view.name.get()), () -> go.accept(view.position.get().copy()));
        }

        if (editable && !film.views.getList().isEmpty())
        {
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> context.replaceContextMenu((removal) ->
            {
                for (FilmView view : film.views.getList())
                {
                    removal.action(Icons.REMOVE, IKey.constant(view.name.get()), Colors.RED, () -> remove(film, view));
                }
            }));
        }
    }

    private static void save(UIContext context, Film film, Position position)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(UIKeys.FILM_VIEW_SAVED, UIKeys.FILM_VIEW_SAVE_NAME, (text) ->
        {
            String name = text.trim();

            if (name.isEmpty())
            {
                return;
            }

            BaseValue.edit(film.views, (views) ->
            {
                FilmView view = new FilmView("");

                view.name.set(name);
                view.position.set(position);
                views.add(view);
                views.sync();
            });
        });

        UIOverlay.addOverlay(context, prompt);
    }

    private static void remove(Film film, FilmView view)
    {
        BaseValue.edit(film.views, (views) ->
        {
            views.getAllTyped().remove(view);
            views.sync();
        });
    }
}
