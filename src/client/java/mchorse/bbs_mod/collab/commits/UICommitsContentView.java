package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Reusable CML 3.0 commits, branching, and diff inspector view shared by
 * {@link UICommitsOverlayPanel} and the unified Collaborative Hub.
 */
public final class UICommitsContentView extends UIElement
{
    private static final int GAP = 6;
    private static final int SEARCH_H = 20;
    private static final int MIN_TOP_H = 150;
    private static final int MIN_INFO_H = 96;

    private final UIElement topPane;
    private final UIElement leftPane;
    private final UIElement filmsBox;
    private final UITextbox filmSearch;
    private final UIIcon compareAllButton;
    private final UIFilmFilterList films;
    private final UICommitActions actions;
    private final UICommitGraph graph;
    private final UICommitInfo info;
    private final UISplitter verticalSplitter;
    private final UISplitter horizontalSplitter;

    private int seen = -1;
    private boolean compareAll;
    private String activeFilmId = "";
    private boolean lastShowInfo;
    private int lastBodyW = -1;
    private int lastBodyH = -1;
    private int lastTopW = -1;
    private int lastTopH = -1;

    public UICommitsContentView(String initialFilmId)
    {
        super();

        this.graph = new UICommitGraph();
        this.actions = new UICommitActions(() -> this.graph);
        this.info = new UICommitInfo();

        this.filmSearch = new UITextbox(80, (t) -> this.rebuildFilmList());
        this.filmSearch.placeholder(UIKeys.GENERAL_SEARCH);

        this.compareAllButton = new UIIcon(Icons.GLOBE, (b) -> this.toggleCompareAll());
        this.compareAllButton.tooltip(UIKeys.COLLAB_COMMITS_COMPARE_ALL, Direction.BOTTOM);

        this.films = new UIFilmFilterList(this::onFilmClicked);
        this.films.graph = this.graph;

        this.graph.listener = (node) ->
        {
            if (node != null && !node.filmId.isEmpty())
            {
                this.activeFilmId = node.filmId;
            }

            this.info.show(this.graph.actionFilm(), node);
            this.actions.update();
            this.syncSplitters(true);
        };
        this.graph.context((menu) -> CommitUi.fillGraphContextMenu(menu, this.getContext(), this.graph, this.actions, true));

        this.filmsBox = new UIElement();
        this.filmSearch.relative(this.filmsBox).xy(4, 4).w(1F, -30).h(SEARCH_H);
        this.compareAllButton.relative(this.filmsBox).x(1F, -24).y(4).wh(SEARCH_H, SEARCH_H);
        this.films.relative(this.filmsBox).xy(0, SEARCH_H + 8).w(1F).h(1F, -(SEARCH_H + 8));
        this.filmsBox.add(this.filmSearch, this.compareAllButton, this.films);

        this.leftPane = new UIElement();
        this.filmsBox.relative(this.leftPane).x(0).y(0).w(1F).h(1F, -(UICommitActions.HEIGHT + GAP));
        this.actions.relative(this.leftPane).x(0).y(1F, -UICommitActions.HEIGHT).w(1F).h(UICommitActions.HEIGHT);
        this.leftPane.add(this.filmsBox, this.actions);

        this.topPane = new UIElement();
        this.verticalSplitter = new UISplitter(this.leftPane, this.graph, false, 0.27F)
            .minFirst(175)
            .minSecond(240)
            .thickness(GAP)
            .key("collab.commits.left", this.topPane);
        this.topPane.add(this.leftPane, this.verticalSplitter, this.graph);

        this.horizontalSplitter = new UISplitter(this.topPane, this.info, true, 0.68F)
            .minFirst(MIN_TOP_H)
            .minSecond(MIN_INFO_H)
            .thickness(GAP)
            .key("collab.commits.bottom", this);

        this.add(this.topPane, this.horizontalSplitter, this.info);

        String targetFilm = initialFilmId == null ? "" : initialFilmId;

        if (targetFilm.isEmpty())
        {
            targetFilm = this.detectOpenEditorFilm();
        }

        if (!targetFilm.isEmpty())
        {
            this.focusFilm(targetFilm);
        }

        this.updateCompareIcon();
        this.requestAll();
    }

    public void focusFilm(String filmId)
    {
        String id = filmId == null ? "" : filmId;

        this.compareAll = false;
        this.activeFilmId = id;
        this.graph.showOnly(id);
        this.info.show(this.graph.actionFilm(), null);
        this.actions.update();
        this.updateCompareIcon();
        this.syncSplitters(true);
    }

    public void requestAll()
    {
        if (UICollabChrome.isCollabConnected())
        {
            CollabCommitClientNetwork.sendCommitIndex();
        }
    }

    @Override
    public void resize()
    {
        super.resize();
        this.syncSplitters(true);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.seen != FilmCommitClient.version())
        {
            this.seen = FilmCommitClient.version();
            this.onIndexOrGraphUpdated();
        }

        this.syncSplitters(false);

        UICollabChrome.renderPane(context, this.filmsBox.area);
        UICollabChrome.renderPane(context, this.actions.area);
        UICollabChrome.renderPane(context, this.graph.area);

        if (this.info.isVisible())
        {
            UICollabChrome.renderPane(context, this.info.area);
        }

        this.renderSearchFrame(context);

        super.render(context);

        if (!UICollabChrome.isCollabConnected() && FilmCommitClient.index().isEmpty() && this.graph.area.w > 60)
        {
            FontRenderer font = context.batcher.getFont();
            String msg = font.limitToWidth(UIKeys.COLLAB_HUB_OFFLINE_COMMITS.get(), Math.max(80, this.graph.area.w - 24));
            int tw = font.getWidth(msg);

            context.batcher.textShadow(msg, this.graph.area.mx() - tw / 2, this.graph.area.my() - font.getHeight() / 2, Colors.LIGHTER_GRAY);
        }
    }

    private void renderSearchFrame(UIContext context)
    {
        if (this.filmSearch.area.w <= 0 || this.filmSearch.area.h <= 0)
        {
            return;
        }

        int outline = this.filmSearch.isFocused()
            ? (Colors.A100 | BBSSettings.primaryColor.get())
            : 0x38ffffff;

        context.batcher.box(this.filmSearch.area.x, this.filmSearch.area.y, this.filmSearch.area.ex(), this.filmSearch.area.ey(), 0x38000000);
        context.batcher.outline(this.filmSearch.area.x, this.filmSearch.area.y, this.filmSearch.area.ex(), this.filmSearch.area.ey(), outline);
    }

    private void onIndexOrGraphUpdated()
    {
        List<FilmCommitClient.IndexEntry> all = FilmCommitClient.index();

        if (!this.compareAll && (this.activeFilmId.isEmpty() || !this.containsFilm(all, this.activeFilmId)))
        {
            String open = this.detectOpenEditorFilm();

            if (!open.isEmpty() && this.containsFilm(all, open))
            {
                this.activeFilmId = open;
            }
            else if (!all.isEmpty())
            {
                this.activeFilmId = all.get(0).id;
            }

            if (!this.activeFilmId.isEmpty())
            {
                this.graph.showOnly(this.activeFilmId);
            }
        }
        else
        {
            this.graph.rebuild();
        }

        this.rebuildFilmList();
        this.info.film(this.graph.actionFilm());
        this.info.refresh();
        this.actions.update();
    }

    private void rebuildFilmList()
    {
        String query = this.filmSearch.getText();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<FilmCommitClient.IndexEntry> filtered = new ArrayList<>();

        for (FilmCommitClient.IndexEntry entry : FilmCommitClient.index())
        {
            if (needle.isEmpty() || entry.id.toLowerCase(Locale.ROOT).contains(needle))
            {
                filtered.add(entry);
            }
        }

        this.films.compareAll = this.compareAll;
        this.films.activeFilmId = this.activeFilmId;
        this.films.setList(filtered);
        this.films.update();
    }

    private void onFilmClicked(FilmCommitClient.IndexEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        if (this.compareAll)
        {
            this.graph.setShown(entry.id, !this.graph.isShown(entry.id));
            this.actions.update();
        }
        else
        {
            this.focusFilm(entry.id);
            this.rebuildFilmList();
        }
    }

    private void toggleCompareAll()
    {
        this.compareAll = !this.compareAll;

        if (this.compareAll)
        {
            this.graph.showOnly("");
        }
        else if (!this.activeFilmId.isEmpty())
        {
            this.graph.showOnly(this.activeFilmId);
        }

        this.updateCompareIcon();
        this.rebuildFilmList();
        this.info.show(this.graph.actionFilm(), null);
        this.actions.update();
        this.syncSplitters(true);
    }

    private void updateCompareIcon()
    {
        int color = this.compareAll ? (Colors.A100 | BBSSettings.primaryColor.get()) : Colors.LIGHTER_GRAY;

        this.compareAllButton.iconColor(color);
    }

    private boolean containsFilm(List<FilmCommitClient.IndexEntry> entries, String id)
    {
        for (FilmCommitClient.IndexEntry entry : entries)
        {
            if (id.equals(entry.id))
            {
                return true;
            }
        }

        return false;
    }

    private String detectOpenEditorFilm()
    {
        UIFilmPanel panel = CommitUi.filmPanel();
        Film film = panel == null ? null : panel.getData();

        return film == null || film.getId() == null ? "" : film.getId();
    }

    private void syncSplitters(boolean force)
    {
        int bw = this.area.w;
        int bh = this.area.h;

        if (bw <= 0 || bh <= 0)
        {
            return;
        }

        boolean showInfo = this.info.hasContent() && bh >= MIN_TOP_H + MIN_INFO_H + GAP;
        boolean bodyChanged = force || bw != this.lastBodyW || bh != this.lastBodyH || showInfo != this.lastShowInfo;

        if (bodyChanged)
        {
            this.lastBodyW = bw;
            this.lastBodyH = bh;
            this.lastShowInfo = showInfo;
            this.info.setVisible(showInfo);
            this.horizontalSplitter.setVisible(showInfo);

            if (showInfo)
            {
                this.horizontalSplitter.layout(0, 0, bw, bh);
                this.topPane.resize();
                this.horizontalSplitter.resize();
                this.info.resize();
            }
            else
            {
                this.topPane.relative(this).xy(0, 0).wh(bw, bh);
                this.topPane.resize();
            }
        }

        int tw = this.topPane.area.w;
        int th = this.topPane.area.h;

        if (tw > 0 && th > 0 && (bodyChanged || tw != this.lastTopW || th != this.lastTopH))
        {
            this.lastTopW = tw;
            this.lastTopH = th;
            this.verticalSplitter.layout(0, 0, tw, th);
            this.leftPane.resize();
            this.verticalSplitter.resize();
            this.graph.resize();
        }
    }

    public static class UIFilmFilterList extends UIList<FilmCommitClient.IndexEntry>
    {
        public UICommitGraph graph;
        public boolean compareAll;
        public String activeFilmId = "";

        private final Consumer<FilmCommitClient.IndexEntry> onRowClick;

        public UIFilmFilterList(Consumer<FilmCommitClient.IndexEntry> onRowClick)
        {
            super(null);

            this.onRowClick = onRowClick;
            this.scroll.scrollItemSize = 24;
            this.scroll.scrollSpeed = 36;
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
            FontRenderer font = context.batcher.getFont();
            int s = this.scroll.scrollItemSize;
            int accent = Colors.A100 | BBSSettings.primaryColor.get();
            boolean isActive = this.compareAll ? this.isShown(entry) : entry.id.equals(this.activeFilmId);

            if (isActive && !this.compareAll)
            {
                context.batcher.box(x, y, x + this.area.w, y + s, Colors.setA(accent, 0.24F));
                context.batcher.box(x, y, x + 3, y + s, accent);
            }
            else if (hover)
            {
                context.batcher.box(x, y, x + this.area.w, y + s, 0x20ffffff);
            }

            int textX = x + 8;

            if (this.compareAll)
            {
                int boxY = y + (s - 10) / 2;

                context.batcher.box(x + 6, boxY, x + 16, boxY + 10, isActive ? accent : Colors.A25);
                context.batcher.outline(x + 6, boxY, x + 16, boxY + 10, isActive ? accent : Colors.A50);
                textX = x + 22;
            }

            String count = String.valueOf(entry.count);
            int countW = font.getWidth(count) + 8;
            int countX = x + this.area.w - countW - 6;
            int textY = y + (s - font.getHeight()) / 2;
            int maxNameW = Math.max(20, countX - textX - 6);
            String label = font.limitToWidth(this.name(entry), maxNameW);

            context.batcher.textShadow(label, textX, textY, isActive ? Colors.WHITE : Colors.LIGHTER_GRAY);

            /* Commit count pill */
            context.batcher.box(countX, y + 5, countX + countW, y + s - 5, 0x38000000);
            context.batcher.textShadow(count, countX + 4, textY, Colors.LIGHTEST_GRAY);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (context.mouseButton == 0 && this.area.isInside(context) && !this.scroll.mouseClicked(context))
            {
                int index = this.getHoveredIndex(context);

                if (index >= 0 && index < this.getList().size())
                {
                    FilmCommitClient.IndexEntry entry = this.getList().get(index);

                    if (this.onRowClick != null)
                    {
                        this.onRowClick.accept(entry);
                    }

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }
    }
}
