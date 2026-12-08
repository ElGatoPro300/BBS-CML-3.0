package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.ModelCatalog;
import mchorse.bbs_mod.cubic.model.ModelCatalog.Tab;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed model picker overlay with folder filter, persistent favorites, live 3D preview,
 * and model metadata (bone and animation counts).
 */
public class UIModelOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 38;
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    private final Consumer<String> callback;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton folderButton;
    private final UISearchList<String> searchList;
    private final FavoriteModelList modelList;
    private final UILabel emptyLabel;
    private final UIModelPreview preview;
    private final UIIcon resetCamera;
    private final UILabel selectedIdLabel;
    private final UILabel infoLabel;
    private final UIIcon favoriteButton;

    private List<String> allIds = new ArrayList<>();
    private Map<String, Integer> folderCounts = Map.of();

    private Tab activeTab = Tab.MODELS;
    private String selectedFolder = ModelCatalog.FOLDER_ALL;
    private String selectedId = "";

    public static UIModelOverlayPanel open(UIContext context, String currentModel, Consumer<String> callback)
    {
        UIModelOverlayPanel panel = new UIModelOverlayPanel(UIKeys.FORMS_EDITOR_MODEL_MODELS, callback);

        panel.setValue(currentModel);
        UIOverlay.addOverlay(context, panel, 0.62F, 0.72F);

        return panel;
    }

    public UIModelOverlayPanel(IKey title, Consumer<String> callback)
    {
        super(title);

        this.callback = callback;
        this.resizable(460, 280);

        UIIcon folderIcon = new UIIcon(Icons.FOLDER, (b) ->
        {
            File folder = BBSMod.getAssetsPath("models");

            folder.mkdirs();
            UIUtils.openFolder(folder);
        });
        UIIcon refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.refreshAll());

        folderIcon.tooltip(UIKeys.OVERLAYS_MODELS_OPEN_FOLDER, Direction.LEFT);
        refreshIcon.tooltip(UIKeys.OVERLAYS_MODELS_REFRESH, Direction.LEFT);
        this.icons.add(folderIcon, refreshIcon);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.47F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.47F, 3).y(TAB_BAR_HEIGHT + 8).w(0.53F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.folderButton = new UIButton(IKey.EMPTY, (b) -> this.openFolderMenu());
        this.folderButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.modelList = new FavoriteModelList(this::onSelectEntry, this::toggleFavorite);
        this.modelList.background();

        this.searchList = new UISearchList<>(this.modelList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.folderButton, this.searchList, this.emptyLabel);

        this.preview = new UIModelPreview();
        this.preview.relative(this.rightPane).xy(0, 0).w(1F).h(1F, -(FOOTER_HEIGHT + 4));

        this.resetCamera = new UIIcon(Icons.REFRESH, (b) -> this.preview.resetCamera());
        this.resetCamera.tooltip(UIKeys.OVERLAYS_MODELS_PREVIEW_RESET, Direction.LEFT);
        this.resetCamera.relative(this.preview).x(1F, -22).y(2).wh(20, 20);

        UIElement footer = new UIElement();

        footer.relative(this.rightPane).x(0).y(1F, -FOOTER_HEIGHT).w(1F).h(FOOTER_HEIGHT);

        this.selectedIdLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.selectedIdLabel.relative(footer).xy(4, 4).w(1F, -28).h(14);

        this.infoLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.infoLabel.relative(footer).xy(4, 20).w(1F, -28).h(14);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleFavorite(this.selectedId));
        this.favoriteButton.relative(footer).x(1F, -22).y(9).wh(20, 20);

        footer.add(this.selectedIdLabel, this.infoLabel, this.favoriteButton);
        this.rightPane.add(this.preview, this.resetCamera, footer);

        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.loadCatalog();
        this.switchTab(Tab.MODELS);
    }

    public UIModelOverlayPanel setValue(String value)
    {
        this.selectedId = value == null ? "" : value;
        this.selectedFolder = ModelCatalog.FOLDER_ALL;
        this.switchTab(Tab.MODELS);
        this.modelList.setCurrentScroll(this.selectedId);
        this.updateSelectionDetails(this.selectedId);

        return this;
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.MODELS, Icons.POSE, UIKeys.OVERLAYS_MODELS_TAB_ALL));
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
                boolean selected = UIModelOverlayPanel.this.activeTab == tab;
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
        this.allIds = new ArrayList<>(BBSModClient.getModels().getAvailableKeys());
        this.folderCounts = ModelCatalog.countFolders(this.allIds);

        if (!this.selectedFolder.isEmpty() && !this.folderCounts.containsKey(this.selectedFolder))
        {
            this.selectedFolder = ModelCatalog.FOLDER_ALL;
        }
    }

    private void refreshAll()
    {
        BBSModClient.getModels().reload();
        this.loadCatalog();
        this.switchTab(this.activeTab);
        this.updateSelectionDetails(this.selectedId);
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;

        boolean showFolder = tab == Tab.MODELS && !this.folderCounts.isEmpty();

        this.folderButton.setVisible(showFolder);

        if (showFolder)
        {
            this.searchList.relative(this.leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(1F, -(CONTROL_HEIGHT + 4));
        }
        else
        {
            this.searchList.relative(this.leftPane).xy(0, 0).w(1F).h(1F);
        }

        this.leftPane.resize();
        this.updateFolderLabel();
        this.populateList();
    }

    private void populateList()
    {
        List<String> items = this.activeTab == Tab.FAVORITES
            ? KeyFavorites.getSorted(BBSSettings.favoriteModels)
            : ModelCatalog.filterByFolder(this.allIds, this.selectedFolder);

        this.modelList.clear();
        this.modelList.add(items);
        this.modelList.sort();

        String query = this.searchList.search.getText();

        this.modelList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedId.isEmpty() && items.contains(this.selectedId))
        {
            this.modelList.setCurrentScroll(this.selectedId);
        }

        this.emptyLabel.setVisible(items.isEmpty());
        this.emptyLabel.label = this.activeTab == Tab.FAVORITES
            ? UIKeys.OVERLAYS_MODELS_EMPTY_FAVORITES
            : UIKeys.OVERLAYS_MODELS_EMPTY_ALL;
    }

    private void updateFolderLabel()
    {
        String current = this.selectedFolder.isEmpty()
            ? UIKeys.OVERLAYS_MODELS_FOLDER_ALL.get()
            : this.getFolderDisplayName(this.selectedFolder);

        this.folderButton.label = UIKeys.OVERLAYS_MODELS_FOLDER_LABEL.format(current);
    }

    private String getFolderDisplayName(String folder)
    {
        return ModelCatalog.FOLDER_ROOT.equals(folder)
            ? UIKeys.OVERLAYS_MODELS_FOLDER_ROOT.get()
            : folder;
    }

    private void openFolderMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(
                UIKeys.OVERLAYS_MODELS_FOLDER_ALL.get(),
                this.allIds.size()
            );

            menu.action(Icons.FILTER, allLabel, this.selectedFolder.isEmpty(), () -> this.selectFolder(ModelCatalog.FOLDER_ALL));

            for (Map.Entry<String, Integer> entry : this.folderCounts.entrySet())
            {
                String folder = entry.getKey();
                IKey label = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(
                    this.getFolderDisplayName(folder),
                    entry.getValue()
                );

                menu.action(Icons.FOLDER, label, folder.equals(this.selectedFolder), () -> this.selectFolder(folder));
            }
        });
    }

    private void selectFolder(String folder)
    {
        this.selectedFolder = folder == null ? ModelCatalog.FOLDER_ALL : folder;
        this.updateFolderLabel();
        this.populateList();
    }

    private void onSelectEntry(List<String> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        String id = list.get(0);

        this.selectedId = id;
        this.updateSelectionDetails(id);

        if (this.callback != null)
        {
            this.callback.accept(id);
        }
    }

    private void toggleFavorite(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        KeyFavorites.toggle(BBSSettings.favoriteModels, id);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void updateSelectionDetails(String id)
    {
        this.preview.setModel(id);
        this.selectedIdLabel.label = IKey.constant(id == null ? "" : id);
        this.updateFavoriteButton();

        ModelInstance instance = id == null || id.isEmpty() ? null : BBSModClient.getModels().getModel(id);

        if (instance == null || instance.model == null)
        {
            this.infoLabel.label = IKey.EMPTY;

            return;
        }

        int bones = instance.model.getAllGroupKeys().size();
        int animations = instance.animations == null ? 0 : instance.animations.animations.size();

        this.infoLabel.label = UIKeys.OVERLAYS_MODELS_INFO.format(bones, animations);
    }

    private void updateFavoriteButton()
    {
        boolean hasSelection = this.selectedId != null && !this.selectedId.isEmpty();

        this.favoriteButton.setEnabled(hasSelection);

        if (!hasSelection)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteModels, this.selectedId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    private static final class FavoriteModelList extends UIStringList
    {
        private final Consumer<String> onToggleFavorite;

        private FavoriteModelList(Consumer<List<String>> callback, Consumer<String> onToggleFavorite)
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.scroll.scrollSpeed *= 2;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsideStarZone(context.mouseX))
            {
                String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null && this.onToggleFavorite != null)
                {
                    this.onToggleFavorite.accept(clicked);

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            int maxW = Math.max(0, this.area.w - STAR_ZONE_WIDTH - 10);
            String trimmed = context.batcher.getFont().limitToWidth(element, maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteModels, element);

            if (favorite || hover || selected)
            {
                int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
                int starX = x + this.area.w - scrollbar - STAR_ZONE_WIDTH / 2;
                int starY = y + this.scroll.scrollItemSize / 2;
                boolean starHover = hover && this.isInsideStarZone(context.mouseX);
                int color = favorite ? STAR_ACTIVE_COLOR : (starHover ? Colors.WHITE : STAR_INACTIVE_COLOR);

                context.batcher.icon(Icons.FAVORITE, color, starX, starY, 0.5F, 0.5F);
            }
        }

        private boolean isInsideStarZone(int mouseX)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int right = this.area.ex() - scrollbar;

            return mouseX >= right - STAR_ZONE_WIDTH && mouseX < right;
        }
    }
}
