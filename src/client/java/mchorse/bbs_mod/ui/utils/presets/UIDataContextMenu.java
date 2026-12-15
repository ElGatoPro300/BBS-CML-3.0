package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.PoseCategoryBar;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.PosePresetUtils;
import mchorse.bbs_mod.utils.presets.DataManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Compact quick-preset context panel used for Poses, Shape Keys, IK, and Physics presets.
 * Features a framed 3.0 layout, optional All/Favorites tabs for poses, and inline hover
 * actions (favorite, rename, delete) directly on each preset row.
 */
public class UIDataContextMenu extends UIContextMenu
{
    private static final int MIN_WIDTH = 224;
    private static final int PADDING = 6;
    private static final int HEADER_HEIGHT = 20;
    private static final int TAB_BAR_HEIGHT = 20;
    private static final int ACTION_ZONE_WIDTH = 18;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    public UIElement row;
    public UIIcon copy;
    public UIIcon paste;
    public UIIcon reset;
    public UIIcon save;

    public UISearchList<String> entries;

    private final DataManager manager;
    private final String group;
    private final Supplier<MapType> supplier;
    private final Consumer<MapType> callback;
    private final boolean poseMode;

    private MapType data;
    private String copyGroup = "_CopyPose";
    private boolean favoritesOnly;

    private UIElement divider;
    private UITabStrip tabs;
    private PoseCategoryBar categoryBar;
    private UILabel emptyLabel;
    private boolean hasCategories;

    public UIDataContextMenu(DataManager manager, String group, Supplier<MapType> supplier, Consumer<MapType> callback)
    {
        this.manager = manager;
        this.group = group == null ? "" : group;
        this.supplier = supplier;
        this.callback = callback;
        this.poseMode = manager == PoseManager.INSTANCE;
        this.data = this.manager.getData(this.group);

        this.copy = new UIIcon(Icons.COPY, (b) -> Window.setClipboard(this.supplier.get(), this.copyGroup));
        this.copy.tooltip(UIKeys.POSE_CONTEXT_COPY, Direction.TOP);
        this.paste = new UIIcon(Icons.PASTE, (b) ->
        {
            MapType clipboard = Window.getClipboardMap(this.copyGroup);

            if (clipboard != null)
            {
                this.send(clipboard);
            }
        });
        this.paste.tooltip(UIKeys.POSE_CONTEXT_PASTE, Direction.TOP);
        this.reset = new UIIcon(Icons.REFRESH, (b) -> this.send(new MapType()));
        this.reset.tooltip(UIKeys.POSE_CONTEXT_RESET, Direction.TOP);
        this.save = new UIIcon(Icons.SAVED, (b) -> this.saveCurrent());
        this.save.tooltip(UIKeys.POSE_CONTEXT_SAVE, Direction.TOP);

        PresetEntryList list = new PresetEntryList(
            (l) -> this.send(this.data.getMap(l.get(0))),
            this::toggleFavorite,
            this::promptRename,
            this::promptDelete,
            this::getBoneCount,
            this::getVisibleCategoryBadge,
            this.group,
            this.poseMode
        );

        list.background();
        list.context((menu) ->
        {
            String selected = list.getCurrentFirst();

            if (selected == null || selected.isEmpty())
            {
                return;
            }

            if (this.poseMode)
            {
                menu.action(Icons.FOLDER, UIKeys.OVERLAYS_POSES_CATEGORY_ASSIGN, () -> this.openAssignCategory(selected));
            }

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> this.promptRename(selected));
            menu.action(Icons.TRASH, UIKeys.GENERAL_REMOVE, Colors.NEGATIVE, () -> this.promptDelete(selected));
        });

        this.entries = new UISearchList<>(list);
        this.entries.search.filename();
        this.entries.search.placeholder(UIKeys.POSE_CONTEXT_NAME);

        this.row = UI.row(4, this.copy, this.paste, this.reset, this.save);
        this.row.relative(this).xy(PADDING, 5).w(1F, -PADDING * 2).h(HEADER_HEIGHT);

        this.divider = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x33ffffff);
            }
        };
        this.divider.relative(this).xy(PADDING, 28).w(1F, -PADDING * 2).h(1);

        int bodyY = 32;

        if (this.poseMode)
        {
            this.tabs = this.buildTabStrip();
            this.tabs.relative(this).xy(PADDING, bodyY).w(1F, -PADDING * 2).h(TAB_BAR_HEIGHT);
            bodyY += TAB_BAR_HEIGHT + 4;

            this.categoryBar = new PoseCategoryBar(false, (filter) -> this.fillPoses(), null, null, null);
            this.categoryBar.relative(this).xy(PADDING, bodyY).w(1F, -PADDING * 2).h(PoseCategoryBar.BAR_HEIGHT);
        }

        this.entries.relative(this).xy(PADDING, bodyY).w(1F, -PADDING * 2).hTo(this.area, 1F, -PADDING);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.entries.list).xy(6, 0).w(1F, -12).h(1F);

        this.add(this.row, this.divider);

        if (this.tabs != null)
        {
            this.add(this.tabs, this.categoryBar);
        }

        this.add(this.entries, this.emptyLabel);
        this.fillPoses();
    }

    public UIDataContextMenu tooltips(String copyGroup, IKey copy, IKey paste, IKey reset, IKey save, IKey name)
    {
        this.copyGroup = copyGroup;
        this.copy.tooltip(copy, Direction.TOP);
        this.paste.tooltip(paste, Direction.TOP);
        this.reset.tooltip(reset, Direction.TOP);
        this.save.tooltip(save, Direction.TOP);
        this.entries.search.placeholder(name);

        return this;
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.favoritesOnly ? 1 : 0);
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(false, Icons.POSE, UIKeys.OVERLAYS_POSES_TAB_ALL));
        strip.addTab(this.createTabButton(true, Icons.FAVORITE, UIKeys.OVERLAYS_MODELS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(boolean favorites, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) ->
        {
            this.favoritesOnly = favorites;
            this.fillPoses();
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIDataContextMenu.this.favoritesOnly == favorites;
                int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                if (selected || this.hover)
                {
                    this.area.render(context.batcher, selected
                        ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                        : Colors.A12);
                }

                context.batcher.box(this.area.ex() - 1, this.area.y + 3, this.area.ex(), this.area.ey() - 3, Colors.A12);

                String rawText = this.label.get();
                int iconSize = 12;
                int gap = 4;
                int maxTextW = Math.max(0, this.area.w - iconSize - gap - 6);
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

    private void saveCurrent()
    {
        String name = this.entries.search.getText().trim();

        if (name.isEmpty())
        {
            return;
        }

        if (this.manager.hasData(this.group, name))
        {
            UIContext context = this.getContext();

            if (context == null)
            {
                return;
            }

            UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
                UIKeys.OVERLAYS_POSES_OVERWRITE_TITLE,
                UIKeys.OVERLAYS_POSES_OVERWRITE_DESCRIPTION.format(name),
                (confirm) ->
                {
                    if (confirm)
                    {
                        this.commitSave(name);
                    }
                }
            );

            UIOverlay.addOverlay(context, panel);

            return;
        }

        this.commitSave(name);
    }

    private void commitSave(String name)
    {
        MapType toSave = this.supplier.get();

        if (this.poseMode)
        {
            String category = this.data.has(name)
                ? PosePresetUtils.getCategory(this.data.getMap(name))
                : this.getActiveCustomCategory();

            toSave = PosePresetUtils.withCategory(toSave, category);
        }

        this.manager.saveData(this.group, name, toSave);
        this.data = this.manager.getData(this.group);
        this.entries.search.setText("");
        this.fillPoses();
    }

    private String getActiveCustomCategory()
    {
        if (this.categoryBar == null)
        {
            return "";
        }

        String filter = this.categoryBar.getActiveFilter();

        if (PosePresetUtils.FILTER_ALL.equals(filter) || PosePresetUtils.FILTER_UNCATEGORIZED.equals(filter))
        {
            return "";
        }

        return filter;
    }

    private void openAssignCategory(String name)
    {
        if (!this.poseMode || name == null || name.isEmpty() || !this.data.has(name))
        {
            return;
        }

        UIContext context = this.getContext();
        List<String> categories = PosePresetUtils.collectCategories(this.data, BBSSettings.poseCategories, this.group);
        String current = PosePresetUtils.getCategory(this.data.getMap(name));

        PoseCategoryBar.openAssignCategoryMenu(
            context,
            categories,
            current,
            (category) -> this.assignPoseCategory(name, category),
            () -> PoseCategoryBar.promptCreateCategory(context, (category) ->
            {
                PosePresetUtils.addStoredCategory(BBSSettings.poseCategories, this.group, category);
                this.assignPoseCategory(name, category);
            })
        );
    }

    private void assignPoseCategory(String name, String category)
    {
        if (!this.poseMode || name == null || name.isEmpty() || !this.data.has(name))
        {
            return;
        }

        MapType updated = PosePresetUtils.withCategory(this.data.getMap(name), category);

        this.manager.saveData(this.group, name, updated);
        this.data = this.manager.getData(this.group);
        this.fillPoses();
    }

    private String getVisibleCategoryBadge(String name)
    {
        if (!this.poseMode || this.categoryBar == null
            || !PosePresetUtils.FILTER_ALL.equals(this.categoryBar.getActiveFilter())
            || name == null || !this.data.has(name))
        {
            return "";
        }

        return PosePresetUtils.getCategory(this.data.getMap(name));
    }

    private void send(MapType map)
    {
        if (this.callback != null)
        {
            this.callback.accept(map);
        }
    }

    private void fillPoses()
    {
        List<String> keys = new ArrayList<>(this.data.keys());
        List<String> tabKeys = this.poseMode && this.favoritesOnly
            ? PosePresetUtils.filterFavorites(BBSSettings.favoritePoses, this.group, keys)
            : keys;
        List<String> visible = tabKeys;
        String activeFilter = PosePresetUtils.FILTER_ALL;

        if (this.poseMode && this.categoryBar != null)
        {
            List<String> categories = PosePresetUtils.collectCategories(this.data, BBSSettings.poseCategories, this.group);

            this.hasCategories = !categories.isEmpty();
            this.categoryBar.setVisible(this.hasCategories);
            activeFilter = this.categoryBar.getActiveFilter();

            if (!this.hasCategories
                || (!PosePresetUtils.FILTER_ALL.equals(activeFilter)
                    && !PosePresetUtils.FILTER_UNCATEGORIZED.equals(activeFilter)
                    && !categories.contains(activeFilter)))
            {
                activeFilter = PosePresetUtils.FILTER_ALL;
                this.categoryBar.setActiveFilter(activeFilter);
            }

            if (this.hasCategories)
            {
                this.categoryBar.rebuild(categories, (cat) -> PosePresetUtils.countInCategory(this.data, tabKeys, cat));
            }

            int entriesY = 32 + TAB_BAR_HEIGHT + 4 + (this.hasCategories ? PoseCategoryBar.BAR_HEIGHT + 4 : 0);

            this.entries.relative(this).xy(PADDING, entriesY).w(1F, -PADDING * 2).hTo(this.area, 1F, -PADDING);
            this.resize();
            visible = PosePresetUtils.filterByCategory(this.data, tabKeys, activeFilter);
        }

        this.entries.list.clear();
        this.entries.list.add(visible);
        this.entries.list.sort();

        String query = this.entries.search.getText();

        this.entries.list.filter("");

        if (!query.isEmpty())
        {
            this.entries.filter(query, false);
        }

        this.emptyLabel.setVisible(visible.isEmpty());
        this.emptyLabel.label = !PosePresetUtils.FILTER_ALL.equals(activeFilter)
            ? UIKeys.OVERLAYS_POSES_EMPTY_CATEGORY
            : (this.poseMode && this.favoritesOnly ? UIKeys.OVERLAYS_POSES_EMPTY_FAVORITES : UIKeys.OVERLAYS_POSES_EMPTY_ALL);
    }

    private void toggleFavorite(String name)
    {
        if (!this.poseMode || name == null || name.isEmpty())
        {
            return;
        }

        PosePresetUtils.toggleFavorite(BBSSettings.favoritePoses, this.group, name);

        if (this.favoritesOnly)
        {
            this.fillPoses();
        }
    }

    private int getBoneCount(String name)
    {
        if (!this.poseMode || name == null || name.isEmpty() || !this.data.has(name))
        {
            return 0;
        }

        return PosePresetUtils.countModifiedBones(this.data.getMap(name));
    }

    private void promptRename(String oldName)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.OVERLAYS_POSES_RENAME_TITLE,
            UIKeys.OVERLAYS_POSES_RENAME_DESCRIPTION.format(oldName),
            (str) ->
            {
                String newName = str == null ? "" : str.trim();

                if (!newName.isEmpty() && this.manager.renameData(this.group, oldName, newName))
                {
                    if (this.poseMode)
                    {
                        PosePresetUtils.renameFavorite(BBSSettings.favoritePoses, this.group, oldName, newName);
                    }

                    this.data = this.manager.getData(this.group);
                    this.fillPoses();
                }
            }
        );

        panel.text.filename();
        panel.text.setText(oldName);
        UIOverlay.addOverlay(context, panel);
    }

    private void promptDelete(String name)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.OVERLAYS_POSES_DELETE_TITLE,
            UIKeys.OVERLAYS_POSES_DELETE_DESCRIPTION.format(name),
            (confirm) ->
            {
                if (confirm && this.manager.deleteData(this.group, name))
                {
                    if (this.poseMode)
                    {
                        PosePresetUtils.removeFavorite(BBSSettings.favoritePoses, this.group, name);
                    }

                    this.data = this.manager.getData(this.group);
                    this.fillPoses();
                }
            }
        );

        UIOverlay.addOverlay(context, panel);
    }

    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public void setMouse(UIContext context)
    {
        int size = this.row.getChildren().size();
        int toolbarWidth = PADDING * 2 + size * 22 + Math.max(0, size - 1) * 4;
        int w = Math.max(MIN_WIDTH, toolbarWidth);
        int extraTabs = this.poseMode ? TAB_BAR_HEIGHT + 4 : 0;
        int extraCategories = this.poseMode && this.hasCategories ? PoseCategoryBar.BAR_HEIGHT + 4 : 0;
        int h = 32 + extraTabs + extraCategories + 20 + UIStringList.DEFAULT_HEIGHT * 10 + PADDING;

        this.xy(context.mouseX(), context.mouseY()).w(w).h(h).bounds(context.menu.overlay, 5);
    }

    private static final class PresetEntryList extends UIStringList
    {
        private final Consumer<String> onToggleFavorite;
        private final Consumer<String> onRename;
        private final Consumer<String> onDelete;
        private final ToIntFunction<String> boneCountProvider;
        private final Function<String, String> categoryProvider;
        private final String group;
        private final boolean poseMode;

        private PresetEntryList(
            Consumer<List<String>> callback,
            Consumer<String> onToggleFavorite,
            Consumer<String> onRename,
            Consumer<String> onDelete,
            ToIntFunction<String> boneCountProvider,
            Function<String, String> categoryProvider,
            String group,
            boolean poseMode
        )
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.onRename = onRename;
            this.onDelete = onDelete;
            this.boneCountProvider = boneCountProvider;
            this.categoryProvider = categoryProvider;
            this.group = group;
            this.poseMode = poseMode;
            this.scroll.scrollSpeed *= 2;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null)
                {
                    int zone = this.getActionZone(context.mouseX);

                    if (zone == 0)
                    {
                        this.onDelete.accept(clicked);

                        return true;
                    }
                    else if (zone == 1)
                    {
                        this.onRename.accept(clicked);

                        return true;
                    }
                    else if (zone == 2 && this.poseMode)
                    {
                        this.onToggleFavorite.accept(clicked);

                        return true;
                    }
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            if (!this.area.isInside(context))
            {
                this.tooltip = null;
            }

            super.render(context);
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int rightEdge = x + this.area.w - scrollbar;
            boolean favorite = this.poseMode && PosePresetUtils.isFavorite(BBSSettings.favoritePoses, this.group, element);

            int reservedRight = scrollbar + 6;

            if (hover)
            {
                reservedRight += ACTION_ZONE_WIDTH * (this.poseMode ? 3 : 2) + 4;
            }
            else if (this.poseMode)
            {
                String badge = "(" + this.boneCountProvider.applyAsInt(element) + ")";
                int badgeW = context.batcher.getFont().getWidth(badge);
                String cat = this.categoryProvider != null ? this.categoryProvider.apply(element) : "";
                int catW = cat != null && !cat.isEmpty()
                    ? context.batcher.getFont().getWidth(context.batcher.getFont().limitToWidth(cat, 48)) + 10
                    : 0;

                reservedRight += badgeW + catW + (favorite ? ACTION_ZONE_WIDTH : 0) + 6;
            }

            int maxW = Math.max(0, this.area.w - reservedRight - 6);
            String trimmed = context.batcher.getFont().limitToWidth(element, maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            int centerY = y + this.scroll.scrollItemSize / 2;

            if (hover)
            {
                int zone = this.getActionZone(context.mouseX);
                int deleteX = rightEdge - ACTION_ZONE_WIDTH / 2;
                int renameX = deleteX - ACTION_ZONE_WIDTH;
                int starX = renameX - ACTION_ZONE_WIDTH;

                context.batcher.icon(Icons.TRASH, zone == 0 ? Colors.NEGATIVE : STAR_INACTIVE_COLOR, deleteX, centerY, 0.5F, 0.5F);
                context.batcher.icon(Icons.EDIT, zone == 1 ? Colors.WHITE : STAR_INACTIVE_COLOR, renameX, centerY, 0.5F, 0.5F);

                if (this.poseMode)
                {
                    int starColor = favorite ? STAR_ACTIVE_COLOR : (zone == 2 ? Colors.WHITE : STAR_INACTIVE_COLOR);

                    context.batcher.icon(Icons.FAVORITE, starColor, starX, centerY, 0.5F, 0.5F);
                }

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
                else if (zone == 2 && this.poseMode)
                {
                    this.tooltip(favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.TOP);
                    context.tooltip.set(context, this);
                }
                else
                {
                    this.tooltip = null;
                }
            }
            else if (this.poseMode)
            {
                int badgeRight = rightEdge - 4;

                if (favorite)
                {
                    int starX = rightEdge - ACTION_ZONE_WIDTH / 2;

                    context.batcher.icon(Icons.FAVORITE, STAR_ACTIVE_COLOR, starX, centerY, 0.5F, 0.5F);
                    badgeRight = rightEdge - ACTION_ZONE_WIDTH - 2;
                }

                String badge = "(" + this.boneCountProvider.applyAsInt(element) + ")";
                int badgeW = context.batcher.getFont().getWidth(badge);
                int badgeX = badgeRight - badgeW;

                context.batcher.text(badge, badgeX, textY, Colors.LIGHTEST_GRAY);

                String cat = this.categoryProvider != null ? this.categoryProvider.apply(element) : "";

                if (cat != null && !cat.isEmpty())
                {
                    String catText = context.batcher.getFont().limitToWidth(cat, 48);
                    int catW = context.batcher.getFont().getWidth(catText) + 6;
                    int catX = badgeX - catW - 4;
                    int catY = y + (this.scroll.scrollItemSize - 11) / 2;
                    int catColor = Colors.A100 | PosePresetUtils.colorForCategory(cat);

                    context.batcher.box(catX, catY, catX + catW, catY + 11, Colors.setA(catColor, 0.24F));
                    context.batcher.outline(catX, catY, catX + catW, catY + 11, Colors.setA(catColor, 0.60F));
                    context.batcher.text(catText, catX + 3, catY + (11 - context.batcher.getFont().getHeight()) / 2, Colors.WHITE);
                }
            }
        }

        /**
         * Returns the inline action zone index from the right edge:
         * 0 = delete, 1 = rename, 2 = favorite (pose mode), -1 = none.
         */
        private int getActionZone(int mouseX)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int right = this.area.ex() - scrollbar;

            if (mouseX >= right)
            {
                return -1;
            }

            int offsetFromRight = right - mouseX;
            int zone = offsetFromRight / ACTION_ZONE_WIDTH;
            int maxZones = this.poseMode ? 3 : 2;

            return zone >= 0 && zone < maxZones ? zone : -1;
        }
    }
}
