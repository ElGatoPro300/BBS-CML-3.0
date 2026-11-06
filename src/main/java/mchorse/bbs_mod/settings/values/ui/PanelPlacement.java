package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.PanelNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.SplitterNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.StackNode;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Where a panel sat relative to its neighbours, so it can be taken out of a layout tree and later
 * put back in the same place without a snapshot of the whole tree.
 *
 * <p>The placement is relative on purpose: it names the panels the panel was next to rather than a
 * tree path, so whatever the user rearranged in between survives. When the neighbours are gone,
 * {@link #apply} falls back to a deterministic spot instead of failing.
 */
public final class PanelPlacement
{
    /** Marks a placement that was a tab inside a stack rather than a split. */
    public static final int EDGE_STACK = -1;

    /** Share of a split taken by its first side, used when the placement was a split. */
    private static final float DEFAULT_RATIO = 0.5F;

    private final List<String> anchorIds;
    private final int edge;
    private final float ratio;
    private final boolean before;

    public PanelPlacement(List<String> anchorIds, int edge, float ratio, boolean before)
    {
        this.anchorIds = new ArrayList<>(anchorIds);
        this.edge = edge;
        this.ratio = MathUtils.clamp(ratio, EditorLayoutNode.MIN_RATIO, EditorLayoutNode.MAX_RATIO);
        this.before = before;
    }

    /**
     * Records where {@code panelId} sits in {@code root}. Must run <b>before</b> the panel is removed,
     * because removal collapses the splitter that held it. Returns {@code null} when the panel is
     * absent or has no neighbour (it is the whole layout).
     */
    public static PanelPlacement describe(EditorLayoutNode root, String panelId)
    {
        if (root == null || panelId == null)
        {
            return null;
        }

        return describeIn(root, panelId);
    }

    /**
     * Puts {@code panelId} back into {@code root} using {@code placement}. Does nothing when the
     * panel is already present. When the recorded neighbours no longer exist, or {@code placement}
     * is {@code null}, the panel goes below {@code fallbackAnchorId}; if that is missing too, it
     * splits the first panel of the tree.
     */
    public static EditorLayoutNode apply(EditorLayoutNode root, String panelId, PanelPlacement placement, String fallbackAnchorId)
    {
        if (panelId == null)
        {
            return root;
        }

        if (root == null)
        {
            return new PanelNode(panelId);
        }

        List<String> leaves = leafIds(root);

        if (leaves.contains(panelId))
        {
            return root;
        }

        if (placement != null)
        {
            EditorLayoutNode placed = placement.applyTo(root, leaves, panelId);

            if (placed != null)
            {
                return placed;
            }
        }

        String target = fallbackAnchorId != null && leaves.contains(fallbackAnchorId) ? fallbackAnchorId : leaves.get(0);

        return EditorLayoutNode.copyWithInsertSplitAt(root, target, panelId, EditorLayoutNode.EDGE_BOTTOM);
    }

    /** Panel ids of the tree in reading order (first side before second side). */
    public static List<String> leafIds(EditorLayoutNode node)
    {
        List<String> out = new ArrayList<>();

        collectLeaves(node, out);

        return out;
    }

    public List<String> getAnchorIds()
    {
        return new ArrayList<>(this.anchorIds);
    }

    public int getEdge()
    {
        return this.edge;
    }

    public float getRatio()
    {
        return this.ratio;
    }

    public boolean isBefore()
    {
        return this.before;
    }

    @Override
    public boolean equals(Object object)
    {
        if (!(object instanceof PanelPlacement))
        {
            return false;
        }

        PanelPlacement other = (PanelPlacement) object;

        return this.edge == other.edge && this.ratio == other.ratio && this.before == other.before && this.anchorIds.equals(other.anchorIds);
    }

    @Override
    public int hashCode()
    {
        return this.anchorIds.hashCode() * 31 + this.edge;
    }

    public MapType toData()
    {
        MapType map = new MapType();
        ListType anchors = new ListType();

        for (String id : this.anchorIds)
        {
            anchors.addString(id);
        }

        map.put("anchors", anchors);
        map.putInt("edge", this.edge);
        map.putFloat("ratio", this.ratio);
        map.putBool("before", this.before);

        return map;
    }

    /** Reads a placement, returning {@code null} when the data is missing or malformed. */
    public static PanelPlacement fromData(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            return null;
        }

        MapType map = data.asMap();
        List<String> anchors = new ArrayList<>();

        for (BaseType id : map.getList("anchors"))
        {
            if (id != null && id.isString() && !id.asString().isEmpty())
            {
                anchors.add(id.asString());
            }
        }

        int edge = map.getInt("edge", EDGE_STACK - 1);
        boolean valid = edge == EDGE_STACK || edge >= EditorLayoutNode.EDGE_LEFT && edge <= EditorLayoutNode.EDGE_BOTTOM;

        if (anchors.isEmpty() || !valid)
        {
            return null;
        }

        return new PanelPlacement(anchors, edge, map.getFloat("ratio", DEFAULT_RATIO), map.getBool("before", false));
    }

    private static PanelPlacement describeIn(EditorLayoutNode node, String panelId)
    {
        if (node instanceof StackNode)
        {
            return describeInStack((StackNode) node, panelId);
        }

        if (!(node instanceof SplitterNode))
        {
            return null;
        }

        SplitterNode splitter = (SplitterNode) node;
        boolean inFirst = containsLeaf(splitter.getFirst(), panelId);
        boolean inSecond = !inFirst && containsLeaf(splitter.getSecond(), panelId);

        if (!inFirst && !inSecond)
        {
            return null;
        }

        EditorLayoutNode own = inFirst ? splitter.getFirst() : splitter.getSecond();

        /* Only a lone panel is a direct side; anything deeper keeps looking for its own parent. */
        if (own instanceof PanelNode)
        {
            EditorLayoutNode sibling = inFirst ? splitter.getSecond() : splitter.getFirst();
            boolean horizontal = splitter.isHorizontal();
            int edge = horizontal
                ? (inFirst ? EditorLayoutNode.EDGE_TOP : EditorLayoutNode.EDGE_BOTTOM)
                : (inFirst ? EditorLayoutNode.EDGE_LEFT : EditorLayoutNode.EDGE_RIGHT);

            return new PanelPlacement(leafIds(sibling), edge, splitter.getRatio(), false);
        }

        return describeIn(own, panelId);
    }

    private static PanelPlacement describeInStack(StackNode stack, String panelId)
    {
        List<String> ids = stack.getPanelIds();
        int index = ids.indexOf(panelId);

        if (index < 0 || ids.size() < 2)
        {
            return null;
        }

        /* The nearest tab stands in as the anchor; it was after us unless we were last. */
        boolean before = index < ids.size() - 1;
        String mate = ids.get(before ? index + 1 : index - 1);

        return new PanelPlacement(List.of(mate), EDGE_STACK, DEFAULT_RATIO, before);
    }

    private EditorLayoutNode applyTo(EditorLayoutNode root, List<String> leaves, String panelId)
    {
        List<String> present = new ArrayList<>();

        for (String id : this.anchorIds)
        {
            if (leaves.contains(id))
            {
                present.add(id);
            }
        }

        if (present.isEmpty())
        {
            return null;
        }

        if (this.edge == EDGE_STACK)
        {
            return EditorLayoutNode.copyWithInsertStackAt(root, present.get(0), panelId, this.before);
        }

        boolean horizontal = this.edge == EditorLayoutNode.EDGE_TOP || this.edge == EditorLayoutNode.EDGE_BOTTOM;
        boolean first = this.edge == EditorLayoutNode.EDGE_TOP || this.edge == EditorLayoutNode.EDGE_LEFT;
        UnaryOperator<EditorLayoutNode> wrap = (node) -> first
            ? new SplitterNode(horizontal, this.ratio, new PanelNode(panelId), node)
            : new SplitterNode(horizontal, this.ratio, node, new PanelNode(panelId));

        /* The whole former neighbour, if it still stands as one block; otherwise the block of its first survivor. */
        Set<String> wanted = new HashSet<>(this.anchorIds);
        EditorLayoutNode wrapped = replaceFirst(root, (node) -> new HashSet<>(leafIds(node)).equals(wanted), wrap);

        if (wrapped != root)
        {
            return wrapped;
        }

        String survivor = present.get(0);

        return replaceFirst(root, (node) -> !(node instanceof SplitterNode) && leafIds(node).contains(survivor), wrap);
    }

    /** Replaces the first node (reading order, outermost first) accepted by {@code match}. */
    private static EditorLayoutNode replaceFirst(EditorLayoutNode node, Predicate<EditorLayoutNode> match, UnaryOperator<EditorLayoutNode> replacement)
    {
        if (match.test(node))
        {
            return replacement.apply(node);
        }

        if (!(node instanceof SplitterNode))
        {
            return node;
        }

        SplitterNode splitter = (SplitterNode) node;
        EditorLayoutNode first = replaceFirst(splitter.getFirst(), match, replacement);

        if (first != splitter.getFirst())
        {
            return new SplitterNode(splitter.isHorizontal(), splitter.getRatio(), first, splitter.getSecond());
        }

        EditorLayoutNode second = replaceFirst(splitter.getSecond(), match, replacement);

        if (second != splitter.getSecond())
        {
            return new SplitterNode(splitter.isHorizontal(), splitter.getRatio(), splitter.getFirst(), second);
        }

        return node;
    }

    private static boolean containsLeaf(EditorLayoutNode node, String panelId)
    {
        return leafIds(node).contains(panelId);
    }

    private static void collectLeaves(EditorLayoutNode node, List<String> out)
    {
        if (node instanceof PanelNode)
        {
            out.add(((PanelNode) node).getPanelId());
        }
        else if (node instanceof StackNode)
        {
            out.addAll(((StackNode) node).getPanelIds());
        }
        else if (node instanceof SplitterNode)
        {
            collectLeaves(((SplitterNode) node).getFirst(), out);
            collectLeaves(((SplitterNode) node).getSecond(), out);
        }
    }
}
