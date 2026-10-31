package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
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
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Configuration editor; widgets, preview rendering and docking have independent collaborators. */
public final class UIModelSettingsPanel extends UIDataDashboardPanel<ModelSettings> implements DashboardWindowActions
{
    final UIModelSettingsPreview preview = new UIModelSettingsPreview();
    final Map<String, UIElement> panels = new LinkedHashMap<>();
    private final UIScrollView general = UI.scrollView(5, 5);
    private final UIScrollView equipment = UI.scrollView(5, 5);
    private final UIModelSettingsGeneral generalFields = new UIModelSettingsGeneral(this, this.general);
    private final UIModelEquipment equipmentFields = new UIModelEquipment(this, this.equipment);
    private final Map<String, ModelSettings> documents = new HashMap<>();
    private final Map<String, ModelSettingsHistory> histories = new HashMap<>();
    private final Map<String, MapType> saved = new HashMap<>();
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
        this.panels.put("preview", this.preview);
        /* Dock resets only the mounting containers, preserving each scroll view's column layout. */
        UIElement generalPanel = this.createPropertiesPanel(this.general);
        UIElement equipmentPanel = this.createPropertiesPanel(this.equipment);
        this.panels.put("general", generalPanel);
        this.panels.put("equipment", equipmentPanel);
        for (UIElement panel : this.panels.values())
        {
            this.editor.add(panel);
        }
        this.editor.add(new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();
        this.add(new UIUndoKeys(() -> this.history(false), () -> this.history(true)).full(this));
        this.keys().register(Keys.DOCK_MAXIMIZE, this.dock::toggleMaximizeUnderCursor);
        this.keys().register(Keys.DOCK_UNDO_LAYOUT, this.dock::undoLayout);
        this.fill(null);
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

    private UIElement createPropertiesPanel(UIScrollView content)
    {
        UIElement panel = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }
                super.render(context);
            }
        };
        content.full(panel);
        panel.add(content);
        return panel;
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
                && !BBSModClient.getModels().readConfig(id).equals(this.saved.get(id)))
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

    @Override
    protected void fillData(ModelSettings settings)
    {
        this.preview.setSettings(settings);
        this.refill();
        if (settings != null)
        {
            this.dock.setup(true);
        }
    }

    void refill()
    {
        this.generalFields.fill(this.data);
        this.equipmentFields.fill(this.data);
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

    void beginChange()
    {
        if (this.data != null)
        {
            this.histories.get(this.data.getId()).begin(this.data);
        }
    }

    void endChange()
    {
        if (this.data != null)
        {
            this.histories.get(this.data.getId()).end(this.data);
            this.preview.dirty();
        }
    }

    void change(Runnable change)
    {
        this.beginChange();
        change.run();
        this.endChange();
    }

    private void history(boolean redo)
    {
        if (this.data != null)
        {
            ModelSettingsHistory history = this.histories.get(this.data.getId());
            if (redo ? history.redo(this.data) : history.undo(this.data))
            {
                this.refill();
            }
        }
    }

    @Override
    public void forceSave()
    {
        if (this.data == null)
        {
            return;
        }
        MapType state = this.data.toData().asMap();
        if (state.equals(this.saved.get(this.data.getId())))
        {
            return;
        }
        try
        {
            if (!BBSModClient.getModels().readConfig(this.data.getId()).equals(this.saved.get(this.data.getId())))
            {
                throw new IllegalStateException("Model config changed outside this document: " + this.data.getId());
            }
            this.getType().getRepository().save(this.data.getId(), state);
            this.saved.put(this.data.getId(), state);
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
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
