package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPicker;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Interactive commit DAG canvas: renders one column per visible film, branch lanes,
 * active/inactive edge paths, branch badges, player avatars, and commit colour pickers.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitGraph extends UIElement
{
    public static final int HEADER = 20;
    public static final int ROW_H = 18;
    public static final int NODE = 9;

    private static final int LANE = 14;
    private static final int MIN_COLUMN = 220;
    private static final int LINE_COLOR = 0xFF4A4A4A;
    private static final int INACTIVE_LINE = 0xFF303030;
    private static final int WATCHER_SIZE = 10;
    private static final int WATCHER_GAP = 1;
    private static final int WATCHER_MAX = 4;

    public static final class Node
    {
        public final CommitGraphLayout.Node layout;
        public final String filmId;

        public Node(CommitGraphLayout.Node layout)
        {
            this.layout = layout;
            this.filmId = layout.filmId;
        }
    }

    public interface SelectionListener
    {
        void onSelect(Node node);
    }

    private final Map<String, Boolean> shown = new LinkedHashMap<>();
    private final Map<String, Long> requested = new HashMap<>();
    private final List<String> columnOrder = new ArrayList<>();
    private final List<Node> nodes = new ArrayList<>();
    private final List<CommitGraphLayout.Node> layoutNodes = new ArrayList<>();
    private final Map<String, Integer> maxAbsLanes = new HashMap<>();
    private final Area body = new Area();
    private final Scroll scroll = new Scroll(this.body, ROW_H);

    private Node selected;
    private String selectionFilm = "";
    private int version = -1;
    private boolean pinned = true;
    private String solo;

    public SelectionListener listener;

    public boolean isShown(String filmId)
    {
        if (this.solo != null)
        {
            return this.solo.equals(filmId);
        }

        return this.shown.containsKey(filmId) ? this.shown.get(filmId) : true;
    }

    public void showOnly(String filmId)
    {
        this.solo = filmId == null || filmId.isEmpty() ? null : filmId;
        this.rebuild();
    }

    public String actionFilm()
    {
        if (this.solo != null)
        {
            return this.solo;
        }

        if (this.selected != null)
        {
            return this.selected.filmId;
        }

        return this.columnOrder.isEmpty() ? "" : this.columnOrder.get(0);
    }

    public void setShown(String filmId, boolean show)
    {
        this.shown.put(filmId, show);
        this.rebuild();
    }

    public String commitBranch(String filmId)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        return graph == null ? "" : graph.current;
    }

    public Node selected()
    {
        return this.selected;
    }

    public void select(Node node)
    {
        if (node != null)
        {
            this.selected = node;
            this.selectionFilm = node.filmId;
            this.pinned = false;
        }
        else
        {
            if (this.selectionFilm.isEmpty() && this.selected != null)
            {
                this.selectionFilm = this.selected.filmId;
            }

            this.selected = null;
        }

        if (this.listener != null)
        {
            this.listener.onSelect(node);
        }

        if (!this.selectionFilm.isEmpty())
        {
            CollabCommitClientNetwork.sendCommitSelection(this.selectionFilm, node == null ? "" : node.layout.commit.id);

            if (node == null)
            {
                this.selectionFilm = "";
            }
        }
    }

    public void rebuild()
    {
        String previousFilm = this.selected == null ? "" : this.selected.filmId;
        String previousId = this.selected == null ? "" : this.selected.layout.commit.id;
        boolean wasAtEnd = this.pinned || this.atEnd();

        this.version = FilmCommitClient.version();
        this.columnOrder.clear();
        this.nodes.clear();
        this.layoutNodes.clear();
        this.maxAbsLanes.clear();
        this.selected = null;

        List<CommitGraphLayout.FilmColumnInput> inputs = new ArrayList<>();

        if (this.solo != null)
        {
            this.collectColumnInput(this.solo, inputs);
        }
        else
        {
            for (FilmCommitClient.IndexEntry entry : FilmCommitClient.index())
            {
                if (this.isShown(entry.id))
                {
                    this.collectColumnInput(entry.id, inputs);
                }
            }
        }

        CommitGraphLayout.Result result = CommitGraphLayout.build(inputs);

        this.layoutNodes.addAll(result.nodes);
        this.maxAbsLanes.putAll(result.maxAbsLanes);

        for (CommitGraphLayout.Node layout : result.nodes)
        {
            Node node = new Node(layout);

            this.nodes.add(node);

            if (node.filmId.equals(previousFilm) && node.layout.commit.id.equals(previousId))
            {
                this.selected = node;
            }
        }

        this.updateScroll();

        if (wasAtEnd && !previousId.isEmpty() && this.selected == null)
        {
            this.scrollToEnd();
        }
        else if (wasAtEnd && previousId.isEmpty())
        {
            this.scrollToEnd();
        }
    }

    private void collectColumnInput(String filmId, List<CommitGraphLayout.FilmColumnInput> inputs)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph == null)
        {
            this.request(filmId);

            return;
        }

        if (graph.commits.isEmpty())
        {
            return;
        }

        this.columnOrder.add(filmId);
        inputs.add(new CommitGraphLayout.FilmColumnInput(filmId, graph.current, graph.head, graph.branches, graph.commits));
    }

    private void request(String filmId)
    {
        Long last = this.requested.get(filmId);

        if (last == null || System.currentTimeMillis() - last > 3000L)
        {
            this.requested.put(filmId, System.currentTimeMillis());
            CollabCommitClientNetwork.sendCommitsQuery(filmId);
        }
    }

    public void openCommitColor(UIContext context, String filmId, String commitId, int x, int y)
    {
        if (commitId == null || commitId.isEmpty())
        {
            return;
        }

        FilmCommit commit = FilmCommitClient.commit(filmId, commitId);
        int current = commit == null ? BBSSettings.primaryColor() : this.commitColor(filmId, commit);
        UIColorPicker picker = new UIColorPicker((color) -> CollabCommitClientNetwork.queueCommitColor(filmId, commitId, color));

        picker.setColor(current);
        picker.wh(200, 85);

        context.menu.overlay.add(picker);
        picker.setup(context.globalX(x), context.globalY(y));
        picker.bounds(context.menu.main, 2);
        picker.resize();
    }

    public Node nodeAt(int x, int y)
    {
        this.layoutScreenNodes();

        for (Node node : this.nodes)
        {
            if (Math.abs(node.layout.x - x) <= NODE && Math.abs(node.layout.y - y) <= NODE)
            {
                return node;
            }
        }

        return null;
    }

    @Override
    public void resize()
    {
        super.resize();

        boolean wasAtEnd = this.pinned || this.atEnd();

        this.body.set(this.area.x, this.area.y + HEADER, this.area.w, Math.max(0, this.area.h - HEADER));
        this.updateScroll();

        if (wasAtEnd)
        {
            this.scrollToEnd();
        }
    }

    @Override
    public void render(UIContext context)
    {
        if (this.version != FilmCommitClient.version())
        {
            this.rebuild();
        }

        this.scroll.drag(context.mouseX, context.mouseY);
        this.updateScroll();
        this.layoutScreenNodes();

        int header = Colors.A50 | (BBSSettings.chromeSurface() & 0xFFFFFF);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + HEADER, header);
        context.batcher.box(this.area.x, this.area.y + HEADER - 1, this.area.ex(), this.area.y + HEADER, BBSSettings.dividerColor());

        for (int i = 0; i < this.columnOrder.size(); i++)
        {
            String filmId = this.columnOrder.get(i);
            String branch = this.headBranch(filmId);
            String name = this.shortName(filmId);
            int x = this.columnX(i);
            int y = this.area.y + (HEADER - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(name, x, y, CommitRowStyle.textColor(true));

            if (!branch.isEmpty())
            {
                context.batcher.textShadow("\u00B7 " + branch, x + context.batcher.getFont().getWidth(name) + 5, y, Colors.GRAY);
            }
        }

        context.batcher.clip(this.body, context);

        if (this.nodes.isEmpty())
        {
            String empty = UIKeys.COLLAB_COMMITS_EMPTY.get();

            context.batcher.text(empty, this.body.x + (this.body.w - context.batcher.getFont().getWidth(empty)) / 2,
                this.body.my() - context.batcher.getFont().getHeight() / 2, Colors.GRAY);
        }
        else
        {
            this.renderRows(context);
            this.renderEdges(context);
            this.renderNodes(context);
        }

        context.batcher.unclip(context);
        this.scroll.renderScrollbar(context.batcher);
        super.render(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (context.mouseButton == 0 && this.body.isInside(context))
        {
            this.select(this.nodeAt(context.mouseX, context.mouseY));

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.body.isInside(context) && context.mouseWheel != 0D)
        {
            this.pinned = false;
            this.scroll.mouseScroll(context);

            if (this.atEnd())
            {
                this.pinned = true;
            }

            return true;
        }

        return super.subMouseScrolled(context);
    }

    private void renderRows(UIContext context)
    {
        int accent = BBSSettings.primaryColor();

        for (Node node : this.nodes)
        {
            int top = this.rowTop(node.layout.row);

            if (top + ROW_H <= this.body.y || top >= this.body.ey())
            {
                continue;
            }

            int x = this.columnX(node.layout.column) - 8;
            int w = this.columnWidth() - 4;
            boolean selected = node == this.selected;

            if (!selected && node.layout.commit.id.equals(this.currentCommit(node.filmId)))
            {
                CommitRowStyle.carried(context.batcher, x, top, w, ROW_H);
                context.batcher.box(x, top, x + 2, top + ROW_H, accent);
            }

            CommitRowStyle.row(context.batcher, x, top, w, ROW_H, 0, false, this.isHover(context, node, top), selected);
        }
    }

    private void renderEdges(UIContext context)
    {
        for (Node node : this.nodes)
        {
            int color = node.layout.active ? LINE_COLOR : INACTIVE_LINE;

            for (int[] parent : node.layout.parents)
            {
                int parentY = this.rowY(parent[0]);
                int parentX = this.laneX(node.layout.column, node.filmId, parent[1]);
                int minY = Math.min(node.layout.y, parentY);
                int maxY = Math.max(node.layout.y, parentY);
                int minX = Math.min(node.layout.x, parentX);
                int maxX = Math.max(node.layout.x, parentX);

                if (maxY < this.body.y || minY > this.body.ey() || maxX < this.body.x || minX > this.body.ex())
                {
                    continue;
                }

                this.drawSegment(context, node.layout.x, node.layout.y, node.layout.x, parentY, color);

                if (parentX != node.layout.x)
                {
                    this.drawSegment(context, node.layout.x, parentY, parentX, parentY, color);
                }
            }
        }
    }

    private void drawSegment(UIContext context, int x1, int y1, int x2, int y2, int color)
    {
        boolean vertical = x1 == x2;
        int fixed = vertical ? x1 : y1;
        int low = vertical ? Math.min(y1, y2) : Math.min(x1, x2);
        int high = vertical ? Math.max(y1, y2) : Math.max(x1, x2);
        List<int[]> pieces = CommitGraphLayout.splitObstructedSegment(this.layoutNodes, NODE / 2, vertical, fixed, low, high);

        for (int[] piece : pieces)
        {
            if (vertical)
            {
                this.line(context, fixed, piece[0], fixed, piece[1], color);
            }
            else
            {
                this.line(context, piece[0], fixed, piece[1], fixed, color);
            }
        }
    }

    private void renderNodes(UIContext context)
    {
        int accent = BBSSettings.primaryColor();

        for (Node node : this.nodes)
        {
            int rowTop = this.rowTop(node.layout.row);

            if (rowTop + ROW_H <= this.body.y || rowTop >= this.body.ey())
            {
                continue;
            }

            boolean hover = this.isHover(context, node, rowTop);
            boolean lit = hover || node == this.selected;
            int left = node.layout.x - NODE / 2;
            int top = node.layout.y - NODE / 2;
            int right = node.layout.x + NODE / 2 + 1;
            int bottom = node.layout.y + NODE / 2 + 1;
            int color = this.commitColor(node.filmId, node.layout.commit);

            if (node.layout.active)
            {
                context.batcher.box(left, top, right, bottom, color);
            }
            else
            {
                context.batcher.outline(left, top, right, bottom, Colors.mulA(color, 0.35F));
            }

            if (node.layout.tip && node.layout.commit.id.equals(this.currentCommit(node.filmId)))
            {
                context.batcher.outline(left - 2, top - 2, right + 2, bottom + 2, accent);
            }

            if (node == this.selected)
            {
                context.batcher.outline(left - 3, top - 3, right + 3, bottom + 3, Colors.WHITE);
            }

            List<UUID> watchers = this.watchers(node);
            int avatarSpace = this.avatarSpace(watchers);
            int rowRight = this.columnX(node.layout.column) + this.columnWidth() - 12;
            int textRight = rowRight - 4 - avatarSpace;
            String label = node.layout.commit.shortId() + "  " + CommitUi.displayMessage(node.layout.commit);
            String text = this.fit(context, label, Math.max(24, textRight - this.textX(node)));
            int textY = node.layout.y - context.batcher.getFont().getHeight() / 2;

            context.batcher.textShadow(text, this.textX(node), textY,
                node.layout.active ? CommitRowStyle.textColor(lit) : CommitRowStyle.textColor(lit, Colors.GRAY));

            if (node.layout.tip)
            {
                String branch = node.layout.commit.branch;
                int tagX = this.textX(node) + context.batcher.getFont().getWidth(text) + 8;
                int tagWidth = 10 + context.batcher.getFont().getWidth(branch);

                if (tagX + tagWidth <= rowRight - 4 - avatarSpace)
                {
                    context.batcher.box(tagX, node.layout.y - 1, tagX + 3, node.layout.y + 2, node.layout.active ? accent : Colors.GRAY);
                    context.batcher.textShadow(branch, tagX + 7, textY,
                        node.layout.active ? Colors.GRAY : CommitRowStyle.textColor(false, Colors.GRAY));
                }
            }

            this.renderWatchers(context, node, rowTop, watchers);
        }
    }

    private List<UUID> watchers(Node node)
    {
        UUID local = MinecraftClient.getInstance().player == null ? null : MinecraftClient.getInstance().player.getUuid();
        List<UUID> selected = CollabCommitClientNetwork.commitWatchers(node.filmId, node.layout.commit.id);
        List<UUID> positions = new ArrayList<>(CollabCommitClientNetwork.commitPositions(node.filmId, node.layout.commit.id));

        if (local != null && !positions.contains(local) && node.layout.commit.id.equals(this.currentCommit(node.filmId)))
        {
            positions.add(local);
        }

        if (selected.isEmpty() && positions.isEmpty())
        {
            return selected;
        }

        List<UUID> all = new ArrayList<>();

        for (UUID uuid : positions)
        {
            if (!all.contains(uuid))
            {
                all.add(uuid);
            }
        }

        for (UUID uuid : selected)
        {
            if (!all.contains(uuid))
            {
                all.add(uuid);
            }
        }

        if (all.size() <= 1 || local == null || !all.contains(local))
        {
            return all;
        }

        List<UUID> ordered = new ArrayList<>(all.size());

        ordered.add(local);

        for (UUID uuid : all)
        {
            if (!uuid.equals(local))
            {
                ordered.add(uuid);
            }
        }

        return ordered;
    }

    private int avatarSpace(List<UUID> watchers)
    {
        int count = Math.min(watchers.size(), WATCHER_MAX);

        return count == 0 ? 0 : count * WATCHER_SIZE + (count - 1) * WATCHER_GAP + 6;
    }

    private void renderWatchers(UIContext context, Node node, int rowTop, List<UUID> watchers)
    {
        int count = Math.min(watchers.size(), WATCHER_MAX);

        if (count == 0)
        {
            return;
        }

        int total = count * WATCHER_SIZE + (count - 1) * WATCHER_GAP;
        int x = this.columnX(node.layout.column) + this.columnWidth() - 12 - 4 - total;
        int y = rowTop + (ROW_H - WATCHER_SIZE) / 2;

        for (int i = 0; i < count; i++)
        {
            UUID uuid = watchers.get(i);
            Integer color = CollabPresenceClient.getPlayerColor(uuid);

            if (color != null)
            {
                context.batcher.box(x - 1, y - 1, x + WATCHER_SIZE + 1, y + WATCHER_SIZE + 1, color | 0xFF000000);
            }

            UIPlayerFaceRenderer.draw(context.batcher, CollabCommitClientNetwork.playerName(uuid), uuid, x, y, WATCHER_SIZE);
            x += WATCHER_SIZE + WATCHER_GAP;
        }
    }

    private void line(UIContext context, int x1, int y1, int x2, int y2, int color)
    {
        int top = Math.max(this.body.y, Math.min(y1, y2));
        int bottom = Math.min(this.body.ey(), Math.max(y1, y2) + 1);

        if (top > bottom)
        {
            return;
        }

        if (x1 == x2)
        {
            context.batcher.box(x1 - 1, top, x1 + 1, bottom, color);
        }
        else
        {
            context.batcher.box(Math.min(x1, x2) - 1, y2 - 1, Math.max(x1, x2) + 1, y2 + 1, color);
        }
    }

    private int columnWidth()
    {
        return Math.max(MIN_COLUMN, this.area.w / Math.max(1, this.columnOrder.size()));
    }

    private int columnX(int column)
    {
        return this.area.x + 10 + column * this.columnWidth();
    }

    private int laneBase(int column, String filmId)
    {
        return this.columnX(column) + 10 + this.maxAbsLane(filmId) * LANE;
    }

    private int laneX(int column, String filmId, int lane)
    {
        return this.laneBase(column, filmId) + lane * LANE;
    }

    private int maxAbsLane(String filmId)
    {
        Integer lane = this.maxAbsLanes.get(filmId);

        return lane == null ? 0 : lane;
    }

    private int textX(Node node)
    {
        return this.laneBase(node.layout.column, node.filmId) + (this.maxAbsLane(node.filmId) + 1) * LANE + 10;
    }

    private int rowTop(int row)
    {
        return this.body.y + row * ROW_H - (int) this.scroll.getScroll();
    }

    private int rowY(int row)
    {
        return this.rowTop(row) + ROW_H / 2;
    }

    private boolean isHover(UIContext context, Node node, int top)
    {
        return this.body.isInside(context.mouseX, context.mouseY)
            && context.mouseY >= top && context.mouseY < top + ROW_H
            && context.mouseX >= this.columnX(node.layout.column) - 8
            && context.mouseX < this.columnX(node.layout.column) + this.columnWidth() - 4;
    }

    private void layoutScreenNodes()
    {
        for (Node node : this.nodes)
        {
            node.layout.x = this.laneX(node.layout.column, node.filmId, node.layout.lane);
            node.layout.y = this.rowY(node.layout.row);
        }
    }

    private boolean atEnd()
    {
        int max = Math.max(0, this.scroll.scrollSize - this.body.h);

        return max <= 0 || this.scroll.getScroll() >= max - 4D;
    }

    private void scrollToEnd()
    {
        this.scroll.setScroll(Math.max(0, this.scroll.scrollSize - this.body.h));
        this.pinned = true;
    }

    private void updateScroll()
    {
        int maxRow = 0;

        for (Node node : this.nodes)
        {
            if (node.layout.row > maxRow)
            {
                maxRow = node.layout.row;
            }
        }

        this.scroll.scrollSize = (this.nodes.isEmpty() ? 0 : (maxRow + 1) * ROW_H) + 8;
        this.scroll.clamp();
    }

    private String headBranch(String filmId)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph != null)
        {
            return graph.current;
        }

        for (Node node : this.nodes)
        {
            if (node.filmId.equals(filmId))
            {
                return node.layout.commit.branch;
            }
        }

        return "";
    }

    private int commitColor(String filmId, FilmCommit commit)
    {
        if (commit.color != 0)
        {
            return commit.color;
        }

        if (CommitColors.has(filmId, commit.id))
        {
            return CommitColors.get(filmId, commit.id);
        }

        return BBSSettings.primaryColor();
    }

    private String shortName(String filmId)
    {
        int slash = filmId.lastIndexOf('/');

        return slash < 0 ? filmId : filmId.substring(slash + 1);
    }

    private String currentCommit(String filmId)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph == null)
        {
            return "";
        }

        String tip = graph.branches.get(graph.current);

        return tip == null ? graph.head : tip;
    }

    private String fit(UIContext context, String text, int width)
    {
        if (context.batcher.getFont().getWidth(text) <= width)
        {
            return text;
        }

        while (text.length() > 3 && context.batcher.getFont().getWidth(text + "...") > width)
        {
            text = text.substring(0, text.length() - 1);
        }

        return text + "...";
    }
}
