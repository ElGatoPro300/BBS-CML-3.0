package mchorse.bbs_mod.ui.film.markers;

import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.markers.FilmMarker;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/** What is done with the markers of a film from the keys, the toolbar and the menus. */
public final class FilmMarkerActions
{
    private FilmMarkerActions()
    {}

    public static boolean canEdit(UIFilmPanel panel)
    {
        return panel.getData() != null && BbsOpClientState.canEditPanel(panel);
    }

    public static void addAtCursor(UIFilmPanel panel)
    {
        add(panel, panel.getCursor());
    }

    /** Asks for the name of a new marker, or for the one that is already at that tick. */
    public static void add(UIFilmPanel panel, int tick)
    {
        if (!canEdit(panel))
        {
            return;
        }

        Film film = panel.getData();
        FilmMarker present = film.markers.getAt(tick);

        if (present != null)
        {
            edit(panel, present);

            return;
        }

        int color = FilmMarker.getColor(film.markers.getList().size());

        UIOverlay.addOverlay(panel.getContext(), new UIFilmMarkerOverlayPanel(UIKeys.FILM_MARKERS_ADD, "", color, (name, picked) ->
        {
            film.markers.addMarker(tick, name, picked);
        }));
    }

    public static void edit(UIFilmPanel panel, FilmMarker marker)
    {
        if (!canEdit(panel))
        {
            return;
        }

        Film film = panel.getData();

        UIOverlay.addOverlay(panel.getContext(), new UIFilmMarkerOverlayPanel(UIKeys.FILM_MARKERS_EDIT, marker.name.get(), marker.color.get(), (name, color) ->
        {
            film.markers.editMarker(marker, (edited) ->
            {
                edited.name.setDirect(name);
                edited.color.setDirect(color);
            });
        }));
    }

    public static void next(UIFilmPanel panel)
    {
        panel.setCursor(panel.getData().markers.findNextTick(panel.getCursor()));
    }

    public static void previous(UIFilmPanel panel)
    {
        panel.setCursor(panel.getData().markers.findPreviousTick(panel.getCursor()));
    }

    /** The menu of a marker on the ruler. */
    static void openMenu(UIContext context, UIFilmPanel panel, FilmMarker marker)
    {
        Film film = panel.getData();

        context.replaceContextMenu((menu) ->
        {
            menu.action(Icons.TIME, UIKeys.FILM_MARKERS_GO, () -> panel.setCursor(marker.tick.get()));

            if (canEdit(panel))
            {
                menu.action(Icons.EDIT, UIKeys.FILM_MARKERS_EDIT, () -> edit(panel, marker));
                menu.action(Icons.SHIFT_TO, UIKeys.FILM_MARKERS_MOVE, () -> film.markers.editMarker(marker, (moved) -> moved.tick.setDirect(panel.getCursor())));
                menu.action(Icons.REMOVE, UIKeys.FILM_MARKERS_REMOVE, Colors.RED, () -> film.markers.removeMarker(marker));
            }
        });
    }

    /** The entry of the menu of a ruler, at the tick that was clicked. */
    static void fillRulerMenu(ContextMenuManager menu, UIFilmPanel panel, int tick)
    {
        if (canEdit(panel))
        {
            menu.action(Icons.BOOKMARK, UIKeys.FILM_MARKERS_ADD, () -> add(panel, tick));
        }
    }
}
