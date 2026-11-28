package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class EditorLayoutNode
{
    public static final String TYPE_SPLITTER = "splitter";
    public static final String TYPE_PANEL = "panel";
    public static final String TYPE_STACK = "stack";
    public static final String DIR_V = "v";
    public static final String DIR_H = "h";

    /** A split never collapses a side entirely, so every panel keeps a grabbable sliver. */
    public static final float MIN_RATIO = 0.05F;
    public static final float MAX_RATIO = 0.95F;

    /** Share a panel takes when it is split off against another panel. */
    public static final float SPLIT_RATIO = 0.5F;

    /** Drop zone edges for split (left/right = vertical split, top/bottom = horizontal). */
    public static final int EDGE_LEFT = 0;
    public static final int EDGE_RIGHT = 1;
    public static final int EDGE_TOP = 2;
    public static final int EDGE_BOTTOM = 3;

        public abstract void computeBounds(float x, float y, float w, float h, Map<String, float[]> out);

    public EditorLayoutNode copyWithSwappedIds(String id1, String id2)
    {
        return copyWithSwappedPanels(this, id1, id2);
    }

public abstract BaseType toData();

    /**
     * Reads a tree, returning {@code null} when the data is missing or malformed. Callers decide what
     * an unreadable layout falls back to &mdash; a shared default here would splice one editor's
     * panel ids into another's layout.
     */
    public static EditorLayoutNode fromData(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            return null;
        }

        MapType map = data.asMap();
        String type = map.getString("type", "");

        if (TYPE_SPLITTER.equals(type))
        {
            String dir = map.getString("dir", DIR_V);
            float ratio = MathUtils.clamp(map.getFloat("ratio", 0.5F), MIN_RATIO, MAX_RATIO);
            EditorLayoutNode first = fromData(map.get("first"));
            EditorLayoutNode second = fromData(map.get("second"));

            /* A broken side collapses to the good one rather than discarding the whole tree. */
            if (first == null || second == null)
            {
                return first == null ? second : first;
            }

            return new SplitterNode(DIR_H.equals(dir), ratio, first, second);
        }

        if (TYPE_PANEL.equals(type))
        {
            String id = map.getString("id", "");
            if (id.isEmpty())
            {
                return null;
            }
            return new PanelNode(id);
        }

        if (TYPE_STACK.equals(type))
        {
            List<String> panelIds = new ArrayList<>();

            if (map.has("ids", BaseType.TYPE_LIST))
            {
                for (BaseType typeId : map.getList("ids"))
                {
                    if (typeId == null || !typeId.isString())
                    {
                        continue;
                    }

                    String id = typeId.asString();

                    if (!id.isEmpty())
                    {
                        panelIds.add(id);
                    }
                }
            }
            else if (map.has("id", BaseType.TYPE_STRING))
            {
                String id = map.getString("id", "");

                if (!id.isEmpty())
                {
                    panelIds.add(id);
                }
            }

            panelIds = normalizePanelIds(panelIds);

            if (panelIds.isEmpty())
            {
                return null;
            }

            String active = map.getString("active", panelIds.get(0));

            return new StackNode(panelIds, active);
        }

        return null;
    }

    /** Default film workspace, with independently dockable timelines. */
    public static EditorLayoutNode defaultFilmLayout()
    {
        return new SplitterNode(false, 0.86F,
            new SplitterNode(true, 0.57F,
                new SplitterNode(false, 0.52F,
                    new StackNode(List.of("replayTimeline", "povTimeline", "actionTimeline"), "replayTimeline"),
                    new PanelNode("preview")),
                new SplitterNode(false, 0.30F,
                    new PanelNode("editArea"), new PanelNode("main"))),
            new SplitterNode(true, 0.38F,
                new PanelNode("replayProps"), new PanelNode("replaysList")));
    }

    /**
     * Default particle layout: the section-group tabs in a column on the right,
     * with the preview above the MoLang editor on the left.
     */
    public static EditorLayoutNode defaultParticleLayout()
    {
        List<String> tabs = new ArrayList<>();
        tabs.add("general");
        tabs.add("emitter");
        tabs.add("particle");
        tabs.add("appearance");

        return new SplitterNode(
            false,
            0.77553192F,
            new SplitterNode(
                true,
                0.7408994F,
                new PanelNode("preview"),
                new PanelNode("molang")
            ),
            new StackNode(tabs, "general")
        );
    }

    /** Returns a new tree with panelId removed; parent splitter is collapsed to its other child. */
    public static EditorLayoutNode copyWithRemovedPanel(EditorLayoutNode root, String panelId)
    {
        if (root == null)
        {
            return null;
        }

        RemoveResult result = removePanel(root, panelId);

        return result.changed ? result.node : root;
    }

    /** Returns a new tree with droppedPanel moved to split at edge of targetPanel. */
    public static EditorLayoutNode copyWithInsertSplitAt(EditorLayoutNode root, String targetPanelId, String droppedPanelId, int edge)
    {
        EditorLayoutNode root2 = copyWithRemovedPanel(root, droppedPanelId);

        if (root2 == null)
        {
            return root;
        }

        boolean horizontal = (edge == EDGE_TOP || edge == EDGE_BOTTOM);
        boolean droppedFirst = (edge == EDGE_LEFT || edge == EDGE_TOP);

        return copyWithInsertedSplitAroundTarget(root2, targetPanelId, droppedPanelId, horizontal, droppedFirst);
    }

    /**
     * Returns a new tree with droppedPanel split off against the layout as a whole, so it spans the
     * full width or height of that edge instead of only the panel it was dropped on.
     */
    public static EditorLayoutNode copyWithInsertSplitAtRoot(EditorLayoutNode root, String droppedPanelId, int edge, float ratio)
    {
        EditorLayoutNode rest = copyWithRemovedPanel(root, droppedPanelId);
        EditorLayoutNode dropped = new PanelNode(droppedPanelId);

        if (rest == null)
        {
            return dropped;
        }

        boolean horizontal = (edge == EDGE_TOP || edge == EDGE_BOTTOM);
        boolean droppedFirst = (edge == EDGE_LEFT || edge == EDGE_TOP);

        return droppedFirst
            ? new SplitterNode(horizontal, ratio, dropped, rest)
            : new SplitterNode(horizontal, 1F - ratio, rest, dropped);
    }

    /** Returns a new tree with droppedPanel added into target panel's stack (center drop behavior). */
    public static EditorLayoutNode copyWithInsertStackAt(EditorLayoutNode root, String targetPanelId, String droppedPanelId)
    {
        return copyWithInsertStackAt(root, targetPanelId, droppedPanelId, false);
    }

    /** Insert before or after the indicated tab, including moves within the same stack. */
    public static EditorLayoutNode copyWithInsertStackAt(EditorLayoutNode root, String targetPanelId, String droppedPanelId, boolean before)
    {
        if (root == null || targetPanelId == null || targetPanelId.equals(droppedPanelId) || !containsPanel(root, targetPanelId))
        {
            return root;
        }
        EditorLayoutNode root2 = copyWithRemovedPanel(root, droppedPanelId);

        if (root2 == null)
        {
            return root;
        }

        return copyWithInsertedIntoStack(root2, targetPanelId, droppedPanelId, before);
    }

    /** Returns a new tree with active tab changed in stack that contains panelId. */
    public static EditorLayoutNode copyWithStackActivePanel(EditorLayoutNode root, String panelId, String activePanelId)
    {
        if (root == null || panelId == null || activePanelId == null)
        {
            return root;
        }

        if (root instanceof StackNode)
        {
            StackNode stack = (StackNode) root;

            if (!stack.containsPanel(panelId))
            {
                return root;
            }

            if (!stack.containsPanel(activePanelId))
            {
                return root;
            }

            if (activePanelId.equals(stack.getActivePanelId()))
            {
                return root;
            }

            return stack.copyWithActivePanel(activePanelId);
        }

        if (root instanceof SplitterNode)
        {
            SplitterNode splitter = (SplitterNode) root;

            if (containsPanel(splitter.first, panelId))
            {
                EditorLayoutNode first = copyWithStackActivePanel(splitter.first, panelId, activePanelId);

                if (first != splitter.first)
                {
                    return new SplitterNode(splitter.horizontal, splitter.ratio, first, splitter.second);
                }
            }

            if (containsPanel(splitter.second, panelId))
            {
                EditorLayoutNode second = copyWithStackActivePanel(splitter.second, panelId, activePanelId);

                if (second != splitter.second)
                {
                    return new SplitterNode(splitter.horizontal, splitter.ratio, splitter.first, second);
                }
            }
        }

        return root;
    }

    /**
     * Returns a new tree where each splitter present in {@code ratios} takes its new ratio. Targets
     * are matched by node identity against {@code root}, so all of them must be applied in this one
     * call &mdash; rebuilding the path to one target replaces the nodes along it, which would make
     * the remaining targets unreachable.
     */
    public static EditorLayoutNode copyWithSplitterRatios(EditorLayoutNode root, Map<SplitterNode, Float> ratios)
    {
        if (root == null || ratios == null || ratios.isEmpty())
        {
            return root;
        }

        if (!(root instanceof SplitterNode))
        {
            return root;
        }

        SplitterNode splitter = (SplitterNode) root;
        Float ratio = ratios.get(splitter);
        EditorLayoutNode first = copyWithSplitterRatios(splitter.first, ratios);
        EditorLayoutNode second = copyWithSplitterRatios(splitter.second, ratios);
        float newRatio = ratio == null ? splitter.ratio : MathUtils.clamp(ratio, MIN_RATIO, MAX_RATIO);

        if (newRatio == splitter.ratio && first == splitter.first && second == splitter.second)
        {
            return root;
        }

        return new SplitterNode(splitter.horizontal, newRatio, first, second);
    }

    /** Returns a new tree with the two panel ids exchanged, wherever they sit (splits or stacks). */
    public static EditorLayoutNode copyWithSwappedPanels(EditorLayoutNode root, String id1, String id2)
    {
        if (root == null || id1 == null || id2 == null || id1.equals(id2))
        {
            return root;
        }

        return swapPanels(root, id1, id2);
    }

    private static EditorLayoutNode swapPanels(EditorLayoutNode node, String id1, String id2)
    {
        if (node instanceof PanelNode)
        {
            String id = ((PanelNode) node).getPanelId();
            String swapped = swapId(id, id1, id2);

            return swapped.equals(id) ? node : new PanelNode(swapped);
        }

        if (node instanceof StackNode)
        {
            StackNode stack = (StackNode) node;

            if (!stack.containsPanel(id1) && !stack.containsPanel(id2))
            {
                return node;
            }

            List<String> ids = new ArrayList<>();

            for (String id : stack.getPanelIds())
            {
                ids.add(swapId(id, id1, id2));
            }

            return new StackNode(ids, swapId(stack.getActivePanelId(), id1, id2));
        }

        if (node instanceof SplitterNode)
        {
            SplitterNode splitter = (SplitterNode) node;
            EditorLayoutNode first = swapPanels(splitter.first, id1, id2);
            EditorLayoutNode second = swapPanels(splitter.second, id1, id2);

            if (first == splitter.first && second == splitter.second)
            {
                return node;
            }

            return new SplitterNode(splitter.horizontal, splitter.ratio, first, second);
        }

        return node;
    }

    private static String swapId(String id, String id1, String id2)
    {
        return id.equals(id1) ? id2 : id.equals(id2) ? id1 : id;
    }

    /** Collect the ids of every panel the tree places, including the inactive tabs of stacks. */
        public static void collectSplitters(EditorLayoutNode node, List<SplitterNode> out)
    {
        if (node instanceof SplitterNode)
        {
            SplitterNode splitter = (SplitterNode) node;

            out.add(splitter);
            collectSplitters(splitter.first, out);
            collectSplitters(splitter.second, out);
        }
    }

public static void collectPanelIds(EditorLayoutNode node, Set<String> out)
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
            SplitterNode splitter = (SplitterNode) node;

            collectPanelIds(splitter.first, out);
            collectPanelIds(splitter.second, out);
        }
    }

    private static RemoveResult removePanel(EditorLayoutNode node, String panelId)
    {
        if (node == null)
        {
            return new RemoveResult(null, false);
        }

        if (node instanceof PanelNode)
        {
            PanelNode panel = (PanelNode) node;

            if (panel.getPanelId().equals(panelId))
            {
                return new RemoveResult(null, true);
            }

            return new RemoveResult(node, false);
        }

        if (node instanceof StackNode)
        {
            StackNode stack = (StackNode) node;

            if (!stack.containsPanel(panelId))
            {
                return new RemoveResult(node, false);
            }

            List<String> ids = new ArrayList<>(stack.getPanelIds());
            ids.remove(panelId);

            if (ids.isEmpty())
            {
                return new RemoveResult(null, true);
            }

            if (ids.size() == 1)
            {
                return new RemoveResult(new PanelNode(ids.get(0)), true);
            }

            String active = stack.getActivePanelId();

            if (active.equals(panelId) || !ids.contains(active))
            {
                active = ids.get(0);
            }

            return new RemoveResult(new StackNode(ids, active), true);
        }

        SplitterNode splitter = (SplitterNode) node;
        RemoveResult first = removePanel(splitter.first, panelId);

        if (first.changed)
        {
            if (first.node == null)
            {
                return new RemoveResult(splitter.second, true);
            }

            return new RemoveResult(new SplitterNode(splitter.horizontal, splitter.ratio, first.node, splitter.second), true);
        }

        RemoveResult second = removePanel(splitter.second, panelId);

        if (second.changed)
        {
            if (second.node == null)
            {
                return new RemoveResult(splitter.first, true);
            }

            return new RemoveResult(new SplitterNode(splitter.horizontal, splitter.ratio, splitter.first, second.node), true);
        }

        return new RemoveResult(node, false);
    }

    private static EditorLayoutNode copyWithInsertedSplitAroundTarget(EditorLayoutNode node, String targetPanelId, String droppedPanelId, boolean horizontal, boolean droppedFirst)
    {
        if (node == null)
        {
            return null;
        }

        if (node instanceof SplitterNode)
        {
            SplitterNode splitter = (SplitterNode) node;

            if (containsPanel(splitter.first, targetPanelId))
            {
                EditorLayoutNode first = copyWithInsertedSplitAroundTarget(splitter.first, targetPanelId, droppedPanelId, horizontal, droppedFirst);

                if (first != splitter.first)
                {
                    return new SplitterNode(splitter.horizontal, splitter.ratio, first, splitter.second);
                }
            }

            if (containsPanel(splitter.second, targetPanelId))
            {
                EditorLayoutNode second = copyWithInsertedSplitAroundTarget(splitter.second, targetPanelId, droppedPanelId, horizontal, droppedFirst);

                if (second != splitter.second)
                {
                    return new SplitterNode(splitter.horizontal, splitter.ratio, splitter.first, second);
                }
            }

            return node;
        }

        if (!containsPanel(node, targetPanelId))
        {
            return node;
        }

        EditorLayoutNode dropped = new PanelNode(droppedPanelId);

        return droppedFirst
            ? new SplitterNode(horizontal, SPLIT_RATIO, dropped, node)
            : new SplitterNode(horizontal, 1F - SPLIT_RATIO, node, dropped);
    }

    private static EditorLayoutNode copyWithInsertedIntoStack(EditorLayoutNode node, String targetPanelId, String droppedPanelId, boolean before)
    {
        if (node == null)
        {
            return null;
        }

        if (node instanceof PanelNode)
        {
            PanelNode panel = (PanelNode) node;

            if (!panel.getPanelId().equals(targetPanelId))
            {
                return node;
            }

            List<String> ids = new ArrayList<>();
            ids.add(before ? droppedPanelId : panel.getPanelId());
            ids.add(before ? panel.getPanelId() : droppedPanelId);

            return new StackNode(ids, droppedPanelId);
        }

        if (node instanceof StackNode)
        {
            StackNode stack = (StackNode) node;

            if (!stack.containsPanel(targetPanelId))
            {
                return node;
            }

            List<String> ids = new ArrayList<>(stack.getPanelIds());

            if (ids.contains(droppedPanelId))
            {
                return stack.copyWithActivePanel(droppedPanelId);
            }

            int targetIndex = ids.indexOf(targetPanelId);

            if (targetIndex < 0 || targetIndex >= ids.size())
            {
                ids.add(droppedPanelId);
            }
            else
            {
                ids.add(targetIndex + (before ? 0 : 1), droppedPanelId);
            }

            return new StackNode(ids, droppedPanelId);
        }

        SplitterNode splitter = (SplitterNode) node;

        if (containsPanel(splitter.first, targetPanelId))
        {
            EditorLayoutNode first = copyWithInsertedIntoStack(splitter.first, targetPanelId, droppedPanelId, before);

            if (first != splitter.first)
            {
                return new SplitterNode(splitter.horizontal, splitter.ratio, first, splitter.second);
            }
        }

        if (containsPanel(splitter.second, targetPanelId))
        {
            EditorLayoutNode second = copyWithInsertedIntoStack(splitter.second, targetPanelId, droppedPanelId, before);

            if (second != splitter.second)
            {
                return new SplitterNode(splitter.horizontal, splitter.ratio, splitter.first, second);
            }
        }

        return node;
    }

    private static boolean containsPanel(EditorLayoutNode node, String panelId)
    {
        if (node == null)
        {
            return false;
        }

        if (node instanceof PanelNode)
        {
            return ((PanelNode) node).getPanelId().equals(panelId);
        }

        if (node instanceof StackNode)
        {
            return ((StackNode) node).containsPanel(panelId);
        }

        SplitterNode splitter = (SplitterNode) node;

        return containsPanel(splitter.first, panelId) || containsPanel(splitter.second, panelId);
    }

    private static List<String> normalizePanelIds(List<String> panelIds)
    {
        List<String> ids = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();

        for (String id : panelIds)
        {
            if (id == null || id.isEmpty() || seen.contains(id))
            {
                continue;
            }

            seen.add(id);
            ids.add(id);
        }

        return ids;
    }

    private static class RemoveResult
    {
        public final EditorLayoutNode node;
        public final boolean changed;

        public RemoveResult(EditorLayoutNode node, boolean changed)
        {
            this.node = node;
            this.changed = changed;
        }
    }

    public static class SplitterNode extends EditorLayoutNode
    {
        /** true = horizontal (split by height), false = vertical (split by width). */
        private final boolean horizontal;
        private float ratio;
        private final EditorLayoutNode first;
        private final EditorLayoutNode second;

        public SplitterNode(boolean horizontal, float ratio, EditorLayoutNode first, EditorLayoutNode second)
        {
            this.horizontal = horizontal;
            this.ratio = MathUtils.clamp(ratio, MIN_RATIO, MAX_RATIO);
            this.first = first;
            this.second = second;
        }

        public boolean isHorizontal()
        {
            return this.horizontal;
        }

        public float getRatio()
        {
            return this.ratio;
        }

        public void setRatio(float ratio)
        {
            this.ratio = ratio;
        }

        @Override
        public void computeBounds(float x, float y, float w, float h, Map<String, float[]> out)
        {
            if (this.horizontal)
            {
                float h1 = h * this.ratio;
                float h2 = h - h1;

                this.first.computeBounds(x, y, w, h1, out);
                this.second.computeBounds(x, y + h1, w, h2, out);
            }
            else
            {
                float w1 = w * this.ratio;
                float w2 = w - w1;

                this.first.computeBounds(x, y, w1, h, out);
                this.second.computeBounds(x + w1, y, w2, h, out);
            }
        }

 public EditorLayoutNode getFirst()
        {
            return this.first;
        }

        public EditorLayoutNode getSecond()
        {
            return this.second;
        }

        @Override
        public BaseType toData()
        {
            MapType map = new MapType();
            map.putString("type", TYPE_SPLITTER);
            map.putString("dir", this.horizontal ? DIR_H : DIR_V);
            map.putFloat("ratio", this.ratio);
            map.put("first", this.first.toData());
            map.put("second", this.second.toData());
            return map;
        }
    }

    public static class PanelNode extends EditorLayoutNode
    {
        private final String panelId;

        public PanelNode(String panelId)
        {
            this.panelId = panelId;
        }

                @Override
        public void computeBounds(float x, float y, float w, float h, Map<String, float[]> out)
        {
            out.put(this.panelId, new float[] {x, y, w, h});
        }

public String getPanelId()
        {
            return this.panelId;
        }

        @Override
        public BaseType toData()
        {
            MapType map = new MapType();
            map.putString("type", TYPE_PANEL);
            map.putString("id", this.panelId);
            return map;
        }
    }

    public static class StackNode extends EditorLayoutNode
    {
        private final List<String> panelIds;
        private final String activePanelId;

        public StackNode(List<String> panelIds, String activePanelId)
        {
            this.panelIds = normalizePanelIds(panelIds);

            String active = activePanelId;

            if (active == null || active.isEmpty() || !this.panelIds.contains(active))
            {
                active = this.panelIds.isEmpty() ? "" : this.panelIds.get(0);
            }

            this.activePanelId = active;
        }

                @Override
        public void computeBounds(float x, float y, float w, float h, Map<String, float[]> out)
        {
            for (String panelId : this.panelIds)
            {
                out.put(panelId, new float[] {x, y, w, h});
            }
        }

public List<String> getPanelIds()
        {
            return this.panelIds;
        }

        public String getActivePanelId()
        {
            return this.activePanelId;
        }

        public boolean containsPanel(String panelId)
        {
            return this.panelIds.contains(panelId);
        }

        public StackNode copyWithActivePanel(String panelId)
        {
            return new StackNode(this.panelIds, panelId);
        }

        @Override
        public BaseType toData()
        {
            MapType map = new MapType();
            ListType ids = new ListType();

            for (String id : this.panelIds)
            {
                ids.addString(id);
            }

            map.putString("type", TYPE_STACK);
            map.put("ids", ids);
            map.putString("active", this.activePanelId);

            return map;
        }
    }

    public static void computeSplitterHandles(EditorLayoutNode node, float x, float y, float w, float h, List<SplitterHandleInfo> out)
    {
        computeSplitterHandles(node, x, y, w, h, x, y, w, h, out);
    }

    private static void computeSplitterHandles(EditorLayoutNode node, float x, float y, float w, float h, float px, float py, float pw, float ph, List<SplitterHandleInfo> out)
    {
        if (!(node instanceof SplitterNode))
        {
            return;
        }

        SplitterNode splitter = (SplitterNode) node;
        float half = 0.02F * 0.5F;

        if (splitter.horizontal)
        {
            float h1 = h * splitter.getRatio();

            out.add(new SplitterHandleInfo(splitter, x, y + h1 - half, w, 0.02F, x, y, w, h, x, y, w, h, true));
            computeSplitterHandles(splitter.first, x, y, w, h1, x, y, w, h1, out);
            computeSplitterHandles(splitter.second, x, y + h1, w, h - h1, x, y + h1, w, h - h1, out);
        }
        else
        {
            float w1 = w * splitter.getRatio();

            out.add(new SplitterHandleInfo(splitter, x + w1 - half, y, 0.02F, h, x, y, w, h, x, y, w, h, false));
            computeSplitterHandles(splitter.first, x, y, w1, h, x, y, w1, h, out);
            computeSplitterHandles(splitter.second, x + w1, y, w - w1, h, x + w1, y, w - w1, h, out);
        }
    }

    public static class SplitterHandleInfo
    {
        public final SplitterNode splitter;
        public final float hx;
        public final float hy;
        public final float hw;
        public final float hh;
        public final float sx;
        public final float sy;
        public final float sw;
        public final float sh;
        public final float px;
        public final float py;
        public final float pw;
        public final float ph;
        public final boolean horizontal;

        public SplitterHandleInfo(SplitterNode splitter, float hx, float hy, float hw, float hh, float sx, float sy, float sw, float sh, float px, float py, float pw, float ph, boolean horizontal)
        {
            this.splitter = splitter;
            this.hx = hx;
            this.hy = hy;
            this.hw = hw;
            this.hh = hh;
            this.sx = sx;
            this.sy = sy;
            this.sw = sw;
            this.sh = sh;
            this.px = px;
            this.py = py;
            this.pw = pw;
            this.ph = ph;
            this.horizontal = horizontal;
        }

        public SplitterHandleInfo(SplitterNode splitter, float hx, float hy, float hw, float hh, float sx, float sy, float sw, float sh, boolean horizontal)
        {
            this(splitter, hx, hy, hw, hh, sx, sy, sw, sh, sx, sy, sw, sh, horizontal);
        }
    }
}
