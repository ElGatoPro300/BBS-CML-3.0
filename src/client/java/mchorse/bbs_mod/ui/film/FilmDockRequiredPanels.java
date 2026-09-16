package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockStackCollector;

import java.util.Set;

/**
 * Ensures film dock layouts include required replay list/props panels.
 */
final class FilmDockRequiredPanels
{
    private FilmDockRequiredPanels()
    {}

    static EditorLayoutNode ensure(EditorLayoutNode root)
    {
        Set<String> ids = DockStackCollector.panelIds(root);

        boolean hasList = ids.contains(UIFilmPanel.PANEL_REPLAYS_LIST_ID);
        boolean hasProps = ids.contains(UIFilmPanel.PANEL_REPLAY_PROPS_ID);

        if (hasList && hasProps)
        {
            return root;
        }

        EditorLayoutNode out = root;

        if (!hasList)
        {
            out = EditorLayoutNode.copyWithInsertSplitAt(out, UIFilmPanel.PANEL_EDIT_AREA_ID, UIFilmPanel.PANEL_REPLAYS_LIST_ID, EditorLayoutNode.EDGE_BOTTOM);
        }

        if (!hasProps)
        {
            out = EditorLayoutNode.copyWithInsertSplitAt(out, UIFilmPanel.PANEL_REPLAYS_LIST_ID, UIFilmPanel.PANEL_REPLAY_PROPS_ID, EditorLayoutNode.EDGE_RIGHT);
        }

        return out;
    }
}
