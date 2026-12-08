package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Displays metadata and structured diff details for a selected commit, or the open film's
 * uncommitted working tree changes against the current branch head.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitInfo extends UIElement
{
    private static final int LINE_H = 14;
    private static final int FOOTER = 30;
    private static final String[] SECTIONS = {"camera", "replays", "film", "markers", "categories"};

    private static final class Segment
    {
        public final String text;
        public final int color;

        public Segment(String text, int color)
        {
            this.text = text;
            this.color = color;
        }
    }

    private static final class Line
    {
        public final String label;
        public final List<Segment> values = new ArrayList<>();
        public final boolean header;

        public Line(String label, boolean header)
        {
            this.label = label;
            this.header = header;
        }

        public Line value(String text, int color)
        {
            this.values.add(new Segment(text, color));

            return this;
        }
    }

    private final UITextbox message;
    private final UIIcon apply;
    private final boolean rename;

    private final Area body = new Area();
    private final Scroll scroll = new Scroll(this.body, LINE_H);
    private final List<Line> lines = new ArrayList<>();
    private final Map<String, Long> requested = new HashMap<>();

    private UICommitGraph.Node node;
    private String filmId = "";
    private boolean working;
    private long built;
    private long builtVersion = -1L;

    public UICommitInfo()
    {
        this(true);
    }

    public UICommitInfo(boolean rename)
    {
        this.rename = rename;
        this.scroll.scrollSpeed = LINE_H * 2;
        this.message = new UITextbox(FilmCommit.MAX_MESSAGE, (t) ->
        {});
        this.message.placeholder(UIKeys.COLLAB_COMMITS_MESSAGE);
        this.apply = new UIIcon(Icons.SAVED, (b) -> this.applyRename());

        this.message.relative(this).x(8).y(1F, -24).w(1F, -34).h(18);
        this.apply.relative(this).x(1F, -22).y(1F, -24).wh(18, 18);

        if (rename)
        {
            this.add(this.message, this.apply);
        }

        this.updateRenameVisibility();
        this.setVisible(false);
    }

    private boolean isRenameBarVisible()
    {
        return this.rename && this.node != null;
    }

    private void updateRenameVisibility()
    {
        boolean show = this.isRenameBarVisible();

        this.message.setVisible(show);
        this.apply.setVisible(show);
    }

    public void show(String filmId, UICommitGraph.Node node)
    {
        this.node = node;
        this.filmId = node != null ? node.filmId : (filmId == null ? "" : filmId);
        this.working = node == null && !this.filmId.isEmpty();
        this.setVisible(node != null || this.working);
        this.scroll.setScroll(0);

        if (node != null)
        {
            this.message.setText(CommitUi.displayMessage(node.layout.commit));
            this.apply.active(false);
            this.requestDiff();
        }

        this.updateRenameVisibility();
        this.resize();
        this.refresh();
    }

    public void film(String filmId)
    {
        String id = filmId == null ? "" : filmId;

        if (this.node != null || this.filmId.equals(id))
        {
            return;
        }

        this.filmId = id;
        this.working = !id.isEmpty();
        this.setVisible(this.working);
        this.updateRenameVisibility();
        this.resize();
        this.refresh();
    }

    public boolean hasContent()
    {
        return this.node != null || this.working;
    }

    public void refresh()
    {
        this.lines.clear();

        if (this.node != null)
        {
            this.build();
        }
        else if (this.working)
        {
            this.buildWorking();
        }

        this.built = System.currentTimeMillis();
        this.builtVersion = CollabEditSyncQueue.editVersion();
        this.updateScroll();
    }

    private void build()
    {
        FilmCommit commit = this.node.layout.commit;

        this.lines.add(new Line(commit.shortId() + "  " + this.kind(commit.kind) + "  " + commit.branch, true));
        this.lines.add(new Line(UIKeys.COLLAB_COMMITS_AUTHOR.get(), false)
            .value(commit.authorName.isEmpty() ? commit.authorId : commit.authorName, Colors.LIGHTEST_GRAY));
        this.lines.add(new Line(UIKeys.COLLAB_COMMITS_TIME.get(), false)
            .value(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(commit.time)), Colors.LIGHTEST_GRAY));

        this.lines.add(new Line("", false));
        this.lines.add(new Line(UIKeys.COLLAB_COMMITS_CHANGES.get(), true));

        this.addStats(commit.stats);

        MapType diff = FilmCommitClient.diff(this.node.filmId, commit.id);

        if (diff == null)
        {
            this.lines.add(new Line("", false));
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_LOADING.get(), false));
        }
        else
        {
            this.addDiff(diff);
        }
    }

    private void buildWorking()
    {
        FilmCommitClient.Graph graph = FilmCommitClient.graph(this.filmId);
        String branch = graph == null ? "" : graph.current;
        String title = UIKeys.COLLAB_COMMITS_WORKING.get();

        this.lines.add(new Line(branch.isEmpty() ? title : title + "  " + branch, true));

        Film film = CommitUi.liveFilm(this.filmId);

        if (film == null)
        {
            this.lines.add(new Line("", false));
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_WORKING_CLOSED.get(), false));

            return;
        }

        MapType head = this.headSnapshot();

        if (head == null)
        {
            this.lines.add(new Line("", false));
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_LOADING.get(), false));

            return;
        }

        MapType diff = FilmDiffBuilder.diff(head, (MapType) film.toData());

        if (!this.hasChanges(diff))
        {
            this.lines.add(new Line("", false));
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_WORKING_NONE.get(), false));

            return;
        }

        this.lines.add(new Line("", false));
        this.lines.add(new Line(UIKeys.COLLAB_COMMITS_CHANGES.get(), true));

        this.addStats(diff.getMap("stats", null));
        this.addDiff(diff);
    }

    private MapType headSnapshot()
    {
        MapType head = FilmCommitClient.head(this.filmId);

        if (head != null)
        {
            return head;
        }

        String key = "head/" + this.filmId;
        Long last = this.requested.get(key);

        if (last == null || System.currentTimeMillis() - last > 3000L)
        {
            this.requested.put(key, System.currentTimeMillis());
            CollabCommitClientNetwork.sendCommitHead(this.filmId);
        }

        return null;
    }

    private boolean hasChanges(MapType diff)
    {
        for (String section : SECTIONS)
        {
            ListType list = diff.getList(section, null);

            if (list != null && !list.isEmpty())
            {
                return true;
            }
        }

        MapType stats = diff.getMap("stats", null);

        if (stats == null)
        {
            return false;
        }

        MapType clips = stats.getMap("clips", null);

        if (clips != null && clips.getInt("added") + clips.getInt("removed") + clips.getInt("modified") > 0)
        {
            return true;
        }

        if (stats.getInt("kf_added") + stats.getInt("kf_removed") + stats.getInt("kf_modified") > 0)
        {
            return true;
        }

        return stats.getFloat("duration_before") != stats.getFloat("duration_after");
    }

    private void requestDiff()
    {
        if (this.node == null)
        {
            return;
        }

        String filmId = this.node.filmId;
        String commitId = this.node.layout.commit.id;

        if (FilmCommitClient.diff(filmId, commitId) != null)
        {
            return;
        }

        Long last = this.requested.get(filmId + "/" + commitId);

        if (last == null || System.currentTimeMillis() - last > 3000L)
        {
            this.requested.put(filmId + "/" + commitId, System.currentTimeMillis());
            CollabCommitClientNetwork.sendCommitDiff(filmId, commitId);
        }
    }

    private void applyRename()
    {
        if (this.node == null)
        {
            return;
        }

        String text = this.message.getText();

        if (text == null)
        {
            return;
        }

        text = text.trim();

        if (text.isEmpty() || text.equals(this.node.layout.commit.message))
        {
            return;
        }

        CollabCommitClientNetwork.sendCommitRename(this.node.filmId, this.node.layout.commit.id, text);
    }

    private String kind(int kind)
    {
        switch (kind)
        {
            case FilmCommit.KIND_IMPORT: return UIKeys.COLLAB_COMMITS_KIND_IMPORT.get();
            case FilmCommit.KIND_REVERT: return UIKeys.COLLAB_COMMITS_KIND_REVERT.get();
            case FilmCommit.KIND_AUTO: return UIKeys.COLLAB_COMMITS_KIND_AUTO.get();
            default: return UIKeys.COLLAB_COMMITS_KIND_MANUAL.get();
        }
    }

    private void addStats(MapType stats)
    {
        if (stats == null)
        {
            return;
        }

        MapType clips = stats.getMap("clips", null);
        int added = clips == null ? 0 : clips.getInt("added");
        int removed = clips == null ? 0 : clips.getInt("removed");
        int modified = clips == null ? 0 : clips.getInt("modified");

        this.lines.add(this.stat(UIKeys.COLLAB_COMMITS_CLIPS.get(), added, removed, modified));
        this.lines.add(this.stat(UIKeys.COLLAB_COMMITS_KEYFRAMES.get(), stats.getInt("kf_added"), stats.getInt("kf_removed"), stats.getInt("kf_modified")));

        float before = stats.getFloat("duration_before");
        float after = stats.getFloat("duration_after");

        if (before != after)
        {
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_DURATION.get(), false)
                .value((int) before + " \u2192 " + (int) after, Colors.LIGHTEST_GRAY));
        }
    }

    private Line stat(String label, int added, int removed, int modified)
    {
        return new Line(label, false)
            .value("+" + added, Colors.POSITIVE)
            .value("-" + removed, Colors.NEGATIVE)
            .value("~" + modified, Colors.LIGHTER_GRAY);
    }

    private void addDiff(MapType diff)
    {
        String[] labels = {
            UIKeys.COLLAB_COMMITS_CAMERA.get(),
            UIKeys.COLLAB_COMMITS_REPLAYS.get(),
            UIKeys.COLLAB_COMMITS_FILM.get(),
            UIKeys.COLLAB_COMMITS_MARKERS.get(),
            UIKeys.COLLAB_COMMITS_CATEGORIES.get()
        };

        for (int i = 0; i < SECTIONS.length; i++)
        {
            ListType list = diff.getList(SECTIONS[i], null);

            if (list == null || list.isEmpty())
            {
                continue;
            }

            this.lines.add(new Line("", false));
            this.lines.add(new Line(labels[i] + " (" + list.size() + ")", true));

            for (int j = 0; j < Math.min(list.size(), 6); j++)
            {
                MapType entry = list.getMap(j);

                if (entry == null)
                {
                    continue;
                }

                Line line = new Line("  " + this.op(entry.getString("op", "")) + " " + this.subject(entry), false);
                String detail = this.detail(entry);

                if (!detail.isEmpty())
                {
                    line.value(detail, Colors.LIGHTER_GRAY);
                }

                this.lines.add(line);
            }

            if (list.size() > 6)
            {
                this.lines.add(new Line("  ...", false));
            }
        }

        if (diff.getBool("truncated"))
        {
            this.lines.add(new Line("", false));
            this.lines.add(new Line(UIKeys.COLLAB_COMMITS_TRUNCATED.get(), false));
        }
    }

    private String op(String op)
    {
        return op.startsWith("add") ? "+" : (op.startsWith("remov") || op.startsWith("del") ? "-" : "~");
    }

    private String subject(MapType entry)
    {
        String[] keys = {"title", "name", "label", "k", "prop", "type", "kind", "id"};

        for (String key : keys)
        {
            String value = entry.getString(key, "");

            if (!value.isEmpty())
            {
                return value;
            }
        }

        return "";
    }

    private String detail(MapType entry)
    {
        if (!entry.has("old") && !entry.has("new"))
        {
            return "";
        }

        return entry.getString("old", "-") + " \u2192 " + entry.getString("new", "-");
    }

    private void updateScroll()
    {
        this.scroll.scrollSize = this.lines.size() * LINE_H + 6;
        this.scroll.clamp();
    }

    @Override
    public void resize()
    {
        super.resize();

        int footer = this.isRenameBarVisible() ? FOOTER : 0;

        this.body.set(this.area.x, this.area.y, this.area.w, Math.max(0, this.area.h - footer));
        this.updateScroll();
    }

    @Override
    public void render(UIContext context)
    {
        this.scroll.drag(context.mouseX, context.mouseY);

        long now = System.currentTimeMillis();
        long version = CollabEditSyncQueue.editVersion();

        if (this.working && version != this.builtVersion && now - this.built > 1000L)
        {
            this.refresh();
        }

        context.batcher.clip(this.body, context);

        int font = context.batcher.getFont().getHeight();
        int top = this.body.y + 2 - (int) this.scroll.getScroll();

        for (Line line : this.lines)
        {
            int textY = top + (LINE_H - font) / 2;

            if (line.header)
            {
                CommitRowStyle.row(context.batcher, this.body.x, top, this.body.w, LINE_H, 0, true, false, false);
            }

            if (!line.label.isEmpty())
            {
                context.batcher.textShadow(line.label, this.body.x + 8, textY, line.header ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }

            this.renderValues(context, line, textY);
            top += LINE_H;
        }

        if (this.lines.isEmpty())
        {
            String empty = UIKeys.COLLAB_COMMITS_EMPTY.get();

            context.batcher.text(empty, this.body.mx() - context.batcher.getFont().getWidth(empty) / 2, this.body.my() - font / 2, Colors.GRAY);
        }

        context.batcher.unclip(context);
        this.scroll.renderScrollbar(context.batcher);

        if (this.isRenameBarVisible())
        {
            context.batcher.box(this.area.x, this.area.ey() - FOOTER, this.area.ex(), this.area.ey() - FOOTER + 1, BBSSettings.dividerColor());

            int outline = this.message.isFocused()
                ? (Colors.A100 | BBSSettings.primaryColor.get())
                : 0x38ffffff;

            context.batcher.box(this.message.area.x, this.message.area.y, this.message.area.ex(), this.message.area.ey(), 0x38000000);
            context.batcher.outline(this.message.area.x, this.message.area.y, this.message.area.ex(), this.message.area.ey(), outline);
        }

        super.render(context);
    }

    private void renderValues(UIContext context, Line line, int textY)
    {
        if (line.values.isEmpty())
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        int leftReserve = line.label.isEmpty() ? 12 : font.getWidth(line.label) + 18;
        int minX = this.body.x + leftReserve;
        int x = this.body.ex() - 10;

        for (int i = line.values.size() - 1; i >= 0; i--)
        {
            Segment segment = line.values.get(i);
            int available = x - minX;

            if (available <= 16)
            {
                break;
            }

            String text = font.limitToWidth(segment.text, available);
            int width = font.getWidth(text);

            x -= width;
            context.batcher.textShadow(text, x, textY, segment.color);
            x -= 5;
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.scroll.mouseClicked(context))
        {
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
            this.scroll.mouseScroll(context);

            return true;
        }

        return super.subMouseScrolled(context);
    }
}
