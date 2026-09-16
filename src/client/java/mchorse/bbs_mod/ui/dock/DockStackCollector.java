package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Walks an {@link EditorLayoutNode} tree into leaf {@link DockStackInfo} cells.
 */
public final class DockStackCollector
{
    private DockStackCollector()
    {}

    public static List<DockStackInfo> collect(EditorLayoutNode root)
    {
        List<DockStackInfo> out = new ArrayList<>();

        collect(root, 0F, 0F, 1F, 1F, out);

        return out;
    }

    public static void collectPanelIds(EditorLayoutNode node, Set<String> out)
    {
        if (node instanceof EditorLayoutNode.PanelNode)
        {
            out.add(((EditorLayoutNode.PanelNode) node).getPanelId());
        }
        else if (node instanceof EditorLayoutNode.StackNode)
        {
            out.addAll(((EditorLayoutNode.StackNode) node).getPanelIds());
        }
        else if (node instanceof EditorLayoutNode.SplitterNode)
        {
            EditorLayoutNode.SplitterNode splitter = (EditorLayoutNode.SplitterNode) node;

            collectPanelIds(splitter.getFirst(), out);
            collectPanelIds(splitter.getSecond(), out);
        }
    }

    public static Set<String> panelIds(EditorLayoutNode root)
    {
        HashSet<String> ids = new HashSet<>();

        collectPanelIds(root, ids);

        return ids;
    }

    private static void collect(EditorLayoutNode node, float x, float y, float w, float h, List<DockStackInfo> out)
    {
        if (node instanceof EditorLayoutNode.PanelNode)
        {
            String panelId = ((EditorLayoutNode.PanelNode) node).getPanelId();
            List<String> ids = new ArrayList<>();

            ids.add(panelId);
            out.add(new DockStackInfo(ids, panelId, x, y, w, h));

            return;
        }

        if (node instanceof EditorLayoutNode.StackNode)
        {
            EditorLayoutNode.StackNode stack = (EditorLayoutNode.StackNode) node;

            out.add(new DockStackInfo(new ArrayList<>(stack.getPanelIds()), stack.getActivePanelId(), x, y, w, h));

            return;
        }

        if (!(node instanceof EditorLayoutNode.SplitterNode))
        {
            return;
        }

        EditorLayoutNode.SplitterNode splitter = (EditorLayoutNode.SplitterNode) node;

        if (splitter.isHorizontal())
        {
            float h1 = h * splitter.getRatio();

            collect(splitter.getFirst(), x, y, w, h1, out);
            collect(splitter.getSecond(), x, y + h1, w, h - h1, out);
        }
        else
        {
            float w1 = w * splitter.getRatio();

            collect(splitter.getFirst(), x, y, w1, h, out);
            collect(splitter.getSecond(), x + w1, y, w - w1, h, out);
        }
    }
}
