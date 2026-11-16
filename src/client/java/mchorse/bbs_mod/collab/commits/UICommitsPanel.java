package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Multi-film commit history dashboard panel: left column lists films with commits and
 * branch/commit actions, right pane renders the timeline DAG, and the bottom pane displays
 * commit diffs or uncommitted working changes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICommitsPanel extends UIDashboardPanel
{
    public static final int BAR_HEIGHT = 20;
    private static final int ACTIONS_H = 114;

    private final UIElement body;
    private final UIElement topPane;
    private final UIElement leftPane;
    private final UIFilmFilterList films;
    private final UICommitActions actions;
    private final UICommitGraph graph;
    private final UICommitInfo info;
    private final UIIcon refresh;
    private final UISplitter verticalSplitter;
    private final UISplitter horizontalSplitter;

    private int seen = -1;
    private boolean requested;

    public UICommitsPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.graph = new UICommitGraph();
        this.actions = new UICommitActions(() -> this.graph);
        this.films = new UIFilmFilterList((list) ->
        {
            this.graph.rebuild();
            this.actions.update();
        });
        this.info = new UICommitInfo();
        this.refresh = new UIIcon(Icons.REFRESH, (b) -> this.requestAll());

        this.films.graph = this.graph;
        this.graph.listener = (node) ->
        {
            this.info.show(this.graph.actionFilm(), node);
            this.actions.update();
        };
        this.graph.context((menu) -> CommitUi.fillGraphContextMenu(menu, this.getContext(), this.graph, this.actions, true));

        this.leftPane = new UIElement();
        this.films.relative(this.leftPane).x(0).y(0).w(1F).h(1F, -ACTIONS_H);
        this.actions.relative(this.leftPane).x(0).y(1F, -ACTIONS_H).w(1F).h(ACTIONS_H);
        this.leftPane.add(this.films, this.actions);

        this.topPane = new UIElement();
        this.verticalSplitter = new UISplitter(this.leftPane, this.graph, false, 0.24F)
            .minFirst(130)
            .minSecond(200)
            .thickness(4)
            .key("collab.commits.left", this.topPane);
        this.topPane.add(this.leftPane, this.verticalSplitter, this.graph);

        this.body = new UIElement();
        this.body.relative(this).x(0).y(BAR_HEIGHT).w(1F).h(1F, -BAR_HEIGHT);
        this.horizontalSplitter = new UISplitter(this.topPane, this.info, true, 0.68F)
            .minFirst(140)
            .minSecond(90)
            .thickness(4)
            .key("collab.commits.bottom", this.body);
        this.body.add(this.topPane, this.horizontalSplitter, this.info);

        this.refresh.relative(this).x(2).y(2).wh(16, 16);
        this.add(this.refresh, this.body);
    }

    @Override
    public boolean needsBackground()
    {
        return true;
    }

    public void focusFilm(String filmId)
    {
        this.graph.showOnly(filmId);
        this.info.film(this.graph.actionFilm());
        this.actions.update();
    }

    public void requestAll()
    {
        CollabCommitClientNetwork.sendCommitIndex();
    }

    @Override
    public void resize()
    {
        super.resize();
        this.layoutSplitters();
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.requested)
        {
            this.requested = true;
            this.requestAll();
        }

        if (this.seen != FilmCommitClient.version())
        {
            this.seen = FilmCommitClient.version();
            this.films.setList(new ArrayList<>(FilmCommitClient.index()));
            this.films.update();
            this.graph.rebuild();
            this.info.film(this.graph.actionFilm());
            this.info.refresh();
            this.actions.update();
        }

        int chrome = Colors.A50 | (BBSSettings.chromeSurface() & 0xFFFFFF);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + BAR_HEIGHT, chrome);
        context.batcher.text(UIKeys.COLLAB_COMMITS_TITLE.get(), this.area.x + 22, this.area.y + 6, Colors.LIGHTER_GRAY);
        context.batcher.box(this.area.x, this.area.y + BAR_HEIGHT - 1, this.area.ex(), this.area.y + BAR_HEIGHT, BBSSettings.dividerColor());

        super.render(context);
    }

    private void layoutSplitters()
    {
        int bw = this.body.area.w;
        int bh = this.body.area.h;

        if (bw > 0 && bh > 0)
        {
            this.horizontalSplitter.layout(0, 0, bw, bh);
            this.topPane.resize();
            this.horizontalSplitter.resize();
            this.info.resize();
        }

        int tw = this.topPane.area.w;
        int th = this.topPane.area.h;

        if (tw > 0 && th > 0)
        {
            this.verticalSplitter.layout(0, 0, tw, th);
            this.leftPane.resize();
            this.verticalSplitter.resize();
            this.graph.resize();
        }
    }

    public static class UIFilmFilterList extends UIList<FilmCommitClient.IndexEntry>
    {
        public UICommitGraph graph;

        public UIFilmFilterList(Consumer<List<FilmCommitClient.IndexEntry>> callback)
        {
            super(callback);
            this.scroll.scrollItemSize = 18;
        }

        public boolean isShown(FilmCommitClient.IndexEntry entry)
        {
            return this.graph == null || this.graph.isShown(entry.id);
        }

        private String name(FilmCommitClient.IndexEntry entry)
        {
            int slash = entry.id.lastIndexOf('/');

            return slash < 0 ? entry.id : entry.id.substring(slash + 1);
        }

        @Override
        protected String elementToString(UIContext context, int i, FilmCommitClient.IndexEntry entry)
        {
            return this.name(entry);
        }

        @Override
        public void renderElementPart(UIContext context, FilmCommitClient.IndexEntry entry, int i, int x, int y, boolean hover, boolean selected)
        {
            int s = this.scroll.scrollItemSize;
            int boxY = y + (s - 9) / 2;
            boolean shown = this.isShown(entry);

            context.batcher.box(x + 4, boxY, x + 13, boxY + 9, shown ? BBSSettings.primaryColor() : Colors.A25);

            int textY = y + (s - context.batcher.getFont().getHeight()) / 2;
            String count = String.valueOf(entry.count);
            int countX = x + this.area.w - 8 - context.batcher.getFont().getWidth(count);

            context.batcher.text(this.name(entry), x + 18, textY, shown ? Colors.WHITE : Colors.GRAY);
            context.batcher.text(count, countX, textY, Colors.GRAY);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context))
            {
                int index = this.getHoveredIndex(context);

                if (index >= 0 && index < this.getList().size())
                {
                    FilmCommitClient.IndexEntry entry = this.getList().get(index);

                    if (this.graph != null)
                    {
                        this.graph.setShown(entry.id, !this.isShown(entry));
                    }

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }
    }
}
