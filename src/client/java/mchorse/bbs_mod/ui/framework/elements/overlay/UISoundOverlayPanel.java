package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.ColorCode;
import mchorse.bbs_mod.audio.SoundCatalog;
import mchorse.bbs_mod.audio.SoundCatalog.Entry;
import mchorse.bbs_mod.audio.SoundCatalog.Tab;
import mchorse.bbs_mod.audio.SoundLikeManager;
import mchorse.bbs_mod.audio.SoundLikeManager.LikedSound;
import mchorse.bbs_mod.audio.SoundManager;
import mchorse.bbs_mod.audio.VanillaSoundSource;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.screenplay.UIAudioPlayer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISoundList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed modal overlay for picking local audio files, browsing/importing Minecraft and mod
 * sounds by category, managing favorites, and previewing waveforms.
 */
public class UISoundOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;

    public final UIAudioPlayer player;

    private final Consumer<Link> callback;
    private final UIContext fallbackContext;
    private final SoundLikeManager likeManager;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton categoryButton;
    private final UIButton clearButton;
    private final UISearchList<Entry> searchList;
    private final UISoundList soundList;
    private final UILabel emptyLabel;
    private final UISoundPreview preview;

    private List<Entry> localEntries = List.of();
    private List<Entry> resourceEntries = List.of();
    private Map<String, Integer> resourceCategories = Map.of();

    private Tab activeTab = Tab.FOLDER;
    private String selectedCategory = SoundCatalog.CATEGORY_ALL;
    private String selectedId = "";

    public UISoundOverlayPanel(Consumer<Link> callback)
    {
        this(callback, null);
    }

    public UISoundOverlayPanel(Consumer<Link> callback, UIContext context)
    {
        super(UIKeys.OVERLAYS_SOUNDS_MAIN);

        this.callback = callback;
        this.fallbackContext = context;
        this.likeManager = new SoundLikeManager();
        this.resizable(480, 290);

        UIIcon folderIcon = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(BBSMod.getAudioFolder()));
        UIIcon refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.refreshAll());

        folderIcon.tooltip(UIKeys.UTILITY_OPEN_AUDIO_FOLDER, Direction.LEFT);
        refreshIcon.tooltip(UIKeys.OVERLAYS_SOUNDS_REFRESH, Direction.LEFT);
        this.icons.add(folderIcon, refreshIcon);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.52F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.52F, 3).y(TAB_BAR_HEIGHT + 8).w(0.48F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.categoryButton = new UIButton(IKey.EMPTY, (b) -> this.openCategoryMenu());
        this.categoryButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.soundList = new UISoundList(this::onSelectEntries, this.likeManager);
        this.soundList.background();
        this.soundList.onToggleFavorite(this::toggleFavorite);
        this.soundList.onImport(this::importAndUse);
        this.soundList.onRename(this::promptRename);
        this.soundList.onDelete(this::confirmDelete);

        this.searchList = new UISearchList<>(this.soundList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.clearButton = new UIButton(UIKeys.OVERLAYS_SOUNDS_CLEAR_SELECTION, (b) -> this.clearSelection());
        this.clearButton.relative(this.leftPane).x(0).y(1F, -CONTROL_HEIGHT).w(1F).h(CONTROL_HEIGHT);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.categoryButton, this.searchList, this.clearButton, this.emptyLabel);

        this.preview = new UISoundPreview(
            this.likeManager,
            this::toggleFavorite,
            this::importAndUse,
            this::promptRename,
            this::confirmDelete
        );
        this.preview.relative(this.rightPane).xy(0, 0).w(1F).h(1F);
        this.player = this.preview.player;

        this.rightPane.add(this.preview);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.loadCatalogs();
        this.switchTab(Tab.FOLDER);
    }

    public UISoundOverlayPanel set(Link link)
    {
        return this.set(link == null ? "" : link.toString());
    }

    public UISoundOverlayPanel set(String id)
    {
        this.selectedId = id == null ? "" : id;
        this.switchTab(Tab.FOLDER);
        this.soundList.selectById(this.selectedId);

        Entry entry = this.findEntryById(this.selectedId);

        if (entry != null)
        {
            this.previewEntry(entry, false);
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

        this.preview.stop();
        this.preview.player.delete();
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.FOLDER, Icons.FOLDER, UIKeys.OVERLAYS_SOUNDS_TAB_CUSTOM));
        strip.addTab(this.createTabButton(Tab.MINECRAFT, Icons.SOUND, UIKeys.OVERLAYS_SOUNDS_TAB_MINECRAFT));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_SOUNDS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UISoundOverlayPanel.this.activeTab == tab;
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

    private void loadCatalogs()
    {
        VanillaSoundSource.refreshLocalCache();
        this.localEntries = VanillaSoundSource.getLocalSounds();
        this.resourceEntries = VanillaSoundSource.getResourceSounds();
        this.resourceCategories = SoundCatalog.countCategories(this.resourceEntries);
    }

    private void refreshAll()
    {
        this.preview.stop();
        VanillaSoundSource.invalidate();
        this.loadCatalogs();
        this.populateList();
        this.preview.refreshState();
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;
        this.preview.stop();

        boolean showCategory = tab == Tab.MINECRAFT && !this.resourceCategories.isEmpty();
        boolean showClear = tab == Tab.FOLDER;

        this.categoryButton.setVisible(showCategory);
        this.clearButton.setVisible(showClear);
        this.soundList.setShowLocalActions(tab == Tab.FOLDER);

        int topOffset = showCategory ? CONTROL_HEIGHT + 4 : 0;
        int bottomOffset = showClear ? CONTROL_HEIGHT + 4 : 0;

        this.searchList.relative(this.leftPane).xy(0, topOffset).w(1F).h(1F, -(topOffset + bottomOffset));
        this.leftPane.resize();

        this.updateCategoryLabel();
        this.populateList();
    }

    private void populateList()
    {
        List<Entry> items;

        if (this.activeTab == Tab.MINECRAFT)
        {
            items = SoundCatalog.filterByCategory(this.resourceEntries, this.selectedCategory);
        }
        else if (this.activeTab == Tab.FAVORITES)
        {
            items = this.buildFavoriteEntries();
        }
        else
        {
            items = this.localEntries;
        }

        this.soundList.clear();
        this.soundList.add(items);
        this.soundList.sort();

        String query = this.searchList.search.getText();

        this.soundList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedId.isEmpty())
        {
            this.soundList.selectById(this.selectedId);
        }

        this.updateEmptyState(items.isEmpty());
    }

    private List<Entry> buildFavoriteEntries()
    {
        List<Entry> favorites = new ArrayList<>();

        for (LikedSound liked : this.likeManager.getLikedSounds())
        {
            String path = liked.getPath();

            if (path == null || path.isEmpty())
            {
                continue;
            }

            if (path.startsWith("assets:"))
            {
                boolean missing = !VanillaSoundSource.localFileExists(path);

                favorites.add(Entry.local(path, missing));
            }
            else
            {
                Entry resource = VanillaSoundSource.findResourceSound(path);

                if (resource != null)
                {
                    favorites.add(resource);
                }
                else
                {
                    favorites.add(new Entry(path, liked.getDisplayName(), "", "", "", false, true));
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

        if (this.activeTab == Tab.MINECRAFT)
        {
            this.emptyLabel.label = UIKeys.OVERLAYS_SOUNDS_EMPTY_MINECRAFT;
        }
        else if (this.activeTab == Tab.FAVORITES)
        {
            this.emptyLabel.label = UIKeys.OVERLAYS_SOUNDS_EMPTY_FAVORITES;
        }
        else
        {
            this.emptyLabel.label = UIKeys.OVERLAYS_SOUNDS_EMPTY_CUSTOM;
        }
    }

    private void updateCategoryLabel()
    {
        String current = this.selectedCategory.isEmpty()
            ? UIKeys.OVERLAYS_SOUNDS_CATEGORY_ALL.get()
            : this.getCategoryDisplayName(this.selectedCategory);

        this.categoryButton.label = UIKeys.OVERLAYS_SOUNDS_CATEGORY_LABEL.format(current);
    }

    private String getCategoryDisplayName(String category)
    {
        if (SoundCatalog.CATEGORY_AMBIENT.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_AMBIENT.get();
        if (SoundCatalog.CATEGORY_BLOCK.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_BLOCK.get();
        if (SoundCatalog.CATEGORY_ENTITY.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_ENTITY.get();
        if (SoundCatalog.CATEGORY_ITEM.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_ITEM.get();
        if (SoundCatalog.CATEGORY_MUSIC.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_MUSIC.get();
        if (SoundCatalog.CATEGORY_RECORD.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_RECORD.get();
        if (SoundCatalog.CATEGORY_UI.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_UI.get();
        if (SoundCatalog.CATEGORY_WEATHER.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_WEATHER.get();
        if (SoundCatalog.CATEGORY_OTHER.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_OTHER.get();

        return category;
    }

    private void openCategoryMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_SOUNDS_CATEGORY_COUNT.format(
                UIKeys.OVERLAYS_SOUNDS_CATEGORY_ALL.get(),
                this.resourceEntries.size()
            );

            menu.action(
                Icons.FILTER,
                allLabel,
                this.selectedCategory.isEmpty(),
                () -> this.selectCategory(SoundCatalog.CATEGORY_ALL)
            );

            for (Map.Entry<String, Integer> entry : this.resourceCategories.entrySet())
            {
                String category = entry.getKey();
                IKey label = UIKeys.OVERLAYS_SOUNDS_CATEGORY_COUNT.format(
                    this.getCategoryDisplayName(category),
                    entry.getValue()
                );

                menu.action(
                    SoundCatalog.isBuiltInCategory(category) ? Icons.SOUND : Icons.FOLDER,
                    label,
                    category.equals(this.selectedCategory),
                    () -> this.selectCategory(category)
                );
            }
        });
    }

    private void selectCategory(String category)
    {
        this.selectedCategory = category == null ? SoundCatalog.CATEGORY_ALL : category;
        this.updateCategoryLabel();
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
        this.previewEntry(entry, true);

        if (entry.local() && !entry.missing() && this.callback != null)
        {
            this.callback.accept(Link.create(entry.id()));
        }
    }

    private void previewEntry(Entry entry, boolean autoPlay)
    {
        this.preview.stop();

        if (entry == null || entry.missing())
        {
            this.preview.show(entry, null, List.of(), false);

            return;
        }

        try
        {
            Wave wave = VanillaSoundSource.loadPreviewWave(entry);

            if (wave != null && wave.getBytesPerSample() > 2)
            {
                wave = wave.convertTo16();
            }

            List<ColorCode> colorCodes = List.of();

            if (entry.local())
            {
                SoundManager sounds = BBSModClient.getSounds();

                if (sounds != null)
                {
                    colorCodes = sounds.readColorCodes(Link.create(entry.id()));
                }
            }

            if (autoPlay && BBSModClient.getSounds() != null)
            {
                BBSModClient.getSounds().deleteSounds();
            }

            this.preview.show(entry, wave, colorCodes, autoPlay);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            this.preview.show(entry, null, List.of(), false);
        }
    }

    private void importAndUse(Entry entry)
    {
        if (entry == null)
        {
            return;
        }

        try
        {
            Link imported = VanillaSoundSource.importSound(entry);

            if (imported != null)
            {
                this.localEntries = VanillaSoundSource.getLocalSounds();
                this.preview.refreshState();

                if (this.callback != null)
                {
                    this.callback.accept(imported);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void toggleFavorite(Entry entry)
    {
        if (entry == null)
        {
            return;
        }

        this.likeManager.toggleSoundLiked(entry.id(), entry.displayName());
        this.preview.refreshState();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void clearSelection()
    {
        this.selectedId = "";
        this.soundList.deselect();
        this.preview.clear();

        if (this.callback != null)
        {
            this.callback.accept(null);
        }
    }

    private void promptRename(Entry entry)
    {
        UIContext ctx = this.resolveContext();

        if (entry == null || !entry.local() || ctx == null)
        {
            return;
        }

        String currentBase = SoundCatalog.stripExtension(entry.displayName());
        int lastSlash = currentBase.lastIndexOf('/');
        String shortName = lastSlash >= 0 ? currentBase.substring(lastSlash + 1) : currentBase;

        UIPromptOverlayPanel renamePanel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_RENAME,
            UIKeys.GENERAL_RENAME,
            (newName) -> this.renameLocalSound(entry, newName)
        );

        renamePanel.text.setText(shortName);
        renamePanel.text.filename();

        UIOverlay.addOverlay(ctx, renamePanel);
    }

    private void renameLocalSound(Entry entry, String newName)
    {
        String renamedLink = VanillaSoundSource.renameLocalSound(entry.id(), newName);

        if (renamedLink == null)
        {
            return;
        }

        if (this.likeManager.isSoundLiked(entry.id()))
        {
            this.likeManager.removeSound(entry.id());
            this.likeManager.setSoundLiked(renamedLink, SoundCatalog.formatLocalDisplayName(renamedLink), true);
        }

        this.localEntries = VanillaSoundSource.getLocalSounds();

        if (entry.id().equals(this.selectedId))
        {
            this.selectedId = renamedLink;
        }

        this.populateList();

        Entry updated = this.findEntryById(this.selectedId);

        if (updated != null)
        {
            this.previewEntry(updated, false);
        }
    }

    private void confirmDelete(Entry entry)
    {
        UIContext ctx = this.resolveContext();

        if (entry == null || !entry.local() || ctx == null)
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
                    this.deleteLocalSound(entry);
                }
            }
        );

        UIOverlay.addOverlay(ctx, confirmPanel);
    }

    private void deleteLocalSound(Entry entry)
    {
        if (!VanillaSoundSource.deleteLocalSound(entry.id()))
        {
            return;
        }

        this.likeManager.removeSound(entry.id());
        this.localEntries = VanillaSoundSource.getLocalSounds();

        if (entry.id().equals(this.selectedId))
        {
            this.selectedId = "";
            this.preview.clear();
        }

        this.populateList();
    }

    private Entry findEntryById(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        for (Entry entry : this.localEntries)
        {
            if (id.equals(entry.id()))
            {
                return entry;
            }
        }

        return VanillaSoundSource.findResourceSound(id);
    }

    private UIContext resolveContext()
    {
        UIContext ctx = this.getContext();

        return ctx != null ? ctx : this.fallbackContext;
    }
}
