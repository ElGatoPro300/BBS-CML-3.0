package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PosePresetUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * Horizontal scrollable category chip bar for saved poses, with optional "+" create
 * button, right-click rename/delete actions, and shared category-assignment menus.
 */
public final class PoseCategoryBar extends UIElement
{
    public static final int BAR_HEIGHT = 20;
    private static final int ADD_BUTTON_WIDTH = 20;
    private static final int CHIP_PAD_X = 12;

    private final UIScrollView scroll;
    private final UIIcon addButton;
    private final boolean editable;

    private final Consumer<String> onSelectFilter;
    private final Runnable onRequestCreate;
    private final Consumer<String> onRequestRename;
    private final Consumer<String> onRequestDelete;

    private final List<CategoryChip> chips = new ArrayList<>();
    private String activeFilter = PosePresetUtils.FILTER_ALL;
    private boolean widthsMeasured;

    public PoseCategoryBar(
        boolean editable,
        Consumer<String> onSelectFilter,
        Runnable onRequestCreate,
        Consumer<String> onRequestRename,
        Consumer<String> onRequestDelete
    )
    {
        this.editable = editable;
        this.onSelectFilter = onSelectFilter;
        this.onRequestCreate = onRequestCreate;
        this.onRequestRename = onRequestRename;
        this.onRequestDelete = onRequestDelete;

        this.scroll = new UIScrollView(ScrollDirection.HORIZONTAL);
        this.scroll.scroll.scrollSpeed = 24;
        this.scroll.scroll.noScrollbar();
        this.scroll.column(4).scroll();

        if (editable)
        {
            this.scroll.relative(this).xy(0, 0).w(1F, -(ADD_BUTTON_WIDTH + 4)).h(BAR_HEIGHT);

            this.addButton = new UIIcon(Icons.ADD, (b) ->
            {
                if (this.onRequestCreate != null)
                {
                    this.onRequestCreate.run();
                }
            });
            this.addButton.tooltip(UIKeys.OVERLAYS_POSES_CATEGORY_ADD, Direction.LEFT);
            this.addButton.relative(this).x(1F, -ADD_BUTTON_WIDTH).y(0).wh(ADD_BUTTON_WIDTH, BAR_HEIGHT);
            this.add(this.scroll, this.addButton);
        }
        else
        {
            this.scroll.relative(this).xy(0, 0).w(1F).h(BAR_HEIGHT);
            this.addButton = null;
            this.add(this.scroll);
        }
    }

    public String getActiveFilter()
    {
        return this.activeFilter;
    }

    public void setActiveFilter(String filter)
    {
        this.activeFilter = filter == null ? PosePresetUtils.FILTER_ALL : filter;
    }

    public void rebuild(List<String> categories, ToIntFunction<String> countProvider)
    {
        this.scroll.removeAll();
        this.chips.clear();
        this.widthsMeasured = false;

        int allCount = countProvider == null ? 0 : countProvider.applyAsInt(PosePresetUtils.FILTER_ALL);

        this.addChip(PosePresetUtils.FILTER_ALL, UIKeys.OVERLAYS_POSES_CATEGORY_ALL.get(), allCount, -1, false);

        if (categories != null && !categories.isEmpty())
        {
            int uncatCount = countProvider == null ? 0 : countProvider.applyAsInt(PosePresetUtils.FILTER_UNCATEGORIZED);

            this.addChip(PosePresetUtils.FILTER_UNCATEGORIZED, UIKeys.OVERLAYS_POSES_CATEGORY_UNCATEGORIZED.get(), uncatCount, 0x8F9BB3, false);

            for (String category : categories)
            {
                int count = countProvider == null ? 0 : countProvider.applyAsInt(category);

                this.addChip(category, category, count, PosePresetUtils.colorForCategory(category), true);
            }
        }

        this.measureChipWidths(this.getContext());
        this.scroll.resize();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.measureChipWidths(this.getContext());
        this.scroll.resize();
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.widthsMeasured && context != null)
        {
            this.measureChipWidths(context);
            this.scroll.resize();
        }

        super.render(context);
    }

    private void addChip(String filterKey, String label, int count, int customColor, boolean customCategory)
    {
        CategoryChip chip = new CategoryChip(filterKey, label, count, customColor, customCategory);

        this.chips.add(chip);
        this.scroll.add(chip);
    }

    private void measureChipWidths(UIContext context)
    {
        FontRenderer font = context != null && context.batcher != null ? context.batcher.getFont() : null;

        for (CategoryChip chip : this.chips)
        {
            String text = chip.displayText();
            int textW = font != null ? font.getWidth(text) : text.length() * 6;
            int width = Math.max(36, Math.min(160, textW + CHIP_PAD_X + (chip.customCategory ? 6 : 0)));

            chip.wh(width, BAR_HEIGHT);
        }

        this.widthsMeasured = font != null;
    }

    public static void promptCreateCategory(UIContext context, Consumer<String> onCreated)
    {
        if (context == null)
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.OVERLAYS_POSES_CATEGORY_ADD,
            UIKeys.OVERLAYS_POSES_CATEGORY_ADD_DESCRIPTION,
            (str) ->
            {
                String normalized = PosePresetUtils.normalizeCategory(str);

                if (!normalized.isEmpty() && onCreated != null)
                {
                    onCreated.accept(normalized);
                }
            }
        );

        UIOverlay.addOverlay(context, panel);
    }

    public static void promptRenameCategory(UIContext context, String oldName, Consumer<String> onRenamed)
    {
        if (context == null || oldName == null || oldName.isEmpty())
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.OVERLAYS_POSES_CATEGORY_RENAME,
            UIKeys.OVERLAYS_POSES_CATEGORY_RENAME_DESCRIPTION.format(oldName),
            (str) ->
            {
                String normalized = PosePresetUtils.normalizeCategory(str);

                if (!normalized.isEmpty() && !normalized.equals(oldName) && onRenamed != null)
                {
                    onRenamed.accept(normalized);
                }
            }
        );

        panel.text.setText(oldName);
        UIOverlay.addOverlay(context, panel);
    }

    public static void promptDeleteCategory(UIContext context, String category, int affectedCount, Runnable onConfirm)
    {
        if (context == null || category == null || category.isEmpty())
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.OVERLAYS_POSES_CATEGORY_DELETE,
            UIKeys.OVERLAYS_POSES_CATEGORY_DELETE_DESCRIPTION.format(category, affectedCount),
            (confirm) ->
            {
                if (confirm && onConfirm != null)
                {
                    onConfirm.run();
                }
            }
        );

        UIOverlay.addOverlay(context, panel);
    }

    public static void openAssignCategoryMenu(
        UIContext context,
        List<String> categories,
        String currentCategory,
        Consumer<String> onAssign,
        Runnable onCreateAndAssign
    )
    {
        if (context == null)
        {
            return;
        }

        String current = PosePresetUtils.normalizeCategory(currentCategory);
        ContextMenuManager menu = new ContextMenuManager();

        menu.action(
            current.isEmpty() ? Icons.CHECKMARK : Icons.CLOSE,
            UIKeys.OVERLAYS_POSES_CATEGORY_UNCATEGORIZED,
            () ->
            {
                if (onAssign != null)
                {
                    onAssign.accept("");
                }
            }
        );

        if (categories != null)
        {
            for (String category : categories)
            {
                boolean selected = category.equals(current);

                menu.action(
                    selected ? Icons.CHECKMARK : Icons.FOLDER,
                    IKey.constant(category),
                    PosePresetUtils.colorForCategory(category),
                    () ->
                    {
                        if (onAssign != null)
                        {
                            onAssign.accept(category);
                        }
                    }
                );
            }
        }

        if (onCreateAndAssign != null)
        {
            menu.action(Icons.ADD, UIKeys.OVERLAYS_POSES_CATEGORY_NEW_AND_ASSIGN, onCreateAndAssign);
        }

        context.replaceContextMenu(menu.create());
    }

    private final class CategoryChip extends UIButton
    {
        private final String filterKey;
        private final String rawLabel;
        private final int count;
        private final int customColor;
        private final boolean customCategory;

        private CategoryChip(String filterKey, String rawLabel, int count, int customColor, boolean customCategory)
        {
            super(IKey.constant(rawLabel), (b) ->
            {
                PoseCategoryBar.this.activeFilter = filterKey;

                if (PoseCategoryBar.this.onSelectFilter != null)
                {
                    PoseCategoryBar.this.onSelectFilter.accept(filterKey);
                }
            });

            this.filterKey = filterKey;
            this.rawLabel = rawLabel;
            this.count = count;
            this.customColor = customColor;
            this.customCategory = customCategory;

            if (customCategory && PoseCategoryBar.this.editable)
            {
                this.context((menu) ->
                {
                    menu.action(Icons.EDIT, UIKeys.OVERLAYS_POSES_CATEGORY_RENAME, () ->
                    {
                        if (PoseCategoryBar.this.onRequestRename != null)
                        {
                            PoseCategoryBar.this.onRequestRename.accept(this.filterKey);
                        }
                    });
                    menu.action(Icons.TRASH, UIKeys.OVERLAYS_POSES_CATEGORY_DELETE, Colors.NEGATIVE, () ->
                    {
                        if (PoseCategoryBar.this.onRequestDelete != null)
                        {
                            PoseCategoryBar.this.onRequestDelete.accept(this.filterKey);
                        }
                    });
                });
            }
        }

        private String displayText()
        {
            return this.rawLabel + " (" + this.count + ")";
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            boolean active = this.filterKey.equals(PoseCategoryBar.this.activeFilter);
            boolean hover = this.area.isInside(context);
            int accent = this.customColor >= 0
                ? (Colors.A100 | this.customColor)
                : (Colors.A100 | BBSSettings.primaryColor.get());
            int bg = active ? Colors.setA(accent, 0.30F) : (hover ? 0x28ffffff : 0x1a000000);
            int border = active ? Colors.setA(accent, 0.85F) : 0x26ffffff;

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

            if (active)
            {
                context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), accent);
            }
            else if (this.customCategory)
            {
                context.batcher.box(this.area.x, this.area.y + 3, this.area.x + 2, this.area.ey() - 3, accent);
            }

            FontRenderer font = context.batcher.getFont();
            int padLeft = this.customCategory ? 7 : 6;
            int maxW = Math.max(12, this.area.w - padLeft - 5);
            String text = font.limitToWidth(this.displayText(), maxW);

            context.batcher.textShadow(
                text,
                this.area.x + padLeft,
                this.area.my() - font.getHeight() / 2,
                active || hover ? Colors.WHITE : Colors.LIGHTER_GRAY
            );
        }
    }
}
