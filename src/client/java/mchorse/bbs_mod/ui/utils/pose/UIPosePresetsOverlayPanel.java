package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.PosePresetUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Two-column saved poses browser with live 3D pose preview, favorites, search,
 * full CRUD (save, overwrite, rename, delete), and full or selected-bones apply.
 */
public class UIPosePresetsOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int RIGHT_FOOTER_HEIGHT = 86;
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;
    private static final long DOUBLE_CLICK_MS = 350L;
    private static final String COPY_GROUP = "_CopyPose";

    public enum Tab
    {
        ALL,
        FAVORITES
    }

    private final String group;
    private final Supplier<MapType> currentPoseSupplier;
    private final Supplier<List<String>> selectedBonesSupplier;
    private final Consumer<MapType> applyCallback;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UITextbox saveName;
    private final UIIcon saveButton;
    private final PoseCategoryBar categoryBar;
    private final UISearchList<String> searchList;
    private final PosePresetList presetList;
    private final UILabel emptyLabel;
    private final UIPosePreview preview;
    private final UIIcon resetCamera;
    private final UILabel selectedNameLabel;
    private final UILabel infoLabel;
    private final UIIcon categoryButton;
    private final UIIcon favoriteButton;
    private final UIButton applyButton;
    private final UIButton applySelectedButton;
    private final UIButton overwriteButton;
    private final UIButton renameButton;
    private final UIButton copyButton;
    private final UIButton deleteButton;

    private MapType data;
    private Tab activeTab = Tab.ALL;
    private String selectedName = "";
    private String lastClickName = "";
    private long lastClickTime;

    public static UIPosePresetsOverlayPanel open(
        UIContext context,
        String group,
        Form previewForm,
        Supplier<MapType> currentPoseSupplier,
        Supplier<List<String>> selectedBonesSupplier,
        Consumer<MapType> applyCallback
    )
    {
        UIPosePresetsOverlayPanel panel = new UIPosePresetsOverlayPanel(
            group, previewForm, currentPoseSupplier, selectedBonesSupplier, applyCallback
        );

        UIOverlay.addOverlay(context, panel, 0.64F, 0.72F);

        return panel;
    }

    public UIPosePresetsOverlayPanel(
        String group,
        Form previewForm,
        Supplier<MapType> currentPoseSupplier,
        Supplier<List<String>> selectedBonesSupplier,
        Consumer<MapType> applyCallback
    )
    {
        super(UIKeys.OVERLAYS_POSES_TITLE);

        this.group = group == null ? "" : group;
        this.currentPoseSupplier = currentPoseSupplier;
        this.selectedBonesSupplier = selectedBonesSupplier;
        this.applyCallback = applyCallback;
        this.data = PoseManager.INSTANCE.getData(this.group);
        this.resizable(480, 300);

        UIIcon folderIcon = new UIIcon(Icons.FOLDER, (b) -> this.openPosesFolder());
        UIIcon refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.reloadPoses());

        folderIcon.tooltip(UIKeys.OVERLAYS_POSES_OPEN_FOLDER, Direction.LEFT);
        refreshIcon.tooltip(UIKeys.OVERLAYS_POSES_REFRESH, Direction.LEFT);
        this.icons.add(folderIcon, refreshIcon);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.46F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.46F, 3).y(TAB_BAR_HEIGHT + 8).w(0.54F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        UIElement saveRow = new UIElement();

        saveRow.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.saveName = new UITextbox(128, null);
        this.saveName.filename();
        this.saveName.placeholder(UIKeys.OVERLAYS_POSES_SAVE_PLACEHOLDER);
        this.saveName.relative(saveRow).xy(0, 0).w(1F, -24).h(CONTROL_HEIGHT);

        this.saveButton = new UIIcon(Icons.SAVED, (b) -> this.saveNewPose());
        this.saveButton.tooltip(UIKeys.POSE_CONTEXT_SAVE, Direction.LEFT);
        this.saveButton.relative(saveRow).x(1F, -20).y(0).wh(20, CONTROL_HEIGHT);
        saveRow.add(this.saveName, this.saveButton);

        this.categoryBar = new PoseCategoryBar(
            true,
            this::selectCategory,
            this::promptCreateCategory,
            this::promptRenameCategory,
            this::promptDeleteCategory
        );
        this.categoryBar.relative(this.leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(PoseCategoryBar.BAR_HEIGHT);

        this.presetList = new PosePresetList(
            this::onSelectEntry,
            this::toggleFavorite,
            this::getBoneCount,
            this::getVisibleCategoryBadge,
            this.group
        );
        this.presetList.background();
        this.presetList.context((menu) ->
        {
            String target = this.presetList.getCurrentFirst();

            if (target == null || target.isEmpty())
            {
                return;
            }

            menu.action(Icons.DOWNLOAD, UIKeys.OVERLAYS_POSES_APPLY, () -> this.applyPreset(target, false));

            List<String> selectedBones = this.getSelectedBones();

            if (!selectedBones.isEmpty())
            {
                menu.action(
                    Icons.POSE,
                    UIKeys.OVERLAYS_POSES_APPLY_SELECTED.format(selectedBones.size()),
                    () -> this.applyPreset(target, true)
                );
            }

            menu.action(Icons.FOLDER, UIKeys.OVERLAYS_POSES_CATEGORY_ASSIGN, () -> this.openAssignCategory(target));
            menu.action(Icons.SAVED, UIKeys.OVERLAYS_POSES_OVERWRITE, () -> this.promptOverwrite(target));
            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> this.promptRename(target));
            menu.action(Icons.COPY, UIKeys.POSE_CONTEXT_COPY, () -> this.copyPreset(target));
            menu.action(Icons.TRASH, UIKeys.GENERAL_REMOVE, Colors.NEGATIVE, () -> this.promptDelete(target));
        });

        int listTop = CONTROL_HEIGHT + PoseCategoryBar.BAR_HEIGHT + 8;

        this.searchList = new UISearchList<>(this.presetList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.leftPane).xy(0, listTop).w(1F).h(1F, -listTop);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(saveRow, this.categoryBar, this.searchList, this.emptyLabel);

        this.preview = new UIPosePreview();
        this.preview.setTemplateForm(previewForm);
        this.preview.relative(this.rightPane).xy(0, 0).w(1F).h(1F, -(RIGHT_FOOTER_HEIGHT + 4));

        this.resetCamera = new UIIcon(Icons.REFRESH, (b) -> this.preview.resetCamera());
        this.resetCamera.tooltip(UIKeys.OVERLAYS_MODELS_PREVIEW_RESET, Direction.LEFT);
        this.resetCamera.relative(this.preview).x(1F, -22).y(2).wh(20, 20);

        UIElement footer = new UIElement();

        footer.relative(this.rightPane).x(0).y(1F, -RIGHT_FOOTER_HEIGHT).w(1F).h(RIGHT_FOOTER_HEIGHT);

        this.selectedNameLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.selectedNameLabel.relative(footer).xy(4, 2).w(1F, -52).h(14);

        this.infoLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.infoLabel.relative(footer).xy(4, 18).w(1F, -52).h(14);

        this.categoryButton = new UIIcon(Icons.FOLDER, (b) -> this.openAssignCategory(this.selectedName));
        this.categoryButton.tooltip(UIKeys.OVERLAYS_POSES_CATEGORY_ASSIGN, Direction.LEFT);
        this.categoryButton.relative(footer).x(1F, -44).y(6).wh(20, 20);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleFavorite(this.selectedName));
        this.favoriteButton.relative(footer).x(1F, -22).y(6).wh(20, 20);

        this.applyButton = new UIButton(UIKeys.OVERLAYS_POSES_APPLY, (b) -> this.applyPreset(this.selectedName, false));
        this.applySelectedButton = new UIButton(IKey.EMPTY, (b) -> this.applyPreset(this.selectedName, true));
        this.applySelectedButton.tooltip(UIKeys.OVERLAYS_POSES_APPLY_SELECTED_TOOLTIP, Direction.TOP);

        UIElement applyRow = UI.row(4, this.applyButton, this.applySelectedButton);

        applyRow.relative(footer).xy(0, 38).w(1F).h(CONTROL_HEIGHT);

        this.overwriteButton = this.createManageButton(Icons.SAVED, UIKeys.OVERLAYS_POSES_OVERWRITE, false, () -> this.promptOverwrite(this.selectedName));
        this.renameButton = this.createManageButton(Icons.EDIT, UIKeys.GENERAL_RENAME, false, () -> this.promptRename(this.selectedName));
        this.copyButton = this.createManageButton(Icons.COPY, UIKeys.POSE_CONTEXT_COPY, false, () -> this.copyPreset(this.selectedName));
        this.deleteButton = this.createManageButton(Icons.TRASH, UIKeys.GENERAL_REMOVE, true, () -> this.promptDelete(this.selectedName));

        UIElement manageRow = UI.row(4, this.overwriteButton, this.renameButton, this.copyButton, this.deleteButton);

        manageRow.relative(footer).xy(0, 62).w(1F).h(CONTROL_HEIGHT);

        footer.add(this.selectedNameLabel, this.infoLabel, this.categoryButton, this.favoriteButton, applyRow, manageRow);
        this.rightPane.add(this.preview, this.resetCamera, footer);

        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.switchTab(Tab.ALL);
        this.updateSelectionDetails();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (this.saveName.isFocused() && (context.isPressed(InputCodes.KEY_ENTER) || context.isPressed(InputCodes.KEY_KP_ENTER)))
        {
            this.saveNewPose();

            return true;
        }

        return super.subKeyPressed(context);
    }

    private UIButton createManageButton(Icon icon, IKey tooltip, boolean destructive, Runnable action)
    {
        UIButton button = new UIButton(IKey.EMPTY, (b) -> action.run())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                int color1 = destructive ? Colors.NEGATIVE : BBSSettings.primaryColor.get();
                int color2 = destructive ? Colors.NEGATIVE : BBSSettings.secondaryColor.get();

                UISurfaceControl.renderButton(context, this.area, color1, color2, this.getHoverFactor(), false, destructive);

                int iconColor = this.isEnabled()
                    ? (destructive ? (this.hover ? Colors.WHITE : Colors.NEGATIVE) : Colors.WHITE)
                    : Colors.GRAY;

                context.batcher.icon(icon, iconColor, this.area.mx(), this.area.my(), 0.5F, 0.5F);
            }
        };

        button.tooltip(tooltip, Direction.TOP);
        button.h(CONTROL_HEIGHT);

        return button;
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.ALL, Icons.POSE, UIKeys.OVERLAYS_POSES_TAB_ALL));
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
                boolean selected = UIPosePresetsOverlayPanel.this.activeTab == tab;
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
        this.populateList();
    }

    private void selectCategory(String filter)
    {
        this.categoryBar.setActiveFilter(filter);
        this.populateList();
    }

    private void populateList()
    {
        List<String> allKeys = new ArrayList<>(this.data.keys());
        List<String> tabKeys = this.activeTab == Tab.FAVORITES
            ? PosePresetUtils.filterFavorites(BBSSettings.favoritePoses, this.group, allKeys)
            : allKeys;
        List<String> categories = PosePresetUtils.collectCategories(this.data, BBSSettings.poseCategories, this.group);
        String activeFilter = this.categoryBar.getActiveFilter();

        if (!PosePresetUtils.FILTER_ALL.equals(activeFilter)
            && !PosePresetUtils.FILTER_UNCATEGORIZED.equals(activeFilter)
            && !categories.contains(activeFilter))
        {
            activeFilter = PosePresetUtils.FILTER_ALL;
            this.categoryBar.setActiveFilter(activeFilter);
        }

        this.categoryBar.rebuild(categories, (cat) -> PosePresetUtils.countInCategory(this.data, tabKeys, cat));

        List<String> items = PosePresetUtils.filterByCategory(this.data, tabKeys, activeFilter);

        this.presetList.clear();
        this.presetList.add(items);
        this.presetList.sort();

        String query = this.searchList.search.getText();

        this.presetList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (!this.selectedName.isEmpty() && items.contains(this.selectedName))
        {
            this.presetList.setCurrentScroll(this.selectedName);
        }
        else if (!items.contains(this.selectedName))
        {
            this.presetList.deselect();
        }

        this.emptyLabel.setVisible(items.isEmpty());
        this.emptyLabel.label = !PosePresetUtils.FILTER_ALL.equals(activeFilter)
            ? UIKeys.OVERLAYS_POSES_EMPTY_CATEGORY
            : (this.activeTab == Tab.FAVORITES ? UIKeys.OVERLAYS_POSES_EMPTY_FAVORITES : UIKeys.OVERLAYS_POSES_EMPTY_ALL);
    }

    private void reloadPoses()
    {
        PoseManager.INSTANCE.clear();
        this.data = PoseManager.INSTANCE.getData(this.group);

        if (!this.data.has(this.selectedName))
        {
            this.selectedName = "";
        }

        this.populateList();
        this.updateSelectionDetails();
    }

    private void openPosesFolder()
    {
        File file = PoseManager.INSTANCE.getFilePath(this.group);
        File folder = file != null && file.getParentFile() != null
            ? file.getParentFile()
            : BBSMod.getAssetsPath("models");

        folder.mkdirs();
        UIUtils.openFolder(folder);
    }

    private void onSelectEntry(List<String> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        String name = list.get(0);
        long now = System.currentTimeMillis();
        boolean doubleClick = name.equals(this.lastClickName) && now - this.lastClickTime <= DOUBLE_CLICK_MS;

        this.lastClickName = name;
        this.lastClickTime = now;
        this.selectedName = name;
        this.updateSelectionDetails();

        if (doubleClick)
        {
            this.applyPreset(name, false);
        }
    }

    private void saveNewPose()
    {
        String name = this.saveName.getText().trim();

        if (name.isEmpty() || this.group.isEmpty() || this.currentPoseSupplier == null)
        {
            return;
        }

        if (PoseManager.INSTANCE.hasData(this.group, name))
        {
            this.promptOverwrite(name);

            return;
        }

        this.commitSave(name);
        this.saveName.setText("");
    }

    private void commitSave(String name)
    {
        if (this.currentPoseSupplier == null || name == null || name.isEmpty())
        {
            return;
        }

        String category = this.data.has(name)
            ? PosePresetUtils.getCategory(this.data.getMap(name))
            : this.getActiveCustomCategory();
        MapType poseData = PosePresetUtils.withCategory(this.currentPoseSupplier.get(), category);

        PoseManager.INSTANCE.saveData(this.group, name, poseData);
        this.data = PoseManager.INSTANCE.getData(this.group);
        this.selectedName = name;
        this.populateList();
        this.updateSelectionDetails();
    }

    private String getActiveCustomCategory()
    {
        String filter = this.categoryBar.getActiveFilter();

        if (PosePresetUtils.FILTER_ALL.equals(filter) || PosePresetUtils.FILTER_UNCATEGORIZED.equals(filter))
        {
            return "";
        }

        return filter;
    }

    private void promptCreateCategory()
    {
        PoseCategoryBar.promptCreateCategory(this.getContext(), (category) ->
        {
            PosePresetUtils.addStoredCategory(BBSSettings.poseCategories, this.group, category);
            this.categoryBar.setActiveFilter(category);
            this.populateList();
        });
    }

    private void promptRenameCategory(String oldCategory)
    {
        PoseCategoryBar.promptRenameCategory(this.getContext(), oldCategory, (newCategory) ->
        {
            if (PosePresetUtils.replaceCategoryInGroup(this.data, oldCategory, newCategory) > 0)
            {
                PoseManager.INSTANCE.flushData(this.group);
            }

            PosePresetUtils.renameStoredCategory(BBSSettings.poseCategories, this.group, oldCategory, newCategory);

            if (oldCategory.equals(this.categoryBar.getActiveFilter()))
            {
                this.categoryBar.setActiveFilter(newCategory);
            }

            this.populateList();
            this.updateSelectionDetails();
        });
    }

    private void promptDeleteCategory(String category)
    {
        int affected = PosePresetUtils.countInCategory(this.data, this.data.keys(), category);

        PoseCategoryBar.promptDeleteCategory(this.getContext(), category, affected, () ->
        {
            if (PosePresetUtils.replaceCategoryInGroup(this.data, category, "") > 0)
            {
                PoseManager.INSTANCE.flushData(this.group);
            }

            PosePresetUtils.removeStoredCategory(BBSSettings.poseCategories, this.group, category);

            if (category.equals(this.categoryBar.getActiveFilter()))
            {
                this.categoryBar.setActiveFilter(PosePresetUtils.FILTER_ALL);
            }

            this.populateList();
            this.updateSelectionDetails();
        });
    }

    private void openAssignCategory(String presetName)
    {
        if (presetName == null || presetName.isEmpty() || !this.data.has(presetName))
        {
            return;
        }

        List<String> categories = PosePresetUtils.collectCategories(this.data, BBSSettings.poseCategories, this.group);
        String current = PosePresetUtils.getCategory(this.data.getMap(presetName));

        PoseCategoryBar.openAssignCategoryMenu(
            this.getContext(),
            categories,
            current,
            (category) -> this.assignPoseCategory(presetName, category),
            () -> PoseCategoryBar.promptCreateCategory(this.getContext(), (category) ->
            {
                PosePresetUtils.addStoredCategory(BBSSettings.poseCategories, this.group, category);
                this.assignPoseCategory(presetName, category);
            })
        );
    }

    private void assignPoseCategory(String presetName, String category)
    {
        if (presetName == null || presetName.isEmpty() || !this.data.has(presetName))
        {
            return;
        }

        MapType updated = PosePresetUtils.withCategory(this.data.getMap(presetName), category);

        PoseManager.INSTANCE.saveData(this.group, presetName, updated);
        this.data = PoseManager.INSTANCE.getData(this.group);
        this.populateList();
        this.updateSelectionDetails();
    }

    private String getVisibleCategoryBadge(String presetName)
    {
        if (!PosePresetUtils.FILTER_ALL.equals(this.categoryBar.getActiveFilter())
            || presetName == null
            || !this.data.has(presetName))
        {
            return "";
        }

        return PosePresetUtils.getCategory(this.data.getMap(presetName));
    }

    private void applyPreset(String name, boolean selectedOnly)
    {
        if (this.applyCallback == null || name == null || name.isEmpty() || !this.data.has(name))
        {
            return;
        }

        MapType presetData = this.data.getMap(name);

        if (selectedOnly)
        {
            List<String> selectedBones = this.getSelectedBones();

            if (selectedBones.isEmpty())
            {
                return;
            }

            MapType currentData = this.currentPoseSupplier != null ? this.currentPoseSupplier.get() : new MapType();
            MapType merged = PosePresetUtils.mergeSelectedBones(currentData, presetData, selectedBones);

            this.applyCallback.accept(merged);
        }
        else
        {
            this.applyCallback.accept((MapType) presetData.copy());
        }
    }

    private void promptOverwrite(String name)
    {
        if (name == null || name.isEmpty() || !this.data.has(name))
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
                    this.saveName.setText("");
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void promptRename(String oldName)
    {
        if (oldName == null || oldName.isEmpty() || !this.data.has(oldName))
        {
            return;
        }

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

                if (PoseManager.INSTANCE.renameData(this.group, oldName, newName))
                {
                    PosePresetUtils.renameFavorite(BBSSettings.favoritePoses, this.group, oldName, newName);
                    this.data = PoseManager.INSTANCE.getData(this.group);

                    if (oldName.equals(this.selectedName))
                    {
                        this.selectedName = newName;
                    }

                    this.populateList();
                    this.updateSelectionDetails();
                }
            }
        );

        panel.text.filename();
        panel.text.setText(oldName);
        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void promptDelete(String name)
    {
        if (name == null || name.isEmpty() || !this.data.has(name))
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.OVERLAYS_POSES_DELETE_TITLE,
            UIKeys.OVERLAYS_POSES_DELETE_DESCRIPTION.format(name),
            (confirm) ->
            {
                if (confirm && PoseManager.INSTANCE.deleteData(this.group, name))
                {
                    PosePresetUtils.removeFavorite(BBSSettings.favoritePoses, this.group, name);
                    this.data = PoseManager.INSTANCE.getData(this.group);

                    if (name.equals(this.selectedName))
                    {
                        this.selectedName = "";
                    }

                    this.populateList();
                    this.updateSelectionDetails();
                }
            }
        );

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void copyPreset(String name)
    {
        if (name == null || name.isEmpty() || !this.data.has(name))
        {
            return;
        }

        Window.setClipboard((MapType) this.data.getMap(name).copy(), COPY_GROUP);
    }

    private void toggleFavorite(String name)
    {
        if (name == null || name.isEmpty())
        {
            return;
        }

        PosePresetUtils.toggleFavorite(BBSSettings.favoritePoses, this.group, name);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private int getBoneCount(String name)
    {
        if (name == null || name.isEmpty() || !this.data.has(name))
        {
            return 0;
        }

        return PosePresetUtils.countModifiedBones(this.data.getMap(name));
    }

    private List<String> getSelectedBones()
    {
        if (this.selectedBonesSupplier == null)
        {
            return List.of();
        }

        List<String> bones = this.selectedBonesSupplier.get();

        return bones == null ? List.of() : bones;
    }

    private void updateSelectionDetails()
    {
        boolean hasSelection = !this.selectedName.isEmpty() && this.data.has(this.selectedName);
        List<String> selectedBones = this.getSelectedBones();

        if (hasSelection)
        {
            MapType poseData = this.data.getMap(this.selectedName);
            int boneCount = PosePresetUtils.countModifiedBones(poseData);
            String category = PosePresetUtils.getCategory(poseData);

            this.preview.setPoseData(poseData);
            this.selectedNameLabel.label = IKey.constant(this.selectedName);
            this.infoLabel.label = category.isEmpty()
                ? UIKeys.OVERLAYS_POSES_INFO.format(boneCount)
                : IKey.constant(UIKeys.OVERLAYS_POSES_INFO.format(boneCount).get() + " · " + category);
            this.categoryButton.iconColor(category.isEmpty() ? Colors.WHITE : (Colors.A100 | PosePresetUtils.colorForCategory(category)));
        }
        else
        {
            MapType currentData = this.currentPoseSupplier != null ? this.currentPoseSupplier.get() : new MapType();
            int boneCount = PosePresetUtils.countModifiedBones(currentData);

            this.preview.setPoseData(currentData);
            this.selectedNameLabel.label = UIKeys.OVERLAYS_POSES_PREVIEW_CURRENT;
            this.infoLabel.label = UIKeys.OVERLAYS_POSES_INFO.format(boneCount);
            this.categoryButton.iconColor(Colors.GRAY);
        }

        this.categoryButton.setEnabled(hasSelection);

        this.applyButton.setEnabled(hasSelection);
        this.applySelectedButton.label = UIKeys.OVERLAYS_POSES_APPLY_SELECTED.format(selectedBones.size());
        this.applySelectedButton.setEnabled(hasSelection && !selectedBones.isEmpty());
        this.overwriteButton.setEnabled(hasSelection && this.currentPoseSupplier != null);
        this.renameButton.setEnabled(hasSelection);
        this.copyButton.setEnabled(hasSelection);
        this.deleteButton.setEnabled(hasSelection);
        this.saveButton.setEnabled(!this.group.isEmpty() && this.currentPoseSupplier != null);
        this.updateFavoriteButton();
    }

    private void updateFavoriteButton()
    {
        boolean hasSelection = !this.selectedName.isEmpty() && this.data.has(this.selectedName);

        this.favoriteButton.setEnabled(hasSelection);

        if (!hasSelection)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = PosePresetUtils.isFavorite(BBSSettings.favoritePoses, this.group, this.selectedName);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    private static final class PosePresetList extends UIStringList
    {
        private final Consumer<String> onToggleFavorite;
        private final ToIntFunction<String> boneCountProvider;
        private final Function<String, String> categoryProvider;
        private final String group;

        private PosePresetList(
            Consumer<List<String>> callback,
            Consumer<String> onToggleFavorite,
            ToIntFunction<String> boneCountProvider,
            Function<String, String> categoryProvider,
            String group
        )
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.boneCountProvider = boneCountProvider;
            this.categoryProvider = categoryProvider;
            this.group = group;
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
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            String badge = "(" + this.boneCountProvider.applyAsInt(element) + ")";
            int badgeW = context.batcher.getFont().getWidth(badge);
            int badgeX = x + this.area.w - scrollbar - STAR_ZONE_WIDTH - badgeW - 4;
            String category = this.categoryProvider != null ? this.categoryProvider.apply(element) : "";
            int catReserve = 0;

            if (category != null && !category.isEmpty())
            {
                String catText = context.batcher.getFont().limitToWidth(category, 68);
                int catW = context.batcher.getFont().getWidth(catText) + 8;
                int catX = badgeX - catW - 4;
                int catColor = Colors.A100 | PosePresetUtils.colorForCategory(category);
                int catY = y + (this.scroll.scrollItemSize - 12) / 2;

                context.batcher.box(catX, catY, catX + catW, catY + 12, Colors.setA(catColor, 0.24F));
                context.batcher.outline(catX, catY, catX + catW, catY + 12, Colors.setA(catColor, 0.60F));
                context.batcher.text(catText, catX + 4, catY + (12 - context.batcher.getFont().getHeight()) / 2, Colors.WHITE);
                catReserve = catW + 6;
            }

            int rightReserve = scrollbar + STAR_ZONE_WIDTH + badgeW + catReserve + 10;
            int maxW = Math.max(0, this.area.w - rightReserve - 6);
            String trimmed = context.batcher.getFont().limitToWidth(element, maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);
            context.batcher.text(badge, badgeX, textY, Colors.LIGHTEST_GRAY);

            boolean favorite = PosePresetUtils.isFavorite(BBSSettings.favoritePoses, this.group, element);

            if (favorite || hover || selected)
            {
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
