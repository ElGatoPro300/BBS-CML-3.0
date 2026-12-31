package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.models.editor.ModelSettingsHistory;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWindowActions;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomePropertiesPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Configuration editor; widgets, preview rendering and docking have independent collaborators. */
public final class UIModelSettingsPanel extends UIDataDashboardPanel<ModelSettings> implements DashboardWindowActions, IModelSettingsHost
{
    final UIModelSettingsPreview preview = new UIModelSettingsPreview();
    private final UIModelAnimations animations = new UIModelAnimations(this);
    final UIElement dockArea = new UIElement();
    final UIModelGeometryEditor geometry = new UIModelGeometryEditor(this);
    boolean geometryMode;
    private final Map<String, UIElement> settingsPanels = new LinkedHashMap<>();
    private final Map<String, UIElement> geometryPanels = new LinkedHashMap<>();
    final Map<String, UIElement> panels = new LinkedHashMap<>();
    private final UIScrollView general = UI.scrollView(5, 5);
    private final UIScrollView equipment = UI.scrollView(5, 5);
    private final UIModelSettingsGeneral generalFields = new UIModelSettingsGeneral(this, this.general);
    private final UIModelEquipment equipmentFields = new UIModelEquipment(this, this.equipment);
    private final Map<String, ModelSettings> documents = new HashMap<>();
    private final Map<String, ModelSettingsHistory> histories = new HashMap<>();
    private final Map<String, MapType> saved = new HashMap<>();
    /** The config of the folder as it was read from the file the last time (a file gives numbers back as other types than the ones the settings write, so what was saved is not compared with it). */
    private final Map<String, MapType> onDisk = new HashMap<>();
    /** Whether the config of the model that is open has to be compared with what was saved again, and the answer of the last comparison. */
    private boolean recheck = true;
    private boolean unsaved;
    /** Whether the geometry of the model that is open was edited since it was saved. */
    private boolean geometryEdited;
    private final ModelSettingsDock host = new ModelSettingsDock(this);
    private final FilmDockLayout dock = new FilmDockLayout(this.host);
    private final UIHomeBackground homeBackground = new UIHomeBackground();

    static IKey armorLabel(ArmorType type)
    {
        return switch (type)
        {
            case HELMET -> UIKeys.MODEL_BLOCKS_ARMOR_HEAD;
            case CHEST -> UIKeys.MODEL_BLOCKS_ARMOR_CHEST;
            case LEGGINGS -> UIKeys.MODEL_BLOCKS_ARMOR_LEGS;
            case LEFT_ARM -> UIKeys.MODELS_LEFT_ARM;
            case RIGHT_ARM -> UIKeys.MODELS_RIGHT_ARM;
            case LEFT_LEG -> UIKeys.MODELS_LEFT_LEG;
            case RIGHT_LEG -> UIKeys.MODELS_RIGHT_LEG;
            case LEFT_BOOT -> UIKeys.MODELS_LEFT_BOOT;
            case RIGHT_BOOT -> UIKeys.MODELS_RIGHT_BOOT;
        };
    }

    @Override
    public UIModelSettingsPreview preview()
    {
        return this.preview;
    }

    public static void openPicker(UIDashboard dashboard)
    {
        UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.SELECTION_MODEL_EDITOR, null);
        picker.callback(values ->
        {
            picker.close();
            dashboard.openProject(ContentType.MODELS, values.get(0));
        });
        ContentType.MODELS.getRepository().requestKeys(picker::addValues);
        UIOverlay.addOverlay(dashboard.context, picker);
    }

    public UIModelSettingsPanel(UIDashboard dashboard)
    {
        super(dashboard);
        this.enableTabs();
        this.dockArea.relative(this.editor).wh(1F, 1F);
        this.editor.add(this.dockArea);
        this.settingsPanels.put("preview", this.preview);
        /* Dock resets only the mounting containers, preserving each scroll view's column layout. */
        UIElement generalPanel = new UIHomePropertiesPanel(this.general);
        UIElement equipmentPanel = new UIHomePropertiesPanel(this.equipment);
        this.settingsPanels.put("general", generalPanel);
        this.settingsPanels.put("animations", new UIHomePropertiesPanel(this.animations.view));
        this.settingsPanels.put("equipment", equipmentPanel);
        this.settingsPanels.put("properties", new UIHomePropertiesPanel(this.geometry.properties));
        this.geometryPanels.putAll(this.settingsPanels);
        this.geometryPanels.put("uv", new UIHomePropertiesPanel(this.geometry.uvPanel));
        this.geometryPanels.put("hierarchy", new UIHomePropertiesPanel(this.geometry.tree));
        this.panels.putAll(this.settingsPanels);
        Set<UIElement> mounted = new HashSet<>(this.settingsPanels.values());
        mounted.addAll(this.geometryPanels.values());
        for (UIElement panel : mounted)
        {
            this.dockArea.add(panel);
            panel.setVisible(this.settingsPanels.containsValue(panel));
        }
        this.dockArea.add(new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();
        this.add(new UIUndoKeys(() -> this.history(false), () -> this.history(true)).full(this));
        this.keys().register(Keys.DOCK_MAXIMIZE, this.dock::toggleMaximizeUnderCursor);
        this.keys().register(Keys.DOCK_UNDO_LAYOUT, this.dock::undoLayout);
        this.fill(null);
    }

    @Override
    public void onDataRenamed(String from, String to)
    {
        super.onDataRenamed(from, to);
        this.moveCaches(from, to);
    }

    @Override
    public void onDataFolderRenamed(String fromPath, String name)
    {
        super.onDataFolderRenamed(fromPath, name);

        int slash = fromPath.lastIndexOf('/');
        String target = name.contains("/") ? name : (slash >= 0 ? fromPath.substring(0, slash + 1) : "") + name;

        for (String id : new HashSet<>(this.documents.keySet()))
        {
            if (id.startsWith(fromPath + "/"))
            {
                this.moveCaches(id, target + id.substring(fromPath.length()));
            }
        }
    }

    @Override
    public void onDataRemoved(String id)
    {
        super.onDataRemoved(id);
        this.dropCaches(id, false);
    }

    @Override
    public void onDataFolderRemoved(String path)
    {
        super.onDataFolderRemoved(path);
        this.dropCaches(path, true);
    }

    /** What is kept of a model by its id follows the model to its new id. */
    private void moveCaches(String from, String to)
    {
        ModelSettings document = this.documents.remove(from);
        ModelSettingsHistory history = this.histories.remove(from);
        MapType state = this.saved.remove(from);
        MapType disk = this.onDisk.remove(from);
        boolean rebind = this.geometryMode && this.data != null && to.equals(this.data.getId());

        if (document != null)
        {
            document.setId(to);
            this.documents.put(to, document);
        }

        if (history != null)
        {
            this.histories.put(to, history);
        }

        if (state != null)
        {
            this.saved.put(to, state);
        }

        if (disk != null)
        {
            this.onDisk.put(to, disk);
        }

        /* The geometry file of the session is where it was, so the open one is read again from where it is now */
        this.geometry.forget(from, false);

        if (rebind)
        {
            this.geometry.bind(to);
        }
    }

    private void dropCaches(String path, boolean folder)
    {
        Predicate<String> gone = id -> folder ? id.startsWith(path + "/") : id.equals(path);

        this.documents.keySet().removeIf(gone);
        this.histories.keySet().removeIf(gone);
        this.saved.keySet().removeIf(gone);
        this.onDisk.keySet().removeIf(gone);
        this.geometry.forget(path, folder);
    }

    void setGeometryMode(boolean enabled)
    {
        if (this.data == null || enabled == this.geometryMode) return;
        this.geometry.tree.cancel();
        this.geometry.viewport.stop();

        if (enabled && BlockbenchConversion.isNeeded(this.data.getId()))
        {
            BlockbenchConversion.open(this.getContext(), this.data.getId(), () -> this.setGeometryMode(true));

            return;
        }

        if (enabled && !this.geometry.bind(this.data.getId())) return;
        this.geometryMode = enabled;
        this.showEquipmentPreview(false);
        this.preview.setFirstPerson(false, false);
        this.preview.setGeometry(enabled ? this.geometry : null);
        this.applyModePanels();
        if (!enabled) this.refill();
        this.dock.installDragHandles();
        this.host.activate(enabled ? "properties" : "general");
        this.dock.setup(true);
    }

    private void applyModePanels()
    {
        this.settingsPanels.values().forEach(panel -> panel.setVisible(false));
        this.geometryPanels.values().forEach(panel -> panel.setVisible(false));
        this.panels.clear();
        this.panels.putAll(this.geometryMode ? this.geometryPanels : this.settingsPanels);
    }

    void activateProperties(String id)
    {
        this.setGeometryMode("properties".equals(id));
        String selected = "properties".equals(id) && !this.geometryMode ? "general" : id;
        this.host.activate(selected);
        this.dock.setup(true);
        this.showEquipmentPreview("equipment".equals(selected));
    }

    @Override
    public void fillToolsMenu(ContextMenuManager menu)
    {
        menu.action(Icons.BLOCK, UIKeys.UI_CREATOR_GEOMETRY, () -> this.setGeometryMode(true));
        menu.action(Icons.GEAR, UIKeys.CONFIG_TITLE, () -> this.setGeometryMode(false));

        if (this.data != null)
        {
            menu.action(Icons.UPLOAD, UIKeys.MODELS_BLOCKBENCH_EXPORT, this::exportToBlockbench);
        }

        if (this.geometryMode)
        {
            this.geometry.viewport.menu(menu);
            this.geometry.menu(menu);
        }
    }

    private void exportToBlockbench()
    {
        if (this.hasUnsavedChanges())
        {
            this.getContext().notifyError(UIKeys.MODELS_BLOCKBENCH_SAVE_FIRST);

            return;
        }

        BlockbenchExport.open(this.getContext(), this.data.getId());
    }

    @Override
    public void disappear()
    {
        this.geometry.tree.cancel();
        this.geometry.viewport.stop();
        super.disappear();
    }

    @Override
    protected boolean hasSidebar()
    {
        return false;
    }

    @Override
    public void fillLayoutMenu(ContextMenuManager menu)
    {
        menu.action(this.host.isLayoutLocked() ? Icons.LOCKED : Icons.UNLOCKED,
            this.host.isLayoutLocked() ? UIKeys.FILM_LAYOUT_UNLOCK : UIKeys.FILM_LAYOUT_LOCK, () ->
        {
            this.host.toggleLock();
            this.dock.setup(true);
        });
        menu.action(Icons.REFRESH, UIKeys.FILM_LAYOUT_RESET, () ->
        {
            this.dock.pushLayoutUndoSnapshot();
            this.host.reset();
            this.dock.setup(true);
        });
    }

    @Override
    public ContentType getType()
    {
        return ContentType.MODELS;
    }

    @Override
    protected IKey getTitle()
    {
        return UIKeys.SELECTION_MODEL_EDITOR;
    }

    @Override
    public Icon getTabIcon(DataTab tab)
    {
        return Icons.BLOCK;
    }

    @Override
    protected boolean shouldAutoOpenListOnFirstResize()
    {
        return false;
    }

    @Override
    protected void openDataManager()
    {
        openPicker(this.dashboard);
    }

    @Override
    public void requestNames()
    {}

    @Override
    public void requestData(String id)
    {
        try
        {
            ModelSettings cached = this.documents.get(id);
            if (cached != null && cached.toData().equals(this.saved.get(id))
                && !BBSModClient.getModels().readOwnConfig(id).equals(this.onDisk.get(id)))
            {
                this.documents.remove(id);
            }
            if (!this.documents.containsKey(id))
            {
                this.getType().getRepository().load(id, value ->
                {
                    ModelSettings settings = (ModelSettings) value;
                    this.documents.put(id, settings);
                    this.histories.put(id, new ModelSettingsHistory());
                    this.saved.put(id, settings.toData().asMap());
                    this.onDisk.put(id, BBSModClient.getModels().readOwnConfig(id));
                });
            }
            this.fill(this.documents.get(id));
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.fill(null);
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    /** A model made from the home arrives without going through {@code requestData}, so what is kept of an open model is started here. */
    private void adopt(ModelSettings settings)
    {
        if (settings != null && !this.documents.containsKey(settings.getId()))
        {
            this.documents.put(settings.getId(), settings);
            this.histories.put(settings.getId(), new ModelSettingsHistory());
            this.saved.put(settings.getId(), settings.toData().asMap());
            this.onDisk.put(settings.getId(), BBSModClient.getModels().readOwnConfig(settings.getId()));
        }
    }

    @Override
    protected void fillData(ModelSettings settings)
    {
        this.adopt(settings);
        this.recheck = true;
        this.geometryEdited = false;
        this.geometry.viewport.stop();
        this.preview.setSettings(settings);
        if (this.geometryMode && !this.geometry.bind(settings == null ? null : settings.getId())) this.geometryMode = false;
        this.preview.setGeometry(this.geometryMode ? this.geometry : null);
        this.applyModePanels();
        this.refill();
        if (settings != null)
        {
            this.dock.setup(true);
        }
    }

    @Override
    public void refill()
    {
        this.generalFields.fill(this.data);
        this.equipmentFields.fill(this.data);
        this.animations.fill(this.data);
        this.preview.dirty();
    }

    void showEquipmentPreview(boolean equipment)
    {
        if (equipment)
        {
            this.equipmentFields.activatePreview();
        }
        else
        {
            this.equipmentFields.deactivatePreview();
        }
    }

    @Override
    public void beginChange()
    {
        if (this.data != null)
        {
            this.histories.get(this.data.getId()).begin(this.data);
        }
    }

    @Override
    public void endChange()
    {
        if (this.data != null)
        {
            this.recheck = true;
            this.histories.get(this.data.getId()).end(this.data);
            this.preview.dirty();
        }
    }

    @Override
    public void change(Runnable change)
    {
        this.beginChange();
        change.run();
        this.endChange();
    }

    @Override
    public void pickTexture()
    {
        if (this.data == null)
        {
            return;
        }
        ModelSettings settings = this.data;
        UITexturePicker picker = UITexturePicker.open(this.getContext(), this.preview.texture(),
            link -> this.change(() -> settings.texture.set(link)));
        if (picker != null)
        {
            picker.previewModel(settings.getId());
        }
    }

    public void history(boolean redo)
    {
        if (this.geometryMode)
        {
            this.geometry.history(redo);
            return;
        }
        if (this.data != null)
        {
            ModelSettingsHistory history = this.histories.get(this.data.getId());
            if (redo ? history.redo(this.data) : history.undo(this.data))
            {
                this.recheck = true;
                this.refill();
            }
        }
    }

    void markGeometryEdited()
    {
        this.geometryEdited = true;
    }

    @Override
    protected boolean supportsDirtyTracking()
    {
        return true;
    }

    @Override
    public boolean hasUnsavedChanges()
    {
        if (this.data == null)
        {
            return false;
        }

        if (this.recheck)
        {
            this.unsaved = !this.data.toData().asMap().equals(this.saved.get(this.data.getId()));
            this.recheck = false;
        }

        return this.unsaved || this.geometryEdited;
    }

    @Override
    public void forceSave()
    {
        if (this.data == null) return;
        MapType state = this.data.toData().asMap();
        boolean changed = !state.equals(this.saved.get(this.data.getId()));
        try
        {
            if (changed && !BBSModClient.getModels().readOwnConfig(this.data.getId()).equals(this.onDisk.get(this.data.getId())))
            {
                throw new IllegalStateException("Model config changed outside this document: " + this.data.getId());
            }
            this.geometry.save();
            this.geometryEdited = false;
            this.recheck = true;
            if (changed)
            {
                this.getType().getRepository().save(this.data.getId(), state);
                this.saved.put(this.data.getId(), state);
                this.onDisk.put(this.data.getId(), BBSModClient.getModels().readOwnConfig(this.data.getId()));
            }
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.dropSaveConfirmation();
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    @Override
    protected boolean canSave(UIContext context)
    {
        return false;
    }

    @Override
    public void render(UIContext context)
    {
        /* What is being typed is not taken away */
        if (this.animations.isOutdated(this.data) && !context.isFocused())
        {
            this.refill();
        }

        this.homeBackground.render(context, this.area);
        super.render(context);
    }

    @Override
    public void resize()
    {
        super.resize();
        if (this.dock != null)
        {
            this.dock.syncSplitterHandleBoundsIfReady();
        }
    }
}
