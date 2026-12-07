package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIVideoList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.video.VideoCatalog;
import mchorse.bbs_mod.video.VideoCatalog.Entry;
import mchorse.bbs_mod.video.VideoCatalog.SortMode;
import mchorse.bbs_mod.video.VideoCatalog.Tab;
import mchorse.bbs_mod.video.VideoFavorites;
import mchorse.bbs_mod.video.VideoLibrarySource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed modal overlay for browsing, searching, sorting, favoriting, managing, and
 * live-previewing video assets in {@code assets/video/}.
 */
public class UIVideoOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;

    private final Consumer<Link> callback;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton folderButton;
    private final UIButton sortButton;
    private final UIButton clearButton;
    private final UISearchList<Entry> searchList;
    private final UIVideoList videoList;
    private final UILabel emptyLabel;
    private final UIVideoPreview preview;

    private List<Entry> allEntries = List.of();
    private Map<String, Integer> folderCounts = Map.of();

    private Tab activeTab = Tab.VIDEOS;
    private String selectedFolder = VideoCatalog.FOLDER_ALL;
    private SortMode sortMode = SortMode.NAME;
    private String selectedId = "";

    public UIVideoOverlayPanel(IKey title, Consumer<Link> callback)
    {
        super(title);

        this.callback = callback;
        this.resizable(480, 300);

        UIIcon openFolderIcon = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(VideoLibrarySource.getVideoFolder()));
        UIIcon refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.refreshAll());

        openFolderIcon.tooltip(UIKeys.OVERLAYS_VIDEOS_OPEN_FOLDER, Direction.LEFT);
        refreshIcon.tooltip(UIKeys.OVERLAYS_VIDEOS_REFRESH, Direction.LEFT);
        this.icons.add(openFolderIcon, refreshIcon);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.47F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.47F, 3).y(TAB_BAR_HEIGHT + 8).w(0.53F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.folderButton = new UIButton(IKey.EMPTY, (b) -> this.openFolderMenu());
        this.sortButton = new UIButton(IKey.EMPTY, (b) -> this.openSortMenu());

        this.videoList = new UIVideoList(this::onSelectEntries);
        this.videoList.background();
        this.videoList.onToggleFavorite(this::toggleFavorite);
        this.videoList.onRename(this::promptRename);
        this.videoList.onDelete(this::confirmDelete);

        this.searchList = new UISearchList<>(this.videoList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.clearButton = new UIButton(UIKeys.OVERLAYS_VIDEOS_CLEAR_SELECTION, (b) -> this.clearSelection());
        this.clearButton.relative(this.leftPane).x(0).y(1F, -CONTROL_HEIGHT).w(1F).h(CONTROL_HEIGHT);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.folderButton, this.sortButton, this.searchList, this.clearButton, this.emptyLabel);

        this.preview = new UIVideoPreview(this::toggleFavorite, this::promptRename, this::confirmDelete);
        this.preview.relative(this.rightPane).xy(0, 0).w(1F).h(1F);

        this.rightPane.add(this.preview);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.loadCatalog();
        this.switchTab(Tab.VIDEOS);
    }

    public UIVideoOverlayPanel set(Link link)
    {
        return this.set(link == null ? "" : link.toString());
    }

    public UIVideoOverlayPanel set(String id)
    {
        this.selectedId = id == null ? "" : id;
        this.selectedFolder = VideoCatalog.FOLDER_ALL;
        this.switchTab(Tab.VIDEOS);
        this.videoList.selectById(this.selectedId);

        Entry entry = this.findEntryById(this.selectedId);

        if (entry != null)
        {
            this.preview.show(entry);
        }
        else
        {
            this.preview.clear();
        }

        return this;
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public void onClose()
    {
        super.onClose();

        this.preview.releaseMedia();
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.VIDEOS, Icons.VIDEO_CAMERA, UIKeys.OVERLAYS_VIDEOS_TAB_ALL));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_VIDEOS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIVideoOverlayPanel.this.activeTab == tab;
                int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                if (selected || this.hover)
                {
                    this.area.render(context.batcher, selected
                        ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                        : Colors.A12);
                }

                context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);

                String rawText = this.label.get();
                int iconSize = 14;
                int gap = 4;
                int maxTextW = Math.max(0, this.area.w - iconSize - gap - 8);
                String text = context.batcher.getFont().limitToWidth(rawText, maxTextW);
                int textW = context.batcher.getFont().getWidth(text);
                int totalW = iconSize + gap + textW;
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, color, startX + iconSize / 2, this.area.my(), 0.5F, 0.5F);
                context.batcher.textShadow(text, startX + iconSize + gap, this.area.my() - context.batcher.getFont().getHeight() / 2, color);
            }
        };

        button.wh(0, TAB_BAR_HEIGHT);

        return button;
    }

    private void loadCatalog()
    {
        this.allEntries = VideoLibrarySource.listVideos();
        this.folderCounts = VideoCatalog.countFolders(this.allEntries);

        if (!this.selectedFolder.isEmpty() && !this.folderCounts.containsKey(this.selectedFolder))
        {
            this.selectedFolder = VideoCatalog.FOLDER_ALL;
        }
    }

    private void refreshAll()
    {
        this.loadCatalog();
        this.layoutLeftControls();
        this.populateList();
        this.preview.refreshState();
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;
        this.videoList.setShowFileActions(tab == Tab.VIDEOS);
        this.layoutLeftControls();
        this.updateControlLabels();
        this.populateList();
    }

    private void layoutLeftControls()
    {
        boolean showFolders = this.activeTab == Tab.VIDEOS && !this.folderCounts.isEmpty();
        boolean showClear = this.activeTab == Tab.VIDEOS;

        this.folderButton.setVisible(showFolders);
        this.clearButton.setVisible(showClear);

        if (showFolders)
        {
            this.folderButton.relative(this.leftPane).xy(0, 0).w(0.55F, -2).h(CONTROL_HEIGHT);
            this.sortButton.relative(this.leftPane).x(0.55F, 2).y(0).w(0.45F, -2).h(CONTROL_HEIGHT);
        }
        else
        {
            this.sortButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);
        }

        int topOffset = CONTROL_HEIGHT + 4;
        int bottomOffset = showClear ? CONTROL_HEIGHT + 4 : 0;

        this.searchList.relative(this.leftPane).xy(0, topOffset).w(1F).h(1F, -(topOffset + bottomOffset));
        this.leftPane.resize();
    }

    private void populateList()
    {
        List<Entry> items;

        if (this.activeTab == Tab.FAVORITES)
        {
            items = this.buildFavoriteEntries();
        }
        else
        {
            items = VideoCatalog.filterByFolder(this.allEntries, this.selectedFolder);
        }

        VideoCatalog.sortEntries(items, this.sortMode);

        this.videoList.clear();
        this.videoList.add(items);

        String query = this.searchList.search.getText();

        this.videoList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedId.isEmpty())
        {
            this.videoList.selectById(this.selectedId);
        }

        this.updateEmptyState(items.isEmpty());
    }

    private List<Entry> buildFavoriteEntries()
    {
        List<Entry> favorites = new ArrayList<>();

        for (String id : VideoFavorites.getSorted())
        {
            Entry entry = this.findEntryById(id);

            if (entry != null)
            {
                favorites.add(entry);
            }
            else
            {
                Entry resolved = VideoLibrarySource.resolveEntry(id);

                if (resolved != null)
                {
                    favorites.add(resolved);
                }
            }
        }

        return favorites;
    }

    private void updateEmptyState(boolean empty)
    {
        this.emptyLabel.setVisible(empty);

        if (!empty)
        {
            return;
        }

        this.emptyLabel.label = this.activeTab == Tab.FAVORITES
            ? UIKeys.OVERLAYS_VIDEOS_EMPTY_FAVORITES
            : UIKeys.OVERLAYS_VIDEOS_EMPTY_ALL;
    }

    private void updateControlLabels()
    {
        String folderName = this.selectedFolder.isEmpty()
            ? UIKeys.OVERLAYS_VIDEOS_FOLDER_ALL.get()
            : this.getFolderDisplayName(this.selectedFolder);

        this.folderButton.label = UIKeys.OVERLAYS_VIDEOS_FOLDER_LABEL.format(folderName);
        this.sortButton.label = UIKeys.OVERLAYS_VIDEOS_SORT_LABEL.format(this.getSortDisplayName(this.sortMode));
    }

    private String getFolderDisplayName(String folder)
    {
        return VideoCatalog.FOLDER_ROOT.equals(folder)
            ? UIKeys.OVERLAYS_VIDEOS_FOLDER_ROOT.get()
            : folder;
    }

    private String getSortDisplayName(SortMode mode)
    {
        if (mode == SortMode.NEWEST) return UIKeys.OVERLAYS_VIDEOS_SORT_NEWEST.get();
        if (mode == SortMode.SIZE) return UIKeys.OVERLAYS_VIDEOS_SORT_SIZE.get();

        return UIKeys.OVERLAYS_VIDEOS_SORT_NAME.get();
    }

    private void openFolderMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_VIDEOS_FOLDER_COUNT.format(
                UIKeys.OVERLAYS_VIDEOS_FOLDER_ALL.get(),
                this.allEntries.size()
            );

            menu.action(
                Icons.FILTER,
                allLabel,
                this.selectedFolder.isEmpty(),
                () -> this.selectFolder(VideoCatalog.FOLDER_ALL)
            );

            for (Map.Entry<String, Integer> entry : this.folderCounts.entrySet())
            {
                String folder = entry.getKey();
                IKey label = UIKeys.OVERLAYS_VIDEOS_FOLDER_COUNT.format(
                    this.getFolderDisplayName(folder),
                    entry.getValue()
                );

                menu.action(
                    Icons.FOLDER,
                    label,
                    folder.equals(this.selectedFolder),
                    () -> this.selectFolder(folder)
                );
            }
        });
    }

    private void selectFolder(String folder)
    {
        this.selectedFolder = folder == null ? VideoCatalog.FOLDER_ALL : folder;
        this.updateControlLabels();
        this.populateList();
    }

    private void openSortMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.LIST, UIKeys.OVERLAYS_VIDEOS_SORT_NAME, this.sortMode == SortMode.NAME, () -> this.selectSort(SortMode.NAME));
            menu.action(Icons.TIME, UIKeys.OVERLAYS_VIDEOS_SORT_NEWEST, this.sortMode == SortMode.NEWEST, () -> this.selectSort(SortMode.NEWEST));
            menu.action(Icons.FILE, UIKeys.OVERLAYS_VIDEOS_SORT_SIZE, this.sortMode == SortMode.SIZE, () -> this.selectSort(SortMode.SIZE));
        });
    }

    private void selectSort(SortMode mode)
    {
        this.sortMode = mode == null ? SortMode.NAME : mode;
        this.updateControlLabels();
        this.populateList();
    }

    private void onSelectEntries(List<Entry> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        Entry entry = list.get(0);

        this.selectedId = entry.id();
        this.preview.show(entry);

        if (!entry.missing() && this.callback != null)
        {
            this.callback.accept(Link.create(entry.id()));
        }
    }

    private void toggleFavorite(Entry entry)
    {
        if (entry == null)
        {
            return;
        }

        VideoFavorites.toggle(entry.id());
        this.preview.refreshState();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void clearSelection()
    {
        this.selectedId = "";
        this.videoList.deselect();
        this.preview.clear();

        if (this.callback != null)
        {
            this.callback.accept(null);
        }
    }

    private void promptRename(Entry entry)
    {
        UIContext ctx = this.getContext();

        if (entry == null || entry.missing() || ctx == null)
        {
            return;
        }

        String currentBase = VideoCatalog.stripExtension(entry.displayName());
        int lastSlash = currentBase.lastIndexOf('/');
        String shortName = lastSlash >= 0 ? currentBase.substring(lastSlash + 1) : currentBase;

        UIPromptOverlayPanel renamePanel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_RENAME,
            UIKeys.GENERAL_RENAME,
            (newName) -> this.renameVideo(entry, newName)
        );

        renamePanel.text.setText(shortName);
        renamePanel.text.filename();

        UIOverlay.addOverlay(ctx, renamePanel);
    }

    private void renameVideo(Entry entry, String newName)
    {
        if (entry.id().equals(this.selectedId))
        {
            this.preview.releaseMedia();
        }

        String renamedLink = VideoLibrarySource.renameVideo(entry.id(), newName);

        if (renamedLink == null)
        {
            return;
        }

        VideoFavorites.rename(entry.id(), renamedLink);
        this.loadCatalog();
        this.layoutLeftControls();

        if (entry.id().equals(this.selectedId))
        {
            this.selectedId = renamedLink;
        }

        this.populateList();

        Entry updated = this.findEntryById(this.selectedId);

        if (updated != null)
        {
            this.preview.show(updated);
        }
    }

    private void confirmDelete(Entry entry)
    {
        UIContext ctx = this.getContext();

        if (entry == null || entry.missing() || ctx == null)
        {
            return;
        }

        UIConfirmOverlayPanel confirmPanel = new UIConfirmOverlayPanel(
            UIKeys.GENERAL_REMOVE,
            UIKeys.GENERAL_REMOVE,
            (confirmed) ->
            {
                if (confirmed)
                {
                    this.deleteVideo(entry);
                }
            }
        );

        UIOverlay.addOverlay(ctx, confirmPanel);
    }

    private void deleteVideo(Entry entry)
    {
        if (entry.id().equals(this.selectedId))
        {
            this.preview.clear();
            this.selectedId = "";
        }

        if (!VideoLibrarySource.deleteVideo(entry.id()))
        {
            return;
        }

        VideoFavorites.remove(entry.id());
        this.loadCatalog();
        this.layoutLeftControls();
        this.populateList();
    }

    private Entry findEntryById(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        for (Entry entry : this.allEntries)
        {
            if (id.equals(entry.id()))
            {
                return entry;
            }
        }

        return null;
    }
}
