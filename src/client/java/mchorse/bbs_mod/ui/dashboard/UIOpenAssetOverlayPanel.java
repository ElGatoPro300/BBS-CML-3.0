package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetActions;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetAssetCatalog;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetAssetsSource;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetBandedPathList;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetChrome;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetDragController;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetLayout;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetListingView;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetRepositorySource;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetSource;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetSourceHost;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetSourceRow;
import mchorse.bbs_mod.ui.dashboard.panels.UISelectionScreen;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;

import java.io.File;
import java.util.List;

/**
 * Open-asset overlay orchestrator: wires sources, listing, chrome, drag and actions.
 */
public class UIOpenAssetOverlayPanel extends UIOverlayPanel
    implements OpenAssetSourceHost, OpenAssetDragController.Host, OpenAssetListingView.Host, OpenAssetActions.Host
{
    private final UIDashboard dashboard;
    private final UIElement sidebar;
    private final UIElement main;
    private final UIIcon back;
    private final UIIcon add;

    private final OpenAssetChrome chrome = new OpenAssetChrome();
    private final OpenAssetDragController drag;
    private final OpenAssetListingView listing;
    private final OpenAssetActions actions;

    private OpenAssetSource source;

    public UIOpenAssetOverlayPanel(UIDashboard dashboard)
    {
        super(UIKeys.OPEN_TITLE);

        this.dashboard = dashboard;
        this.drag = new OpenAssetDragController(this);
        this.listing = new OpenAssetListingView(this, this.chrome, this.drag);
        this.actions = new OpenAssetActions(this);

        this.icons.resetFlex().relative(this).x(1F).y(0).h(OpenAssetLayout.TITLE_H).anchor(1F, 0F).row(0).resize();
        this.content.resetFlex().relative(this).xy(0, OpenAssetLayout.TITLE_H).w(1F).h(1F, -OpenAssetLayout.TITLE_H);
        this.title.resetFlex().relative(this).xy(0, 0).w(1F).h(OpenAssetLayout.TITLE_H);
        this.title.labelAnchor(0.5F, 0.5F);

        this.sidebar = new UIElement();
        this.sidebar.relative(this.content).xy(0, 0).w(OpenAssetLayout.SIDEBAR_W).h(1F);

        this.main = new UIElement()
        {
            @Override
            protected void afterResizeApplied()
            {
                super.afterResizeApplied();
                UIOpenAssetOverlayPanel.this.listing.fitSearch(this);
            }
        };
        this.main.relative(this.content).x(OpenAssetLayout.SIDEBAR_W).w(1F, -OpenAssetLayout.SIDEBAR_W).h(1F);

        this.back = new UIIcon(Icons.ARROW_LEFT, (b) -> this.listing.goUp());
        this.back.wh(OpenAssetLayout.ROW_H, OpenAssetLayout.ROW_H)
            .relative(this.main).xy(OpenAssetLayout.PADDING, OpenAssetLayout.PADDING);
        this.back.tooltip(UIKeys.OPEN_UP, Direction.BOTTOM);

        this.add = new UIIcon(Icons.ADD, (b) -> this.actions.create());
        /* Every control on this row is measured from the pane rather than from the one
         * beside it. Children are laid out in the order they were added and in a single
         * pass, so anything sizing itself against a sibling reads that sibling's area
         * from the previous frame */
        this.add.wh(OpenAssetLayout.ROW_H, OpenAssetLayout.ROW_H).relative(this.main)
            .x(1F, -(OpenAssetLayout.PADDING + OpenAssetLayout.ROW_H + OpenAssetLayout.GAP))
            .y(OpenAssetLayout.PADDING).anchor(1F, 0F);
        this.add.tooltip(UIKeys.GENERAL_ADD, Direction.BOTTOM);

        UIIcon searchButton = new UIIcon(Icons.SEARCH, (b) -> this.listing.focusSearch(this.getContext()));
        UIIcon folder = new UIIcon(Icons.FOLDER, (b) -> this.openFolder());

        folder.wh(OpenAssetLayout.ROW_H, OpenAssetLayout.ROW_H).relative(this.sidebar)
            .x(0.5F).y(1F, -OpenAssetLayout.PADDING).anchor(0.5F, 1F);
        folder.tooltip(UIKeys.PANELS_CONTEXT_OPEN, Direction.TOP);

        this.listing.mount(this.main, searchButton);
        this.main.add(this.back, this.add);

        UIElement sources = new UIScrollView();
        OpenAssetSource films = new OpenAssetRepositorySource(this, ContentType.FILMS, Icons.FILM);

        sources.relative(this.sidebar).xy(0, OpenAssetLayout.PADDING).w(1F, -1).h(1F, -OpenAssetLayout.PADDING * 3 - OpenAssetLayout.ROW_H)
            .column(0).scroll().vertical().stretch().height(OpenAssetLayout.SOURCE_H);
        sources.add(new OpenAssetSourceRow(this, Icons.FILM, UIKeys.FILM_TITLE, films));
        sources.add(new OpenAssetSourceRow(this, Icons.BLOCK, UIKeys.SELECTION_MODEL_EDITOR,
            new OpenAssetAssetsSource("models", Icons.BLOCK, OpenAssetAssetCatalog::listModels, this::openModel)));
        sources.add(new OpenAssetSourceRow(this, Icons.PARTICLE, UIKeys.PANELS_PARTICLES,
            new OpenAssetRepositorySource(this, ContentType.PARTICLES, Icons.PARTICLE)));
        sources.add(new OpenAssetSourceRow(this, Icons.SOUND, UIKeys.OPEN_AUDIOS,
            new OpenAssetAssetsSource("audio", Icons.SOUND, OpenAssetAssetCatalog::listAudios, this::openAudio)));

        this.sidebar.add(sources, folder);
        this.content.add(new UIRenderable((ctx) -> this.chrome.renderPanes(ctx, this.sidebar, this.main,
            this.back, this.listing.names(), this.listing.search())), this.sidebar, this.main);
        this.add(new UIRenderable((ctx) -> this.chrome.renderFrame(ctx, this.area)));

        this.resizable(OpenAssetLayout.SIDEBAR_W + 330, 220);
        this.markContainer();

        this.setSource(films);
    }

    @Override
    public void setSource(OpenAssetSource source)
    {
        this.source = source;
        this.add.setEnabled(source.getCreator() != null);
        this.listing.refresh(null, null);
    }

    private void openModel(String path)
    {
        UIUtils.openFolder(new File(BBSMod.getAssetsFolder(), "models/" + path));
        this.close();
    }

    private void openAudio(String path)
    {
        UIAudioEditorPanel panel = this.dashboard.getPanel(UIAudioEditorPanel.class);

        if (panel != null)
        {
            this.dashboard.setPanel(panel);
            panel.openAudio(Link.assets("audio/" + path));
        }

        this.close();
    }

    private void openFolder()
    {
        File folder = this.source.getFolder();

        if (folder != null)
        {
            UIUtils.openFolder(folder);
        }
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        this.chrome.renderBackground(context, this.area, this.close.area);
    }

    @Override
    public Icon iconFor(DataPath path)
    {
        return path.folder ? Icons.FOLDER : this.source.getFileIcon();
    }

    @Override
    public void resizeScreen()
    {
        this.resize();
    }

    @Override
    public void addFolder()
    {
        this.actions.addFolder();
    }

    @Override
    public void renameSelected()
    {
        this.actions.renameSelected();
    }

    @Override
    public void dupeSelected()
    {
        this.actions.dupeSelected();
    }

    @Override
    public void removeSelected()
    {
        this.actions.removeSelected();
    }

    @Override
    public void refresh(DataPath folder, DataPath select)
    {
        this.listing.refresh(folder, select);
    }

    @Override
    public void refreshHere()
    {
        this.listing.refreshHere();
    }

    @Override
    public List<DataPath> getSelected()
    {
        return this.listing.getSelected();
    }

    @Override
    public OpenAssetBandedPathList names()
    {
        return this.listing.names();
    }

    @Override
    public UIScrollView mosaic()
    {
        return this.listing.mosaic();
    }

    @Override
    public boolean isListMode()
    {
        return this.listing.isListMode();
    }

    @Override
    public OpenAssetSource source()
    {
        return this.source;
    }

    @Override
    public OpenAssetSource currentSource()
    {
        return this.source;
    }

    @Override
    public UIDashboard dashboard()
    {
        return this.dashboard;
    }

    @Override
    public void closeOverlay()
    {
        this.close();
    }

    @Override
    public DataPath currentFolder()
    {
        return this.listing.names().getPath().copy();
    }

    @Override
    public UISelectionScreen<?> home()
    {
        UIFilmPanel film = this.dashboard.getPanel(UIFilmPanel.class);

        return film == null ? null : film.selectionPanel;
    }
}
