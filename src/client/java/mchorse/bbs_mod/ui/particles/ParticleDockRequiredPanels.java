package mchorse.bbs_mod.ui.particles;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.dock.DockStackCollector;

import java.util.Set;

/** Ensures particle dock trees keep required panels while respecting hidden ones. */
final class ParticleDockRequiredPanels
{
    private ParticleDockRequiredPanels()
    {}

    static EditorLayoutNode ensure(EditorLayoutNode root, Set<String> hidden)
    {
        EditorLayoutNode out = root;

        for (String id : hidden)
        {
            out = EditorLayoutNode.copyWithRemovedPanel(out, id);
        }

        out = add(out, hidden, "preview", "molang", EditorLayoutNode.EDGE_TOP);
        out = add(out, hidden, "molang", "preview", EditorLayoutNode.EDGE_BOTTOM);
        out = add(out, hidden, "general", "preview", EditorLayoutNode.EDGE_RIGHT);
        out = add(out, hidden, "emitter", "general", -1);
        out = add(out, hidden, "particle", "general", -1);
        out = add(out, hidden, "appearance", "general", -1);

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
