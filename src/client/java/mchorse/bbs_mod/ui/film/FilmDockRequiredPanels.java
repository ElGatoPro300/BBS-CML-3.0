package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.PanelPlacement;
import mchorse.bbs_mod.ui.dock.DockStackCollector;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Migrates incomplete film layouts while respecting intentionally hidden panels. */
public final class FilmDockRequiredPanels
{
    public static final String REPLAYS_LIST = "replaysList";
    public static final String REPLAY_PROPS = "replayProps";

    /** Panels the film dock mounts today ({@code UIFilmPanel#panelById} + workspace timelines). */
    private static final Set<String> KNOWN_PANELS = Set.of(
        "main",
        "preview",
        "editArea",
        "replaysList",
        "replayProps",
        "replayTimeline",
        "actionTimeline",
        UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID,
        UIFilmPanel.PANEL_VARIABLES_ID
    );

    /**
     * Legacy 2.2 panel ids that still appear in saved layouts. Renames land first; anything left
     * that is not {@link #KNOWN_PANELS} is stripped so dock tabs do not show empty “Films”
     * ghosts ({@link FilmWorkspace#label} defaulted those to {@code FILM_TITLE}).
     */
    private static final Map<String, String> LEGACY_RENAMES = Map.of(
        "cameraTimeline", "main"
    );

    private static final List<String> LEGACY_DROP = List.of(
        "cameraEditArea",
        "actionEditArea",
        "unifiedEditArea"
    );

    private FilmDockRequiredPanels()
    {}

    /**
     * Completes {@code root} with every panel the film dock mounts.
     *
     * @param merged Actors and Properties share one panel: {@code replayProps} is not a dock panel
     *               and is taken out of the tree, whatever the stored layout says.
     * @param replayPropsPlacement where {@code replayProps} sat before it was merged, used to put it
     *               back when it is a dock panel again; {@code null} keeps the default spot.
     */
    public static EditorLayoutNode ensure(EditorLayoutNode root, Set<String> hidden, boolean merged, PanelPlacement replayPropsPlacement)
    {
        EditorLayoutNode out = root == null ? EditorLayoutNode.defaultFilmLayout() : root;

        out = migrateLegacyIds(out);

        if (merged)
        {
            EditorLayoutNode stripped = EditorLayoutNode.copyWithRemovedPanel(out, REPLAY_PROPS);

            /* Properties was the only panel: the merged one takes its place */
            out = stripped == null ? new EditorLayoutNode.PanelNode(REPLAYS_LIST) : stripped;
        }

        for (String id : hidden)
        {
            out = EditorLayoutNode.copyWithRemovedPanel(out, id);
        }

        out = stripUnknownPanels(out);

        out = add(out, hidden, "main", "preview", EditorLayoutNode.EDGE_BOTTOM);
        out = add(out, hidden, "preview", "main", EditorLayoutNode.EDGE_TOP);
        out = add(out, hidden, "editArea", "main", EditorLayoutNode.EDGE_LEFT);
        out = add(out, hidden, "replaysList", "editArea", EditorLayoutNode.EDGE_BOTTOM);

        if (!merged)
        {
            out = addReplayProps(out, hidden, replayPropsPlacement);
        }

        out = add(out, hidden, "replayTimeline", "preview", EditorLayoutNode.EDGE_LEFT);
        out = add(out, hidden, "actionTimeline", "replayTimeline", -1);

        /* Runtime gate: only stack the Modifiers timeline when the feature is on. */
        if (ModifiersFeatures.isEnabled())
        {
            out = add(out, hidden, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, "replayTimeline", -1);
            /* The Variables panel belongs to the same feature: the field expressions that read it live in the Modifiers timeline */
            out = add(out, hidden, UIFilmPanel.PANEL_VARIABLES_ID, "replayTimeline", -1);
        }
        else
        {
            out = EditorLayoutNode.copyWithRemovedPanel(out, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);
            out = EditorLayoutNode.copyWithRemovedPanel(out, UIFilmPanel.PANEL_VARIABLES_ID);
        }

        return out;
    }

    private static EditorLayoutNode addReplayProps(EditorLayoutNode root, Set<String> hidden, PanelPlacement placement)
    {
        if (placement == null || hidden.contains(REPLAY_PROPS) || DockStackCollector.panelIds(root).contains(REPLAY_PROPS))
        {
            return add(root, hidden, REPLAY_PROPS, REPLAYS_LIST, EditorLayoutNode.EDGE_TOP);
        }

        return PanelPlacement.apply(root, REPLAY_PROPS, placement, REPLAYS_LIST);
    }

    private static EditorLayoutNode migrateLegacyIds(EditorLayoutNode root)
    {
        EditorLayoutNode out = root;
        Set<String> present = DockStackCollector.panelIds(out);

        for (Map.Entry<String, String> rename : LEGACY_RENAMES.entrySet())
        {
            String from = rename.getKey();
            String to = rename.getValue();

            if (!present.contains(from))
            {
                continue;
            }

            if (present.contains(to))
            {
                out = EditorLayoutNode.copyWithRemovedPanel(out, from);
            }
            else
            {
                /* Swap against a missing id is a rename. */
                out = EditorLayoutNode.copyWithSwappedPanels(out, from, to);
            }

            present = DockStackCollector.panelIds(out);
        }

        for (String drop : LEGACY_DROP)
        {
            if (present.contains(drop))
            {
                out = EditorLayoutNode.copyWithRemovedPanel(out, drop);
                present = DockStackCollector.panelIds(out);
            }
        }

        return out;
    }

    private static EditorLayoutNode stripUnknownPanels(EditorLayoutNode root)
    {
        EditorLayoutNode out = root;
        Set<String> present = new HashSet<>(DockStackCollector.panelIds(out));

        for (String id : present)
        {
            if (!KNOWN_PANELS.contains(id) && !id.startsWith(FilmVideoWindows.PREFIX))
            {
                out = EditorLayoutNode.copyWithRemovedPanel(out, id);
            }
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
