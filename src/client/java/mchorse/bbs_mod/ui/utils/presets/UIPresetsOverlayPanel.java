package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.PresetCatalogUtils;
import mchorse.bbs_mod.utils.presets.PresetManager;

import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Tabbed preset browser overlay with folder breadcrumbs, quick save, favorites,
 * inline hover CRUD (favorite, overwrite, rename, delete), and async hover previews.
 */
public class UIPresetsOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 24;
    private static final int ACTION_ZONE_WIDTH = 18;
    private static final int FOLDER_ICON_COLOR = 0xffe6b85c;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;
    private static final long DOUBLE_CLICK_MS = 350L;

    public enum Tab
    {
        ALL,
        FAVORITES
    }

    private final UICopyPasteController controller;
    private final int mouseX;
    private final int mouseY;
    private final String scopeKey;
    private final Map<String, CompletableFuture<MapType>> previewData = new HashMap<>();
    private final Map<String, ITooltip> previews = new HashMap<>();

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIElement breadcrumbRow;
    private final UIElement saveRow;
    private final UITextbox saveName;
    private final UISearchList<String> searchList;
    private final PresetList presetList;
    private final UILabel emptyLabel;
    private final UIPresetVisualizerPane visualizer;
    private final UILabel selectedLabel;
    private final UIButton applyButton;

    private Tab activeTab = Tab.ALL;
    private String cwd = "";
    private String selectedId = "";
    private String lastClickEntry = "";
    private long lastClickTime;

    public UIPresetsOverlayPanel(UICopyPasteController controller, int mouseX, int mouseY)
    {
        super(UIKeys.PRESETS_TITLE);

        this.controller = controller;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.scopeKey = controller.manager.getScopeKey();
        this.resizable(480, 300);

        UIIcon newFolder = new UIIcon(Icons.ADD, (b) -> this.promptNewFolder());
        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.refreshList());
        UIIcon openFolder = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(this.controller.manager.getDirectory(this.cwd)));

        newFolder.tooltip(UIKeys.PRESETS_NEW_FOLDER, Direction.LEFT);
        refresh.tooltip(UIKeys.PRESETS_REFRESH, Direction.LEFT);
        openFolder.tooltip(UIKeys.PRESETS_OPEN, Direction.LEFT);
        this.icons.add(newFolder, refresh, openFolder);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(PADDING, 4).w(1F, -PADDING * 2).h(TAB_BAR_HEIGHT);

        int bodyTop = TAB_BAR_HEIGHT + 8;

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(PADDING, bodyTop).w(0.44F, -PADDING - 3).h(1F, -(bodyTop + PADDING));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.44F, 3).y(bodyTop).w(0.56F, -PADDING - 3).h(1F, -(bodyTop + PADDING));

        this.breadcrumbRow = new UIElement();
        this.breadcrumbRow.row(2).height(CONTROL_HEIGHT);

        this.saveRow = new UIElement();
        this.saveName = new UITextbox(128, null);
        this.saveName.filename();
        this.saveName.placeholder(UIKeys.PRESETS_SAVE_PLACEHOLDER);
        this.saveName.relative(this.saveRow).xy(0, 0).w(1F, -24).h(CONTROL_HEIGHT);

        UIIcon saveButton = new UIIcon(Icons.SAVED, (b) -> this.saveNewPreset());

        saveButton.tooltip(UIKeys.PRESETS_SAVE, Direction.LEFT);
        saveButton.relative(this.saveRow).x(1F, -20).y(0).wh(20, CONTROL_HEIGHT);
        this.saveRow.add(this.saveName, saveButton);

        this.presetList = new PresetList(
            this::onPickEntry,
            this::toggleFavorite,
            this::promptOverwrite,
            this::promptRename,
            this::promptDelete,
            this::resolvePresetId,
            this.scopeKey,
            this.controller.canCopy()
        );
        this.presetList.background();

        this.searchList = new UISearchList<>(this.presetList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.breadcrumbRow, this.saveRow, this.searchList, this.emptyLabel);

        this.visualizer = new UIPresetVisualizerPane();
        this.visualizer.relative(this.rightPane).xy(0, 0).w(1F).h(1F, -(FOOTER_HEIGHT + 4));

        UIElement footer = new UIElement();

        footer.relative(this.rightPane).x(0).y(1F, -FOOTER_HEIGHT).w(1F).h(FOOTER_HEIGHT);

        this.selectedLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.selectedLabel.relative(footer).xy(2, 5).w(1F, -98).h(14);

        this.applyButton = new UIButton(UIKeys.OVERLAYS_POSES_APPLY, (b) -> this.applySelected());
        this.applyButton.relative(footer).x(1F, -90).y(2).wh(90, CONTROL_HEIGHT);
        footer.add(this.selectedLabel, this.applyButton);

        this.rightPane.add(this.visualizer, footer);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.switchTab(Tab.ALL);
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        /* Opened to save something, what is typed first is the name of the preset, not a search */
        this.getContext().focus(this.saveRow.isVisible() ? this.saveName : this.searchList.search);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (this.saveName.isFocused() && (context.isPressed(InputCodes.KEY_ENTER) || context.isPressed(InputCodes.KEY_KP_ENTER)))
        {
            this.saveNewPreset();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.presetList.isHoveringActionZone(context))
        {
            this.presetList.tooltip(this.hoverPreview(context));
        }

        super.render(context);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.ALL, Icons.FOLDER, UIKeys.PRESETS_TAB_ALL));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_MODELS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIPresetsOverlayPanel.this.activeTab == tab;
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

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;
        this.selectedId = "";

        boolean showAllChrome = tab == Tab.ALL;
        boolean showSave = showAllChrome && this.controller.canCopy();

        this.breadcrumbRow.setVisible(showAllChrome);
        this.saveRow.setVisible(showSave);

        int y = 0;

        if (showAllChrome)
        {
            this.breadcrumbRow.relative(this.leftPane).xy(0, y).w(1F).h(CONTROL_HEIGHT);
            y += CONTROL_HEIGHT + 4;
        }

        if (showSave)
        {
            this.saveRow.relative(this.leftPane).xy(0, y).w(1F).h(CONTROL_HEIGHT);
            y += CONTROL_HEIGHT + 4;
        }

        this.searchList.relative(this.leftPane).xy(0, y).w(1F).h(1F, -y);

        this.rebuildBreadcrumbs();
        this.refreshList();
        this.leftPane.resize();
    }

    private void rebuildBreadcrumbs()
    {
        this.breadcrumbRow.removeAll();
        this.breadcrumbRow.add(this.createBreadcrumbButton(UIKeys.PRESETS_ROOT, "", this.cwd.isEmpty()));

        List<Pair<String, String>> segments = PresetCatalogUtils.splitBreadcrumbs(this.cwd);

        for (int i = 0; i < segments.size(); i++)
        {
            Pair<String, String> seg = segments.get(i);
            boolean current = i == segments.size() - 1;
            UILabel slash = UI.label(IKey.constant("/"), CONTROL_HEIGHT, Colors.GRAY).labelAnchor(0.5F, 0.5F);

            slash.w(10);
            this.breadcrumbRow.add(slash, this.createBreadcrumbButton(IKey.constant(seg.a), seg.b, current));
        }

        this.breadcrumbRow.resize();
    }

    private UIButton createBreadcrumbButton(IKey label, String targetPath, boolean current)
    {
        UIButton button = new UIButton(label, (b) ->
        {
            if (!this.cwd.equals(targetPath))
            {
                this.cwd = targetPath;
                this.selectedId = "";
                this.rebuildBreadcrumbs();
                this.refreshList();
            }
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                int bg = current ? Colors.setA(BBSSettings.primaryColor.get(), 0.24F) : (this.hover ? Colors.A25 : 0x33000000);
                int textColor = current || this.hover ? Colors.WHITE : Colors.LIGHTEST_GRAY;

                this.area.render(context.batcher, bg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

                String text = context.batcher.getFont().limitToWidth(this.label.get(), Math.max(8, this.area.w - 8));
                int textW = context.batcher.getFont().getWidth(text);
                int textY = this.area.my() - context.batcher.getFont().getHeight() / 2;

                context.batcher.textShadow(text, this.area.mx() - textW / 2, textY, textColor);
            }
        };

        button.h(CONTROL_HEIGHT);

        return button;
    }

    private void refreshList()
    {
        this.previewData.clear();
        this.previews.clear();
        this.presetList.tooltip((ITooltip) null);

        List<String> items = new ArrayList<>();

        if (this.activeTab == Tab.FAVORITES)
        {
            items.addAll(PresetCatalogUtils.filterFavorites(
                BBSSettings.favoritePresets,
                this.scopeKey,
                this.controller.manager.listAllIds()
            ));
        }
        else
        {
            for (String entry : this.controller.manager.listDirectory(this.cwd))
            {
                if (!"..".equals(entry))
                {
                    items.add(entry);
                }
            }
        }

        this.presetList.clear();
        this.presetList.add(items);

        String query = this.searchList.search.getText();

        this.presetList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedId.isEmpty() && !this.controller.manager.exists(this.selectedId))
        {
            this.selectedId = "";
        }

        this.emptyLabel.setVisible(items.isEmpty());
        this.emptyLabel.label = this.activeTab == Tab.FAVORITES
            ? UIKeys.PRESETS_EMPTY_FAVORITES
            : UIKeys.PRESETS_EMPTY_ALL;
        this.updateFooter();
    }

    private String resolvePresetId(String entry)
    {
        if (entry == null || entry.isEmpty() || entry.endsWith("/"))
        {
            return "";
        }

        return this.activeTab == Tab.FAVORITES ? entry : PresetManager.joinRelative(this.cwd, entry);
    }

    private void onPickEntry(List<String> values)
    {
        if (values.isEmpty())
        {
            return;
        }

        String pick = values.get(0);

        if (pick.endsWith("/"))
        {
            String folderName = pick.substring(0, pick.length() - 1);

            this.cwd = PresetManager.joinRelative(this.cwd, folderName);
            this.selectedId = "";
            this.rebuildBreadcrumbs();
            this.refreshList();

            return;
        }

        String id = this.resolvePresetId(pick);
        long now = System.currentTimeMillis();
        boolean doubleClick = id.equals(this.lastClickEntry) && now - this.lastClickTime <= DOUBLE_CLICK_MS;

        this.lastClickEntry = id;
        this.lastClickTime = now;
        this.selectedId = id;
        this.updateFooter();

        if (doubleClick)
        {
            this.applySelected();
        }
    }

    private void applySelected()
    {
        if (this.selectedId.isEmpty())
        {
            return;
        }

        MapType load = this.controller.manager.load(this.selectedId);

        if (load != null)
        {
            this.controller.getConsumer().paste(load, this.mouseX, this.mouseY);
            this.close();
        }
    }

    private void saveNewPreset()
    {
        String name = this.saveName.getText().trim();

        if (!this.controller.canCopy())
        {
            return;
        }

        if (name.isEmpty())
        {
            this.getContext().notifyError(UIKeys.PRESETS_NAME_MISSING);

            return;
        }

        String id = PresetManager.joinRelative(this.cwd, name);

        if (this.controller.manager.exists(id))
        {
            this.promptOverwrite(id);

            return;
        }

        this.commitSave(id);
        this.saveName.setText("");
    }

    private void commitSave(String id)
    {
        MapType type = this.controller.getSupplier().get();

        if (type == null || id == null || id.isEmpty())
        {
            this.getContext().notifyError(UIKeys.PRESETS_SAVE_FAILED);

            return;
        }

        if (!this.controller.manager.save(id, type))
        {
            this.getContext().notifyError(UIKeys.PRESETS_SAVE_FAILED);

            return;
        }

        this.selectedId = id;
        this.refreshList();
    }

    private void promptNewFolder()
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.PRESETS_NEW_FOLDER_TITLE,
            UIKeys.PRESETS_NEW_FOLDER_DESCRIPTION,
            (str) ->
            {
                String name = str == null ? "" : str.trim();

                if (!name.isEmpty())
                {
                    String relative = PresetManager.joinRelative(this.cwd, name);

                    if (this.controller.manager.createFolder(relative))
                    {
                        this.refreshList();
                    }
                }
            }
        );

        panel.text.filename();
        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void promptOverwrite(String id)
    {
        if (id == null || id.isEmpty() || !this.controller.canCopy())
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.PRESETS_OVERWRITE_TITLE,
            UIKeys.PRESETS_OVERWRITE_DESCRIPTION.format(id),
            (confirm) ->
            {
                if (confirm)
                {
                    this.commitSave(id);
                    this.saveName.setText("");
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void promptRename(String oldId)
    {
        if (oldId == null || oldId.isEmpty())
        {
            return;
        }

        int slash = oldId.lastIndexOf('/');
        String parent = slash < 0 ? "" : oldId.substring(0, slash);
        String oldName = slash < 0 ? oldId : oldId.substring(slash + 1);

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.OVERLAYS_POSES_RENAME_TITLE,
            UIKeys.OVERLAYS_POSES_RENAME_DESCRIPTION.format(oldName),
            (str) ->
            {
                String newName = str == null ? "" : str.trim();

                if (newName.isEmpty() || newName.equals(oldName))
                {
                    return;
                }

                String newId = PresetManager.joinRelative(parent, newName);

                if (this.controller.manager.rename(oldId, newId))
                {
                    PresetCatalogUtils.renameFavorite(BBSSettings.favoritePresets, this.scopeKey, oldId, newId);

                    if (oldId.equals(this.selectedId))
                    {
                        this.selectedId = newId;
                    }

                    this.refreshList();
                }
            }
        );

        panel.text.filename();
        panel.text.setText(oldName);
        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void promptDelete(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.OVERLAYS_POSES_DELETE_TITLE,
            UIKeys.OVERLAYS_POSES_DELETE_DESCRIPTION.format(id),
            (confirm) ->
            {
                if (confirm && this.controller.manager.delete(id))
                {
                    PresetCatalogUtils.removeFavorite(BBSSettings.favoritePresets, this.scopeKey, id);

                    if (id.equals(this.selectedId))
                    {
                        this.selectedId = "";
                    }

                    this.refreshList();
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void toggleFavorite(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        PresetCatalogUtils.toggleFavorite(BBSSettings.favoritePresets, this.scopeKey, id);

        if (this.activeTab == Tab.FAVORITES)
        {
            this.refreshList();
        }
    }

    private void updateFooter()
    {
        boolean hasSelection = !this.selectedId.isEmpty() && this.controller.manager.exists(this.selectedId);

        this.applyButton.setEnabled(hasSelection);
        this.selectedLabel.label = hasSelection ? IKey.constant(this.selectedId) : IKey.EMPTY;

        if (hasSelection)
        {
            MapType loaded = this.controller.manager.load(this.selectedId);

            this.visualizer.inspect(this.scopeKey, this.selectedId, loaded, this.controller.getPreviewForm());
        }
        else
        {
            this.visualizer.clear();
        }
    }

    private ITooltip hoverPreview(UIContext context)
    {
        if (this.controller.getPreview() == null
            || (this.presetList.scroll.hasScrollbar() && this.presetList.scroll.getScrollArea().isInside(context)))
        {
            return null;
        }

        int index = this.presetList.getHoveredIndex(context);
        List<String> visible = this.presetList.getVisibleList();

        if (index < 0 || index >= visible.size())
        {
            return null;
        }

        String entry = visible.get(index);

        if (entry.endsWith("/"))
        {
            return null;
        }

        String id = this.resolvePresetId(entry);
        CompletableFuture<MapType> future = this.previewData.computeIfAbsent(id, (key) ->
            CompletableFuture.supplyAsync(() -> this.controller.manager.load(key), Util.ioPool())
                .exceptionally((error) -> null));

        if (!future.isDone())
        {
            return null;
        }

        MapType data = future.getNow(null);

        return data == null ? null : this.previews.computeIfAbsent(id,
            (key) -> this.controller.getPreview().apply(entry, data));
    }

    private static final class PresetList extends UIStringList
    {
        private final Consumer<String> onToggleFavorite;
        private final Consumer<String> onOverwrite;
        private final Consumer<String> onRename;
        private final Consumer<String> onDelete;
        private final Function<String, String> idResolver;
        private final String scopeKey;
        private final boolean canOverwrite;

        private PresetList(
            Consumer<List<String>> callback,
            Consumer<String> onToggleFavorite,
            Consumer<String> onOverwrite,
            Consumer<String> onRename,
            Consumer<String> onDelete,
            Function<String, String> idResolver,
            String scopeKey,
            boolean canOverwrite
        )
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.onOverwrite = onOverwrite;
            this.onRename = onRename;
            this.onDelete = onDelete;
            this.idResolver = idResolver;
            this.scopeKey = scopeKey;
            this.canOverwrite = canOverwrite;
            this.scroll.scrollSpeed *= 2;
        }

        private boolean isHoveringActionZone(UIContext context)
        {
            if (!this.area.isInside(context))
            {
                return false;
            }

            int index = this.getHoveredIndex(context);
            List<String> visible = this.getVisibleList();

            if (index < 0 || index >= visible.size() || visible.get(index).endsWith("/"))
            {
                return false;
            }

            return this.getActionZone(context.mouseX) >= 0;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null && !clicked.endsWith("/"))
                {
                    String id = this.idResolver.apply(clicked);
                    int zone = this.getActionZone(context.mouseX);

                    if (zone == 0)
                    {
                        this.onDelete.accept(id);

                        return true;
                    }
                    else if (zone == 1)
                    {
                        this.onRename.accept(id);

                        return true;
                    }
                    else if (zone == 2 && this.canOverwrite)
                    {
                        this.onOverwrite.accept(id);

                        return true;
                    }
                    else if ((this.canOverwrite && zone == 3) || (!this.canOverwrite && zone == 2))
                    {
                        this.onToggleFavorite.accept(id);

                        return true;
                    }
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            boolean isFolder = element.endsWith("/");
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int rightEdge = x + this.area.w - scrollbar;
            int centerY = y + this.scroll.scrollItemSize / 2;
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;
            String display = isFolder ? element.substring(0, element.length() - 1) : element;

            context.batcher.icon(isFolder ? Icons.FOLDER : Icons.FILE, isFolder ? FOLDER_ICON_COLOR : STAR_INACTIVE_COLOR, x + 10, centerY, 0.5F, 0.5F);

            String id = isFolder ? "" : this.idResolver.apply(element);
            boolean favorite = !isFolder && PresetCatalogUtils.isFavorite(BBSSettings.favoritePresets, this.scopeKey, id);
            int zones = this.canOverwrite ? 4 : 3;
            int rightReserve = scrollbar + 6;

            if (!isFolder && hover)
            {
                rightReserve += ACTION_ZONE_WIDTH * zones + 4;
            }
            else if (favorite)
            {
                rightReserve += ACTION_ZONE_WIDTH + 4;
            }

            int maxW = Math.max(0, this.area.w - 22 - rightReserve);
            String trimmed = context.batcher.getFont().limitToWidth(display, maxW);

            context.batcher.textShadow(trimmed, x + 22, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            if (isFolder)
            {
                return;
            }

            if (hover)
            {
                int zone = this.getActionZone(context.mouseX);
                int deleteX = rightEdge - ACTION_ZONE_WIDTH / 2;
                int renameX = deleteX - ACTION_ZONE_WIDTH;
                int nextX = renameX - ACTION_ZONE_WIDTH;

                context.batcher.icon(Icons.TRASH, zone == 0 ? Colors.NEGATIVE : STAR_INACTIVE_COLOR, deleteX, centerY, 0.5F, 0.5F);
                context.batcher.icon(Icons.EDIT, zone == 1 ? Colors.WHITE : STAR_INACTIVE_COLOR, renameX, centerY, 0.5F, 0.5F);

                if (this.canOverwrite)
                {
                    context.batcher.icon(Icons.SAVED, zone == 2 ? Colors.WHITE : STAR_INACTIVE_COLOR, nextX, centerY, 0.5F, 0.5F);
                    nextX -= ACTION_ZONE_WIDTH;
                }

                int starZone = this.canOverwrite ? 3 : 2;
                int starColor = favorite ? STAR_ACTIVE_COLOR : (zone == starZone ? Colors.WHITE : STAR_INACTIVE_COLOR);

                context.batcher.icon(Icons.FAVORITE, starColor, nextX, centerY, 0.5F, 0.5F);

                if (zone == 0)
                {
                    this.tooltip(UIKeys.GENERAL_REMOVE, Direction.TOP);
                    context.tooltip.set(context, this);
                }
                else if (zone == 1)
                {
                    this.tooltip(UIKeys.GENERAL_RENAME, Direction.TOP);
                    context.tooltip.set(context, this);
                }
                else if (zone == 2 && this.canOverwrite)
                {
                    this.tooltip(UIKeys.OVERLAYS_POSES_OVERWRITE, Direction.TOP);
                    context.tooltip.set(context, this);
                }
                else if (zone == starZone)
                {
                    this.tooltip(favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.TOP);
                    context.tooltip.set(context, this);
                }
            }
            else if (favorite)
            {
                context.batcher.icon(Icons.FAVORITE, STAR_ACTIVE_COLOR, rightEdge - ACTION_ZONE_WIDTH / 2, centerY, 0.5F, 0.5F);
            }
        }

        private int getActionZone(int mouseX)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int right = this.area.ex() - scrollbar;

            if (mouseX >= right)
            {
                return -1;
            }

            int zone = (right - mouseX) / ACTION_ZONE_WIDTH;
            int maxZones = this.canOverwrite ? 4 : 3;

            return zone >= 0 && zone < maxZones ? zone : -1;
        }
    }
}
