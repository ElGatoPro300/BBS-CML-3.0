package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockStackCollector;

import java.util.Set;

/** Migrates incomplete film layouts while respecting intentionally hidden panels. */
final class FilmDockRequiredPanels
{
    private FilmDockRequiredPanels()
    {}

    static EditorLayoutNode ensure(EditorLayoutNode root, Set<String> hidden)
    {
        EditorLayoutNode out = root;

        for (String id : hidden)
        {
            out = EditorLayoutNode.copyWithRemovedPanel(out, id);
        }

        out = add(out, hidden, "main", "preview", EditorLayoutNode.EDGE_BOTTOM);
        out = add(out, hidden, "preview", "main", EditorLayoutNode.EDGE_TOP);
        out = add(out, hidden, "editArea", "main", EditorLayoutNode.EDGE_LEFT);
        out = add(out, hidden, "replaysList", "editArea", EditorLayoutNode.EDGE_BOTTOM);
        out = add(out, hidden, "replayProps", "replaysList", EditorLayoutNode.EDGE_TOP);
        out = add(out, hidden, "replayTimeline", "preview", EditorLayoutNode.EDGE_LEFT);
        out = add(out, hidden, "actionTimeline", "replayTimeline", -1);

        /* Runtime gate: only stack the Modifiers timeline when the feature is on. */
        if (ModifiersFeatures.isEnabled())
        {
            out = add(out, hidden, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, "replayTimeline", -1);
        }
        else
        {
            out = EditorLayoutNode.copyWithRemovedPanel(out, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);
        }

        return out;
    }

    private static EditorLayoutNode add(EditorLayoutNode root, Set<String> hidden, String id, String anchor, int edge)
    {
        Set<String> present = DockStackCollector.panelIds(root);

        if (hidden.contains(id) || present.contains(id))
        {
            return root;
        }

        if (present.isEmpty())
        {
            return new EditorLayoutNode.PanelNode(id);
        }

        String target = present.contains(anchor) ? anchor : present.stream().sorted().findFirst().get();

        if (edge < 0)
        {
            EditorLayoutNode next = EditorLayoutNode.copyWithInsertStackAt(root, target, id);

            return EditorLayoutNode.copyWithStackActivePanel(next, target, target);
        }

        return EditorLayoutNode.copyWithInsertSplitAt(root, target, id, edge);
    }
}
