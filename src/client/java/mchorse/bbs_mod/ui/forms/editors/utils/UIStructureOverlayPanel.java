package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.structure.StructureCatalog;
import mchorse.bbs_mod.forms.structure.StructureCatalog.Tab;
import mchorse.bbs_mod.forms.structure.StructureFavorites;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.util.math.Vec3i;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed modal overlay for browsing and selecting custom/world, built-in Minecraft/datapack,
 * and favorite structure templates with category filtering and an interactive 3D preview.
 */
public class UIStructureOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CATEGORY_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 38;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;

    private final Consumer<String> callback;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton categoryButton;
    private final UISearchList<String> searchList;
    private final UIStructureList structureList;
    private final UILabel emptyLabel;
    private final UIStructurePreview preview;
    private final UIIcon resetCamera;
    private final UILabel selectedIdLabel;
    private final UILabel infoLabel;
    private final UIIcon favoriteButton;

    private List<String> customIds = new ArrayList<>();
    private List<String> minecraftIds = new ArrayList<>();
    private Map<String, Integer> minecraftCategories = Map.of();

    private Tab activeTab = Tab.CUSTOM;
    private String selectedCategory = StructureCatalog.CATEGORY_ALL;
    private String selectedId = "";

    public UIStructureOverlayPanel(IKey title, Consumer<String> callback)
    {
        super(title);

        this.callback = callback;
        this.resizable(460, 280);

        UIIcon refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.refreshAll());

        refreshIcon.tooltip(UIKeys.FORMS_EDITORS_STRUCTURE_RELOAD, Direction.LEFT);
        this.icons.add(refreshIcon);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.47F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.47F, 3).y(TAB_BAR_HEIGHT + 8).w(0.53F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.categoryButton = new UIButton(IKey.EMPTY, (b) -> this.openCategoryMenu());
        this.categoryButton.relative(this.leftPane).xy(0, 0).w(1F).h(CATEGORY_HEIGHT);

        this.structureList = new UIStructureList(this::onSelectEntry);
        this.structureList.background();
        this.structureList.onToggleFavorite(this::toggleFavorite);

        this.searchList = new UISearchList<>(this.structureList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.categoryButton, this.searchList, this.emptyLabel);

        this.preview = new UIStructurePreview();
        this.preview.relative(this.rightPane).xy(0, 0).w(1F).h(1F, -(FOOTER_HEIGHT + 4));

        this.resetCamera = new UIIcon(Icons.REFRESH, (b) -> this.preview.resetCamera());
        this.resetCamera.tooltip(UIKeys.FORMS_EDITORS_STRUCTURE_PREVIEW_RESET, Direction.LEFT);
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

        this.loadCatalogs();
        this.switchTab(Tab.CUSTOM);
    }

    public UIStructureOverlayPanel setValue(String value)
    {
        this.selectedId = value == null ? "" : value;

        Tab targetTab = StructureCatalog.resolveInitialTab(this.selectedId, this.customIds, this.minecraftIds);

        this.selectedCategory = StructureCatalog.CATEGORY_ALL;
        this.switchTab(targetTab);
        this.structureList.setCurrentScroll(this.selectedId);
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

        strip.addTab(this.createTabButton(Tab.CUSTOM, Icons.FOLDER, UIKeys.FORMS_EDITORS_STRUCTURE_TAB_CUSTOM));
        strip.addTab(this.createTabButton(Tab.MINECRAFT, Icons.BLOCK, UIKeys.FORMS_EDITORS_STRUCTURE_TAB_MINECRAFT));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.FORMS_EDITORS_STRUCTURE_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIStructureOverlayPanel.this.activeTab == tab;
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
        this.customIds = StructureManager.getStructureIds();
        this.minecraftIds = StructureManager.getMinecraftStructureIds();
        this.minecraftCategories = StructureCatalog.countCategories(this.minecraftIds);
    }

    private void refreshAll()
    {
        StructureManager.reload();
        this.loadCatalogs();
        this.populateList();
        this.updateSelectionDetails(this.selectedId);
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;

        boolean showCategory = tab == Tab.MINECRAFT && !this.minecraftCategories.isEmpty();

        this.categoryButton.setVisible(showCategory);

        if (showCategory)
        {
            this.searchList.relative(this.leftPane).xy(0, CATEGORY_HEIGHT + 4).w(1F).h(1F, -(CATEGORY_HEIGHT + 4));
        }
        else
        {
            this.searchList.relative(this.leftPane).xy(0, 0).w(1F).h(1F);
        }

        this.leftPane.resize();
        this.updateCategoryLabel();
        this.populateList();
    }

    private void populateList()
    {
        List<String> items;

        if (this.activeTab == Tab.MINECRAFT)
        {
            items = StructureCatalog.filterByCategory(this.minecraftIds, this.selectedCategory);
        }
        else if (this.activeTab == Tab.FAVORITES)
        {
            items = StructureFavorites.getSorted();
        }
        else
        {
            items = this.customIds;
        }

        this.structureList.setStripVanillaPrefix(this.activeTab == Tab.MINECRAFT);
        this.structureList.clear();
        this.structureList.add(items);
        this.structureList.sort();

        String query = this.searchList.search.getText();

        this.structureList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedId.isEmpty() && items.contains(this.selectedId))
        {
            this.structureList.setCurrentScroll(this.selectedId);
        }

        this.updateEmptyState(items.isEmpty());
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
            this.emptyLabel.label = UIKeys.FORMS_EDITORS_STRUCTURE_EMPTY_MINECRAFT;
        }
        else if (this.activeTab == Tab.FAVORITES)
        {
            this.emptyLabel.label = UIKeys.FORMS_EDITORS_STRUCTURE_EMPTY_FAVORITES;
        }
        else
        {
            this.emptyLabel.label = UIKeys.FORMS_EDITORS_STRUCTURE_EMPTY_CUSTOM;
        }
    }

    private void updateCategoryLabel()
    {
        String current = this.selectedCategory.isEmpty()
            ? UIKeys.FORMS_EDITORS_STRUCTURE_CATEGORY_ALL.get()
            : StructureCatalog.formatCategoryLabel(this.selectedCategory);

        this.categoryButton.label = UIKeys.FORMS_EDITORS_STRUCTURE_CATEGORY_LABEL.format(current);
    }

    private void openCategoryMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.FORMS_EDITORS_STRUCTURE_CATEGORY_COUNT.format(
                UIKeys.FORMS_EDITORS_STRUCTURE_CATEGORY_ALL.get(),
                this.minecraftIds.size()
            );

            menu.action(
                Icons.FILTER,
                allLabel,
                this.selectedCategory.isEmpty(),
                () -> this.selectCategory(StructureCatalog.CATEGORY_ALL)
            );

            for (Map.Entry<String, Integer> entry : this.minecraftCategories.entrySet())
            {
                String category = entry.getKey();
                int count = entry.getValue();
                IKey label = UIKeys.FORMS_EDITORS_STRUCTURE_CATEGORY_COUNT.format(
                    StructureCatalog.formatCategoryLabel(category),
                    count
                );

                menu.action(
                    Icons.FOLDER,
                    label,
                    category.equals(this.selectedCategory),
                    () -> this.selectCategory(category)
                );
            }
        });
    }

    private void selectCategory(String category)
    {
        this.selectedCategory = category == null ? StructureCatalog.CATEGORY_ALL : category;
        this.updateCategoryLabel();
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

        StructureFavorites.toggle(id);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void updateSelectionDetails(String id)
    {
        this.preview.setStructure(id);
        this.selectedIdLabel.label = IKey.constant(id == null ? "" : id);
        this.updateFavoriteButton();

        StructureRenderData data = id == null || id.isEmpty() ? null : StructureManager.get(id);

        if (data == null)
        {
            this.infoLabel.label = IKey.EMPTY;

            return;
        }

        Vec3i size = data.size;
        int palettes = data.getPaletteCount();

        if (palettes > 1)
        {
            this.infoLabel.label = UIKeys.FORMS_EDITORS_STRUCTURE_INFO_PALETTES.format(
                size.getX(), size.getY(), size.getZ(), data.getBlockCount(), palettes
            );
        }
        else
        {
            this.infoLabel.label = UIKeys.FORMS_EDITORS_STRUCTURE_INFO.format(
                size.getX(), size.getY(), size.getZ(), data.getBlockCount()
            );
        }
    }

    private void updateFavoriteButton()
    {
        boolean hasSelection = this.selectedId != null && !this.selectedId.isEmpty();

        this.favoriteButton.setEnabled(hasSelection);

        if (!hasSelection)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.FORMS_EDITORS_STRUCTURE_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = StructureFavorites.isFavorite(this.selectedId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.FORMS_EDITORS_STRUCTURE_FAVORITE_REMOVE : UIKeys.FORMS_EDITORS_STRUCTURE_FAVORITE_ADD,
            Direction.LEFT
        );
    }
}
