package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The presets as a grid of previews with folders, pages and a cell size, for the people who pick a preset by how it looks.
 * It is the alternative of {@link UIPresetsOverlayPanel} when the presets grid panel setting is on.
 */
public class UIPresetsGridOverlayPanel extends UIOverlayPanel
{
    private static final String FOLDER_TOKEN_PREFIX = "__folder__:";
    private static final int SEARCH_TOP = 6;
    private static final int SEARCH_HEIGHT = 20;

    private final UICopyPasteController controller;
    private final int mouseX;
    private final int mouseY;
    private final String scopeKey;

    private final UITextbox search;
    private final UIPresetGridCell[] cells = new UIPresetGridCell[PresetGridLayout.MAX_CELLS];
    private final List<Entry> allEntries = new ArrayList<>();
    private final List<Entry> filteredEntries = new ArrayList<>();

    private final UIIcon up;
    private final UIIcon prev;
    private final UIIcon next;
    private final UIIcon trackersToggle;

    private String currentFolder = "";
    private String selectedPreset = "";
    private int page;
    private boolean needsInitialRefresh = true;
    private int lastContentWidth = -1;
    private int lastContentHeight = -1;

    public UIPresetsGridOverlayPanel(UICopyPasteController controller, int mouseX, int mouseY)
    {
        super(UIKeys.PRESETS_TITLE);

        this.controller = controller;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.scopeKey = controller.manager.getScopeKey();
        this.resizable(420, 300);

        this.search = new UITextbox(this::setFilter).placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(this.content).xy(6, SEARCH_TOP).w(1F, -12).h(SEARCH_HEIGHT);
        this.content.add(this.search);

        for (int i = 0; i < this.cells.length; i++)
        {
            this.cells[i] = new UIPresetGridCell(this::onCellClick, controller::getPreviewForm, this.scopeKey, this::areTrackerIndicatorsVisible);
            this.cells[i].relative(this.content);
            this.content.add(this.cells[i]);
        }

        UIIcon save = new UIIcon(Icons.SAVED, (b) -> this.promptSave());
        save.setEnabled(controller.canCopy());
        save.tooltip(UIKeys.PRESETS_SAVE, Direction.LEFT);

        UIIcon folder = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(controller.manager.getDirectory(this.currentFolder)));
        folder.tooltip(UIKeys.PRESETS_OPEN, Direction.LEFT);

        this.trackersToggle = new UIIcon(() -> this.areTrackerIndicatorsVisible() ? Icons.VISIBLE : Icons.INVISIBLE, (b) ->
        {
            BBSSettings.presetsGridTrackers.set(!this.areTrackerIndicatorsVisible());
            this.refreshGrid();
        });
        this.trackersToggle.tooltip(UIKeys.PRESETS_GRID_TRACKERS, Direction.LEFT);

        UIIcon cellSize = new UIIcon(Icons.SCALE, (b) -> this.openCellSizeMenu());
        cellSize.tooltip(UIKeys.PRESETS_GRID_CELL_SIZE, Direction.LEFT);

        this.up = new UIIcon(Icons.ARROW_UP, (b) -> this.goUpFolder());
        this.up.tooltip(UIKeys.PRESETS_FOLDER_UP, Direction.LEFT);

        this.next = new UIIcon(Icons.ARROW_RIGHT, (b) -> this.turnPage(1));
        this.next.tooltip(UIKeys.PRESETS_PAGE_NEXT, Direction.LEFT);

        this.prev = new UIIcon(Icons.ARROW_LEFT, (b) -> this.turnPage(-1));
        this.prev.tooltip(UIKeys.PRESETS_PAGE_PREVIOUS, Direction.LEFT);

        this.icons.add(save, folder, this.trackersToggle, cellSize, this.up, this.prev, this.next);
        this.reloadPresets();
    }

    private boolean areTrackerIndicatorsVisible()
    {
        return BBSSettings.presetsGridTrackers.get();
    }

    private int getCellSize()
    {
        return PresetGridLayout.clampSize(BBSSettings.presetsGridCellSize.get());
    }

    private int getPageSize()
    {
        return PresetGridLayout.getPageSize(this.getCellSize());
    }

    private static String folderToken(String path)
    {
        return FOLDER_TOKEN_PREFIX + path;
    }

    private static String baseName(String path)
    {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private void promptSave()
    {
        MapType type = this.controller.canCopy() ? this.controller.getSupplier().get() : null;

        if (type == null)
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.PRESETS_SAVE_TITLE, UIKeys.PRESETS_SAVE_DESCRIPTION, (name) ->
        {
            if (name == null || name.trim().isEmpty())
            {
                this.getContext().notifyError(UIKeys.PRESETS_NAME_MISSING);

                return;
            }

            String id = PresetManager.joinRelative(this.currentFolder, name.trim());

            if (this.controller.manager.exists(id))
            {
                UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.PRESETS_OVERWRITE_TITLE, UIKeys.PRESETS_OVERWRITE_DESCRIPTION.format(id), (confirm) ->
                {
                    if (confirm)
                    {
                        this.commitSave(id, type);
                    }
                }));

                return;
            }

            this.commitSave(id, type);
        });

        panel.text.filename();
        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void commitSave(String id, MapType type)
    {
        if (!this.controller.manager.save(id, type))
        {
            this.getContext().notifyError(UIKeys.PRESETS_SAVE_FAILED);

            return;
        }

        this.reloadPresets();
    }

    /** A first click picks the preset and shows it marked, a second one applies it. */
    private void onCellClick(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        if (id.startsWith(FOLDER_TOKEN_PREFIX))
        {
            this.enterFolder(id.substring(FOLDER_TOKEN_PREFIX.length()));

            return;
        }

        if (!id.equals(this.selectedPreset))
        {
            this.selectedPreset = id;

            for (UIPresetGridCell cell : this.cells)
            {
                cell.setSelected(cell.getPresetId().equals(id));
            }

            return;
        }

        MapType data = this.controller.manager.load(id);

        if (data != null)
        {
            this.controller.getConsumer().paste(data, this.mouseX, this.mouseY);
            this.close();
        }
    }

    private void reloadPresets()
    {
        this.allEntries.clear();

        for (String name : this.controller.manager.listDirectory(this.currentFolder))
        {
            if (name.equals(".."))
            {
                continue;
            }

            if (name.endsWith("/"))
            {
                String leaf = name.substring(0, name.length() - 1);

                this.allEntries.add(new Entry(true, PresetManager.joinRelative(this.currentFolder, leaf), leaf));
            }
            else
            {
                this.allEntries.add(new Entry(false, PresetManager.joinRelative(this.currentFolder, name), name));
            }
        }

        this.title.label = this.currentFolder.isEmpty()
            ? UIKeys.PRESETS_TITLE
            : IKey.constant(UIKeys.PRESETS_TITLE.get() + " > " + this.currentFolder.replace("/", " > "));
        this.setFilter(this.search.getText());
    }

    /** With a search the grid lists every preset below the folder that matches, folders left out. */
    private void setFilter(String query)
    {
        String filter = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        this.filteredEntries.clear();

        if (filter.isEmpty())
        {
            this.filteredEntries.addAll(this.allEntries);
        }
        else
        {
            String prefix = this.currentFolder.isEmpty() ? "" : this.currentFolder + "/";

            for (String id : this.controller.manager.listAllIds())
            {
                if (id.startsWith(prefix) && id.substring(prefix.length()).toLowerCase(Locale.ROOT).contains(filter))
                {
                    this.filteredEntries.add(new Entry(false, id, id.substring(prefix.length())));
                }
            }
        }

        this.page = 0;
        this.selectedPreset = "";
        this.refreshGrid();
    }

    private void refreshGrid()
    {
        int pageSize = this.getPageSize();
        int maxPage = this.filteredEntries.isEmpty() ? 0 : (this.filteredEntries.size() - 1) / pageSize;

        this.page = Math.max(0, Math.min(this.page, maxPage));
        this.layoutCells();

        int start = this.page * pageSize;

        for (int i = 0; i < this.cells.length; i++)
        {
            int index = start + i;
            UIPresetGridCell cell = this.cells[i];

            if (i < pageSize && index < this.filteredEntries.size())
            {
                Entry entry = this.filteredEntries.get(index);

                cell.setVisible(true);

                if (entry.folder)
                {
                    cell.bindFolder(folderToken(entry.path), entry.name);
                    cell.setSelected(false);
                }
                else
                {
                    cell.bindPreset(entry.path, entry.name, this.controller.manager.load(entry.path));
                    cell.setSelected(entry.path.equals(this.selectedPreset));
                }
            }
            else
            {
                cell.unbind();
                cell.setVisible(false);
            }
        }

        /* Cells are placed after their previews exist, and the flags depend on where the preview ended up. */
        this.content.resize();

        this.prev.setEnabled(this.page > 0);
        this.next.setEnabled((this.page + 1) * pageSize < this.filteredEntries.size());
        this.up.setEnabled(!this.currentFolder.isEmpty());
        this.trackersToggle.active(this.areTrackerIndicatorsVisible());
    }

    private void layoutCells()
    {
        int top = SEARCH_TOP + SEARCH_HEIGHT + 4;

        for (int i = 0; i < this.cells.length; i++)
        {
            int[] bounds = PresetGridLayout.getCellBounds(i, this.getCellSize(), this.content.area.w, this.content.area.h, top);

            this.cells[i].xy(bounds[0], bounds[1]).wh(bounds[2], bounds[3]);
        }
    }

    private void turnPage(int direction)
    {
        this.page += direction;
        this.refreshGrid();
    }

    private void enterFolder(String path)
    {
        this.currentFolder = path;
        this.reloadPresets();
    }

    private void goUpFolder()
    {
        this.enterFolder(this.currentFolder.contains("/") ? this.currentFolder.substring(0, this.currentFolder.lastIndexOf('/')) : "");
    }

    private void openCellSizeMenu()
    {
        int current = this.getCellSize();

        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.BLOCK, UIKeys.TEXTURES_VIEW_PRESETS_VERY_LARGE, current == PresetGridLayout.SIZE_VERY_LARGE, () -> this.setCellSize(PresetGridLayout.SIZE_VERY_LARGE));
            menu.action(Icons.BLOCK, UIKeys.TEXTURES_VIEW_PRESETS_LARGE, current == PresetGridLayout.SIZE_LARGE, () -> this.setCellSize(PresetGridLayout.SIZE_LARGE));
            menu.action(Icons.BLOCK, UIKeys.TEXTURES_VIEW_PRESETS_MEDIUM, current == PresetGridLayout.SIZE_MEDIUM, () -> this.setCellSize(PresetGridLayout.SIZE_MEDIUM));
            menu.action(Icons.BLOCK, UIKeys.TEXTURES_VIEW_PRESETS_SMALL, current == PresetGridLayout.SIZE_SMALL, () -> this.setCellSize(PresetGridLayout.SIZE_SMALL));
        });
    }

    private void setCellSize(int size)
    {
        BBSSettings.presetsGridCellSize.set(PresetGridLayout.clampSize(size));
        this.page = 0;
        this.refreshGrid();
    }

    @Override
    public void resize()
    {
        super.resize();

        if (this.content.area.w != this.lastContentWidth || this.content.area.h != this.lastContentHeight)
        {
            this.lastContentWidth = this.content.area.w;
            this.lastContentHeight = this.content.area.h;
            this.refreshGrid();
        }
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.needsInitialRefresh = true;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.needsInitialRefresh && this.content.area.w > 0 && this.content.area.h > 0)
        {
            this.needsInitialRefresh = false;
            this.refreshGrid();
        }

        super.render(context);
    }

    private record Entry(boolean folder, String path, String name)
    {}
}
