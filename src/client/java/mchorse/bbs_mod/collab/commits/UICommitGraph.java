package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPicker;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Interactive CML 3.0 commit DAG canvas: renders commit lanes, active/inactive edges,
 * full-row selection, all branch tip pills, player avatars, and smooth vertical/horizontal scrolling.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitGraph extends UIElement
{
    public static final int HEADER = 24;
    public static final int ROW_H = 24;
    public static final int NODE = 8;

    private static final int LANE = 15;
    private static final int MIN_COLUMN = 260;
    private static final int LINE_COLOR = 0xff5a6478;
    private static final int INACTIVE_LINE = 0xff363d4a;
    private static final int WATCHER_SIZE = 12;
    private static final int WATCHER_GAP = 2;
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
    private final Scroll hScroll = new Scroll(this.body, 32, ScrollDirection.HORIZONTAL);

    private Node selected;
    private String selectionFilm = "";
    private int version = -1;
    private boolean pinned = true;
    private String solo;

    public SelectionListener listener;

    public UICommitGraph()
    {
        super();

        this.scroll.scrollSpeed = ROW_H * 2;
        this.hScroll.scrollSpeed = 48;
    }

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
        this.pinned = true;
        this.hScroll.setScroll(0D);
        this.rebuild();
    }

    public String getSoloFilm()
    {
        return this.solo == null ? "" : this.solo;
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

    public String currentCommitId(String filmId)
    {
        return this.currentCommit(filmId);
    }

    public List<String> branchesOf(String filmId)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph == null)
        {
            return Collections.emptyList();
        }

        List<String> names = new ArrayList<>(graph.branches.keySet());

        if (!graph.current.isEmpty() && !names.contains(graph.current))
        {
            names.add(0, graph.current);
        }

        return names;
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
        boolean wasPinned = this.pinned;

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

        if (wasPinned && this.selected == null)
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
        if (!UICollabChrome.isCollabConnected())
        {
            return;
        }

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
        picker.wh(200, 140);

        context.menu.overlay.add(picker);
        picker.setup(context.globalX(x), context.globalY(y));
        picker.bounds(context.menu.main, 2);
        picker.resize();
    }

    public Node nodeAt(int x, int y)
    {
        if (!this.body.isInside(x, y))
        {
            return null;
        }

        this.layoutScreenNodes();

        for (Node node : this.nodes)
        {
            int top = this.rowTop(node.layout.row);
            int colLeft = this.columnLeft(node.layout.column);
            int colRight = colLeft + this.columnWidth();

            if (y >= top && y < top + ROW_H && x >= colLeft && x < colRight)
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

        this.body.set(this.area.x, this.area.y + HEADER, this.area.w, Math.max(0, this.area.h - HEADER));
        this.updateScroll();

        if (this.pinned)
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
        this.hScroll.drag(context.mouseX, context.mouseY);
        this.updateScroll();
        this.layoutScreenNodes();

        this.renderHeader(context);

        context.batcher.clip(this.body, context);

        if (this.nodes.isEmpty())
        {
            FontRenderer font = context.batcher.getFont();
            String empty = UIKeys.COLLAB_COMMITS_EMPTY.get();

            context.batcher.textShadow(
                empty,
                this.body.mx() - font.getWidth(empty) / 2,
                this.body.my() - font.getHeight() / 2,
                Colors.LIGHTEST_GRAY
            );
        }
        else
        {
            this.renderColumnDividers(context);
            this.renderRows(context);
            this.renderEdges(context);
            this.renderNodes(context);
        }

        context.batcher.unclip(context);
        this.scroll.renderScrollbar(context.batcher);
        this.hScroll.renderScrollbar(context.batcher);
        super.render(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && (this.scroll.mouseClicked(context) || this.hScroll.mouseClicked(context)))
        {
            this.pinned = false;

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
        this.hScroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.body.isInside(context) && context.mouseWheel != 0D)
        {
            if (Window.isShiftPressed() && this.hScroll.hasScrollbar())
            {
                this.hScroll.mouseScroll(context);

                return true;
            }

            this.pinned = false;
            this.scroll.mouseScroll(context);

            if (context.mouseWheel < 0D && this.atEnd())
            {
                this.pinned = true;
            }

            return true;
        }

        return super.subMouseScrolled(context);
    }

    private void renderHeader(UIContext context)
    {
        Area headerArea = new Area(this.area.x, this.area.y, this.area.w, HEADER);
        int bg = 0xff1c212c;

        context.batcher.box(headerArea.x, headerArea.y, headerArea.ex(), headerArea.ey(), bg);
        context.batcher.box(headerArea.x, headerArea.ey() - 1, headerArea.ex(), headerArea.ey(), BBSSettings.dividerColor());

        context.batcher.clip(headerArea, context);

        FontRenderer font = context.batcher.getFont();
        int colW = this.columnWidth();

        for (int i = 0; i < this.columnOrder.size(); i++)
        {
            String filmId = this.columnOrder.get(i);
            String branch = this.headBranch(filmId);
            String name = this.shortName(filmId);
            int colX = this.columnLeft(i);
            int y = this.area.y + (HEADER - font.getHeight()) / 2;
            int pillW = branch.isEmpty() ? 0 : font.getWidth(branch) + 12;
            int maxNameW = Math.max(24, colW - pillW - 22);
            String clipped = font.limitToWidth(name, maxNameW);

            if (i > 0)
            {
                context.batcher.box(colX, headerArea.y + 3, colX + 1, headerArea.ey() - 3, BBSSettings.dividerColor());
            }

            context.batcher.textShadow(clipped, colX + 8, y, Colors.WHITE);

            if (!branch.isEmpty())
            {
                int accent = Colors.A100 | BBSSettings.primaryColor.get();
                int pillX = colX + colW - pillW - 8;

                UICollabChrome.renderPill(context, pillX, this.area.y + (HEADER - 14) / 2, branch, accent);
            }
        }

        context.batcher.unclip(context);
    }

    private void renderColumnDividers(UIContext context)
    {
        for (int i = 1; i < this.columnOrder.size(); i++)
        {
            int x = this.columnLeft(i);

            context.batcher.box(x, this.body.y, x + 1, this.body.ey(), 0x33ffffff);
        }
    }

    private void renderRows(UIContext context)
    {
        int accent = Colors.A100 | BBSSettings.primaryColor.get();
        int colW = this.columnWidth();

        for (Node node : this.nodes)
        {
            int top = this.rowTop(node.layout.row);

            if (top + ROW_H <= this.body.y || top >= this.body.ey())
            {
                continue;
            }

            int x = this.columnLeft(node.layout.column);
            boolean selected = node == this.selected;
            boolean head = node.layout.commit.id.equals(this.currentCommit(node.filmId));
            boolean hover = this.isHover(context, node, top);

            if (selected)
            {
                context.batcher.box(x + 1, top, x + colW - 1, top + ROW_H, Colors.setA(accent, 0.28F));
                context.batcher.box(x + 1, top, x + 4, top + ROW_H, accent);
            }
            else if (head)
            {
                context.batcher.box(x + 1, top, x + colW - 1, top + ROW_H, Colors.setA(accent, 0.14F));
                context.batcher.box(x + 1, top, x + 3, top + ROW_H, accent);
            }
            else if (hover)
            {
                context.batcher.box(x + 1, top, x + colW - 1, top + ROW_H, 0x22ffffff);
            }
            else if ((node.layout.row & 1) == 1)
            {
                context.batcher.box(x + 1, top, x + colW - 1, top + ROW_H, 0x0effffff);
            }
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
        int accent = Colors.A100 | BBSSettings.primaryColor.get();
        FontRenderer font = context.batcher.getFont();
        int colW = this.columnWidth();

        for (Node node : this.nodes)
        {
            int rowTop = this.rowTop(node.layout.row);

            if (rowTop + ROW_H <= this.body.y || rowTop >= this.body.ey())
            {
                continue;
            }

            boolean hover = this.isHover(context, node, rowTop);
            boolean lit = hover || node == this.selected;
            boolean head = node.layout.commit.id.equals(this.currentCommit(node.filmId));
            int left = node.layout.x - NODE / 2;
            int top = node.layout.y - NODE / 2;
            int right = node.layout.x + NODE / 2 + 1;
            int bottom = node.layout.y + NODE / 2 + 1;
            int color = 0xff000000 | (this.commitColor(node.filmId, node.layout.commit) & 0xffffff);

            if (node.layout.active)
            {
                context.batcher.box(left, top, right, bottom, color);
                context.batcher.box(left + 2, top + 2, right - 2, bottom - 2, Colors.setA(Colors.WHITE, 0.35F));
            }
            else
            {
                context.batcher.box(left, top, right, bottom, 0xff161b24);
                context.batcher.outline(left, top, right, bottom, Colors.mulA(color, 0.55F));
            }

            if (head)
            {
                context.batcher.outline(left - 2, top - 2, right + 2, bottom + 2, accent);
            }

            if (node == this.selected)
            {
                context.batcher.outline(left - 3, top - 3, right + 3, bottom + 3, Colors.WHITE);
            }

            List<UUID> watchers = this.watchers(node);
            int avatarSpace = this.avatarSpace(watchers);
            int colRight = this.columnLeft(node.layout.column) + colW - 8;
            int contentRight = colRight - avatarSpace;
            int cursorX = this.textX(node);
            int textY = node.layout.y - font.getHeight() / 2;

            /* Short commit hash pill */
            String hash = node.layout.commit.shortId();
            int hashW = font.getWidth(hash) + 8;

            context.batcher.box(cursorX, node.layout.y - 6, cursorX + hashW, node.layout.y + 7, 0x44000000);
            context.batcher.outline(cursorX, node.layout.y - 6, cursorX + hashW, node.layout.y + 7, 0x30ffffff);
            context.batcher.textShadow(hash, cursorX + 4, textY, node.layout.active ? Colors.LIGHTER_GRAY : Colors.GRAY);
            cursorX += hashW + 6;

            /* Branch pointer pills on tip commits (shows ALL branches pointing here) */
            List<String> branchesHere = this.branchesPointingTo(node.filmId, node.layout.commit.id);
            String currentBranch = this.headBranch(node.filmId);

            for (String branchName : branchesHere)
            {
                int pillW = font.getWidth(branchName) + 12;

                if (cursorX + pillW + 24 > contentRight)
                {
                    break;
                }

                boolean activeBranch = branchName.equals(currentBranch);
                int pillColor = activeBranch ? accent : 0xff6b7a94;

                UICollabChrome.renderPill(context, cursorX, node.layout.y - 7, branchName, pillColor);
                cursorX += pillW + 4;
            }

            /* Commit message */
            int msgMaxW = Math.max(20, contentRight - cursorX - 4);
            String message = font.limitToWidth(CommitUi.displayMessage(node.layout.commit), msgMaxW);
            int msgColor = node.layout.active ? (lit ? Colors.WHITE : Colors.LIGHTER_GRAY) : Colors.GRAY;

            context.batcher.textShadow(message, cursorX, textY, msgColor);

            this.renderWatchers(context, node, rowTop, watchers);
        }
    }

    private List<String> branchesPointingTo(String filmId, String commitId)
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph == null || graph.branches.isEmpty() || commitId == null)
        {
            return Collections.emptyList();
        }

        List<String> result = new ArrayList<>();

        for (Map.Entry<String, String> entry : graph.branches.entrySet())
        {
            if (commitId.equals(entry.getValue()))
            {
                if (entry.getKey().equals(graph.current))
                {
                    result.add(0, entry.getKey());
                }
                else
                {
                    result.add(entry.getKey());
                }
            }
        }

        return result;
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

        return count == 0 ? 0 : count * WATCHER_SIZE + (count - 1) * WATCHER_GAP + 8;
    }

    private void renderWatchers(UIContext context, Node node, int rowTop, List<UUID> watchers)
    {
        int count = Math.min(watchers.size(), WATCHER_MAX);

        if (count == 0)
        {
            return;
        }

        int total = count * WATCHER_SIZE + (count - 1) * WATCHER_GAP;
        int x = this.columnLeft(node.layout.column) + this.columnWidth() - 10 - total;
        int y = rowTop + (ROW_H - WATCHER_SIZE) / 2;

        for (int i = 0; i < count; i++)
        {
            UUID uuid = watchers.get(i);
            Integer color = CollabPresenceClient.getPlayerColor(uuid);

            if (color != null)
            {
                context.batcher.box(x - 1, y - 1, x + WATCHER_SIZE + 1, y + WATCHER_SIZE + 1, color | 0xff000000);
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
        int cols = Math.max(1, this.columnOrder.size());

        return cols == 1 ? Math.max(120, this.area.w) : Math.max(MIN_COLUMN, this.area.w / cols);
    }

    private int columnLeft(int column)
    {
        return this.area.x + column * this.columnWidth() - (int) this.hScroll.getScroll();
    }

    private int laneBase(int column, String filmId)
    {
        return this.columnLeft(column) + 16 + this.maxAbsLane(filmId) * LANE;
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
        int colLeft = this.columnLeft(node.layout.column);

        return this.body.isInside(context.mouseX, context.mouseY)
            && context.mouseY >= top && context.mouseY < top + ROW_H
            && context.mouseX >= colLeft
            && context.mouseX < colLeft + this.columnWidth();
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

        this.scroll.scrollSize = (this.nodes.isEmpty() ? 0 : (maxRow + 1) * ROW_H) + 12;
        this.scroll.clamp();

        this.hScroll.scrollSize = this.columnOrder.size() <= 1 ? 0 : this.columnOrder.size() * this.columnWidth();
        this.hScroll.clamp();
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
}
