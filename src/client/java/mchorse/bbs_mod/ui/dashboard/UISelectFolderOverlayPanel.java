package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.list.UIAssetTile;
import mchorse.bbs_mod.ui.dashboard.list.UIDataPathList;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Where in a repository something is about to be put.
 *
 * <p>The asset manager pared down to the one question being asked: no sources to pick
 * between, and nothing to do to what is listed beyond walking into it or making
 * somewhere new. Only folders are listed, since a file is not an answer. Both ways of
 * looking at them are here, because which one reads better is a habit rather than a
 * property of the window.</p>
 */
public class UISelectFolderOverlayPanel extends UIWindowOverlayPanel
{
    public static final int W = 350;
    public static final int H = 260;

    private static final int PADDING = 10;
    private static final int ROW_H = 20;
    private static final int GAP = 4;
    private static final int BUTTON_W = 110;
    private static final int TILE_GAP = 6;
    /** No preview to show, so a folder tile is its icon and its name and no more. */
    private static final int TILE_H = 68;
    private static final int TILE_COLUMNS = 3;

    private final ContentType type;
    private final Consumer<DataPath> callback;

    private final UIElement listWrap;
    private final UIIcon back;
    private final UIIcon viewMode;
    private final UIScrollView mosaic;
    private final UIDataPathList names;
    private final ScrollFade fade = new ScrollFade();

    private boolean list;

    public UISelectFolderOverlayPanel(ContentType type, DataPath current, Consumer<DataPath> callback)
    {
        super(UIKeys.SELECT_FOLDER_TITLE);

        this.type = type;
        this.callback = callback;

        this.back = new UIIcon(Icons.ARROW_LEFT, (b) -> this.goUp());
        this.back.wh(ROW_H, ROW_H).relative(this.content).xy(PADDING, PADDING);
        this.back.tooltip(UIKeys.OPEN_UP, Direction.BOTTOM);

        this.viewMode = new UIIcon(Icons.LIST, (b) -> this.setList(!this.list));
        this.viewMode.wh(ROW_H, ROW_H).relative(this.content).x(1F, -PADDING).y(PADDING).anchor(1F, 0F);
        this.viewMode.tooltip(UIKeys.SELECTION_VIEW_MODE, Direction.BOTTOM);

        UIIcon addFolder = new UIIcon(Icons.FOLDER, (b) -> this.addFolder());

        /* Measured from the pane rather than from the button beside it: children are
         * laid out in the order they were added, in one pass */
        addFolder.wh(ROW_H, ROW_H).relative(this.content)
            .x(1F, -(PADDING + ROW_H + GAP)).y(PADDING).anchor(1F, 0F);
        addFolder.tooltip(UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE, Direction.BOTTOM);

        this.listWrap = new UIElement();
        this.listWrap.relative(this.content)
            .xy(PADDING, PADDING * 2 + ROW_H)
            .w(1F, -PADDING * 2)
            .h(1F, -(PADDING * 4 + ROW_H * 2));

        this.names = new UIDataPathList((paths) -> this.refreshMosaic());
        this.names.openOnSingleClick(false);
        this.names.setFileIcon(Icons.FOLDER);
        /* Inside the pane's frame rather than over it */
        this.names.relative(this.listWrap).xy(1, 1).w(1F, -2).h(1F, -2);

        this.mosaic = new UIScrollView(ScrollDirection.VERTICAL);
        this.mosaic.full(this.listWrap);
        this.mosaic.scroll.scrollSpeed = TILE_H;
        this.mosaic.grid(TILE_GAP).scroll().resizes(false)
            .items(TILE_COLUMNS).padding(TILE_GAP).height(TILE_H);

        this.listWrap.add(new UIRenderable(this::renderListBackground), this.names, this.mosaic,
            new UIRenderable(this::renderFade));

        UIButton confirm = new UIButton(UIKeys.GENERAL_CONFIRM, (b) -> this.confirm());
        UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close());

        confirm.relative(this.content).x(0.5F, -GAP / 2).y(1F, -PADDING).w(BUTTON_W).anchor(1F, 1F);
        cancel.relative(this.content).x(0.5F, GAP / 2).y(1F, -PADDING).w(BUTTON_W).anchor(0F, 1F);

        this.content.add(new UIRenderable(this::renderCrumb), this.back, addFolder, this.viewMode,
            this.listWrap, confirm, cancel);

        this.setList(false);
        this.refresh(current == null ? DataPath.EMPTY : current);
    }

    /* Listing */

    private void refresh(DataPath folder)
    {
        DataPath into = folder.copy();

        UIDataUtils.requestNames(this.type, (names) ->
        {
            this.names.fill(foldersOf(names));
            this.names.goTo(into);
            this.refreshMosaic();
        });
    }

    /**
     * Every folder the keys imply, whether or not anything is filed in it.
     *
     * <p>A repository hands back the ids of what it holds, with a trailing slash on any
     * folder that holds none of them. A folder that does hold something is only ever
     * implied by the path of what is inside, so the ancestors of every id are walked
     * out here rather than being left for the listing to infer one level at a time.</p>
     */
    private static Collection<String> foldersOf(Collection<String> names)
    {
        Set<String> folders = new HashSet<>();

        for (String name : names)
        {
            String path = name.endsWith("/") ? name.substring(0, name.length() - 1) : parentOf(name);

            while (!path.isEmpty())
            {
                folders.add(path + "/");
                path = parentOf(path);
            }
        }

        return folders;
    }

    private static String parentOf(String path)
    {
        int slash = path.lastIndexOf('/');

        return slash < 0 ? "" : path.substring(0, slash);
    }

    private void refreshMosaic()
    {
        this.mosaic.removeAll();

        for (DataPath path : this.names.getVisibleList())
        {
            this.mosaic.add(new UIAssetTile(path, Icons.FOLDER, TILE_H,
                (p) -> this.names.getCurrent().contains(p), this.names::setCurrent, this::open));
        }

        this.mosaic.resize();
    }

    private void setList(boolean list)
    {
        this.list = list;

        this.names.setVisible(list);
        this.mosaic.setVisible(!list);
        this.viewMode.both(list ? Icons.GALLERY : Icons.LIST);

        if (!list)
        {
            this.refreshMosaic();
        }

        this.resize();
    }

    /* Actions */

    /** Walking into a folder, from a tile that was opened rather than merely picked. */
    private void open(DataPath path)
    {
        if (path == null || !path.folder)
        {
            return;
        }

        this.names.setCurrent(path);
        this.names.activateSelection();
        this.refreshMosaic();
    }

    private void goUp()
    {
        for (DataPath path : this.names.getList())
        {
            if (path.folder && "..".equals(path.getLast()))
            {
                this.open(path);

                return;
            }
        }
    }

    private void addFolder()
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.PANELS_MODALS_ADD_FOLDER_TITLE,
            UIKeys.PANELS_MODALS_ADD_FOLDER,
            (str) -> this.addFolder(str)
        );

        panel.text.filename();

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void addFolder(String name)
    {
        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        DataPath folder = this.names.getPath().copy();
        DataPath created = folder.getChild(name);

        created.folder = true;

        this.type.getRepository().addFolder(created.toString(), (added) ->
        {
            if (added)
            {
                /* Straight into it: it was made to put something in */
                this.refresh(created);
            }
        });
    }

    /** The folder picked out of the listing, or failing that the one being browsed. */
    private DataPath getFolder()
    {
        DataPath selected = this.names.getCurrentFirst();

        if (selected != null && selected.folder && !"..".equals(selected.getLast()))
        {
            return selected.copy();
        }

        return this.names.getPath().copy();
    }

    @Override
    public void confirm()
    {
        if (this.callback != null)
        {
            this.callback.accept(this.getFolder());
        }

        this.close();
    }

    /* Rendering */

    private void renderCrumb(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        DataPath path = this.names.getPath();
        String label = path.strings.isEmpty() ? UIKeys.ADD_ROOT.get() : "/" + path.toString();
        int x = this.back.area.ex() + GAP;
        int width = this.content.area.ex() - PADDING - ROW_H * 2 - GAP * 2 - x;

        this.back.setEnabled(!path.strings.isEmpty());

        context.batcher.text(font.limitToWidth(label, width), x,
            this.back.area.my() - font.getHeight() / 2, Colors.setA(Colors.WHITE, 0.6F));
    }

    private void renderListBackground(UIContext context)
    {
        Area a = this.listWrap.area;

        this.renderPane(context, a.x, a.y, a.ex(), a.ey());
    }

    private void renderFade(UIContext context)
    {
        if (this.list)
        {
            this.fade.render(context, this.names.area, this.names.scroll);
        }
        else
        {
            this.fade.render(context, this.mosaic.area, this.mosaic.scroll);
        }
    }
}
