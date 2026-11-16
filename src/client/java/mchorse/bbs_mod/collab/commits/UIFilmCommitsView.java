package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;

import java.util.function.Supplier;

/**
 * Single-film commits view hosted in the film editor dock: renders the commit graph,
 * selected commit diff or working tree changes, and quick commit/branch/revert actions.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UIFilmCommitsView extends UIElement
{
    public static final String ID = "commits";
    public static final String LEGACY_ID = "bbs_together_commits";

    private static final int MIN_GRAPH_H = 80;
    private static final int MIN_INFO_H = 60;

    private final Supplier<String> filmId;
    private final UIElement topPane;
    private final UICommitGraph graph;
    private final UICommitInfo info;
    private final UICommitActions actions;
    private final UISplitter splitter;

    private String shown = "";
    private int seen = -1;

    public UIFilmCommitsView(Supplier<String> filmId)
    {
        this.filmId = filmId;
        this.topPane = new UIElement();
        this.graph = new UICommitGraph();
        this.info = new UICommitInfo(false);
        this.actions = new UICommitActions(() -> this.graph);

        this.splitter = new UISplitter(this.graph, this.info, true, 0.62F)
            .minFirst(MIN_GRAPH_H)
            .minSecond(MIN_INFO_H)
            .thickness(4)
            .key("collab.commits.dock", this.topPane);
        this.topPane.add(this.graph, this.splitter, this.info);

        this.graph.listener = (node) ->
        {
            this.info.show(this.filmId.get(), node);
            this.actions.update();
            this.layoutPanes();
        };
        this.graph.context((menu) -> CommitUi.fillGraphContextMenu(menu, this.getContext(), this.graph, this.actions, true));

        this.add(this.topPane, this.actions);
    }

    @Override
    public void resize()
    {
        super.resize();
        this.layoutPanes();
    }

    @Override
    public void render(UIContext context)
    {
        String id = this.filmId.get();

        if (id == null)
        {
            id = "";
        }

        int version = FilmCommitClient.version();

        if (!id.equals(this.shown))
        {
            this.shown = id;
            this.graph.showOnly(id);
            this.info.show(id, this.graph.selected());
            this.actions.update();
            this.layoutPanes();
            this.seen = version;
        }
        else if (version != this.seen)
        {
            this.seen = version;
            this.graph.rebuild();
            this.info.film(id);
            this.info.refresh();
            this.actions.update();
        }

        super.render(context);
    }

    private void layoutPanes()
    {
        int w = this.area.w;
        int h = this.area.h;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        int actionsH = h >= UICommitActions.HEIGHT * 2 ? UICommitActions.HEIGHT : 0;
        int topH = Math.max(0, h - actionsH);
        boolean showInfo = this.info.hasContent() && topH >= MIN_GRAPH_H + MIN_INFO_H + 4;

        this.topPane.relative(this).xy(0, 0).wh(w, topH);
        this.actions.relative(this).xy(0, topH).wh(w, actionsH);
        this.actions.setVisible(actionsH > 0);
        this.info.setVisible(showInfo);
        this.splitter.setVisible(showInfo);

        this.topPane.resize();

        if (showInfo)
        {
            this.splitter.layout(0, 0, w, topH);
            this.graph.resize();
            this.splitter.resize();
            this.info.resize();
        }
        else
        {
            this.graph.relative(this.topPane).xy(0, 0).wh(w, topH);
            this.graph.resize();
        }

        this.actions.resize();
    }
}
