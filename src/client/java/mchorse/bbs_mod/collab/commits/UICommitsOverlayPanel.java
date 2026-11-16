package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Dedicated CML 3.0 window overlay for multi-film commit history, branching,
 * diff inspection, and working tree management.
 */
public final class UICommitsOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int GAP = 6;
    private static final int MIN_TOP_H = 150;
    private static final int MIN_INFO_H = 100;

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
    private boolean lastShowInfo;

    public UICommitsOverlayPanel()
    {
        this("");
    }

    public UICommitsOverlayPanel(String initialFilmId)
    {
        super(UIKeys.COLLAB_COMMITS_TITLE);

        this.resizable(560, 340);

        this.refresh = new UIIcon(Icons.REFRESH, (b) -> this.requestAll());
        this.refresh.tooltip(UIKeys.COLLAB_BEHAVIORS_REFRESH, Direction.BOTTOM);
        this.icons.addBefore(this.close, this.refresh);
        this.icons.resize();

        this.graph = new UICommitGraph();
        this.actions = new UICommitActions(() -> this.graph);
        this.films = new UIFilmFilterList((list) ->
        {
            this.graph.rebuild();
            this.actions.update();
        });
        this.info = new UICommitInfo();

        this.films.graph = this.graph;
        this.graph.listener = (node) ->
        {
            this.info.show(this.graph.actionFilm(), node);
            this.actions.update();
            this.layoutSplitters();
        };
        this.graph.context((menu) -> CommitUi.fillGraphContextMenu(menu, this.getContext(), this.graph, this.actions, true));

        this.leftPane = new UIElement();
        this.films.relative(this.leftPane).x(0).y(0).w(1F).h(1F, -(UICommitActions.HEIGHT + GAP));
        this.actions.relative(this.leftPane).x(0).y(1F, -UICommitActions.HEIGHT).w(1F).h(UICommitActions.HEIGHT);
        this.leftPane.add(this.films, this.actions);

        this.topPane = new UIElement();
        this.verticalSplitter = new UISplitter(this.leftPane, this.graph, false, 0.25F)
            .minFirst(155)
            .minSecond(220)
            .thickness(GAP)
            .key("collab.commits.left", this.topPane);
        this.topPane.add(this.leftPane, this.verticalSplitter, this.graph);

        this.body = new UIElement();
        this.body.relative(this.content).x(PADDING).y(PADDING).w(1F, -PADDING * 2).h(1F, -PADDING * 2);
        this.horizontalSplitter = new UISplitter(this.topPane, this.info, true, 0.68F)
            .minFirst(MIN_TOP_H)
            .minSecond(MIN_INFO_H)
            .thickness(GAP)
            .key("collab.commits.bottom", this.body);
        this.body.add(this.topPane, this.horizontalSplitter, this.info);

        this.content.add(this.body);

        if (initialFilmId != null && !initialFilmId.isEmpty())
        {
            this.focusFilm(initialFilmId);
        }

        this.requestAll();
    }

    public void focusFilm(String filmId)
    {
        this.graph.showOnly(filmId);
        this.info.film(this.graph.actionFilm());
        this.actions.update();
        this.layoutSplitters();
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
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        this.renderPaneArea(context, this.films.area);
        this.renderPaneArea(context, this.actions.area);
        this.renderPaneArea(context, this.graph.area);

        if (this.info.isVisible())
        {
            this.renderPaneArea(context, this.info.area);
        }
    }

    @Override
    public void render(UIContext context)
    {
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

        this.layoutSplitters();
        super.render(context);
    }

    private void renderPaneArea(UIContext context, Area area)
    {
        if (area.w > 0 && area.h > 0)
        {
            this.renderPane(context, area.x, area.y, area.ex(), area.ey());
        }
    }

    private void layoutSplitters()
    {
        int bw = this.body.area.w;
        int bh = this.body.area.h;

        if (bw <= 0 || bh <= 0)
        {
            return;
        }

        boolean showInfo = this.info.hasContent() && bh >= MIN_TOP_H + MIN_INFO_H + GAP;

        if (showInfo != this.lastShowInfo)
        {
            this.lastShowInfo = showInfo;
            this.info.setVisible(showInfo);
            this.horizontalSplitter.setVisible(showInfo);
        }

        if (showInfo)
        {
            this.horizontalSplitter.layout(0, 0, bw, bh);
            this.topPane.resize();
            this.horizontalSplitter.resize();
            this.info.resize();
        }
        else
        {
            this.topPane.relative(this.body).xy(0, 0).wh(bw, bh);
            this.topPane.resize();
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

            context.batcher.box(x + 6, boxY, x + 15, boxY + 9, shown ? BBSSettings.primaryColor() : Colors.A25);

            int textY = y + (s - context.batcher.getFont().getHeight()) / 2;
            String count = String.valueOf(entry.count);
            int countX = x + this.area.w - 8 - context.batcher.getFont().getWidth(count);

            context.batcher.text(this.name(entry), x + 20, textY, shown ? Colors.WHITE : Colors.GRAY);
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
