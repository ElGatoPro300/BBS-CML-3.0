package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.models.editor.ModelSettingsHistory;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomePropertiesPanel;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.utils.SaveFlash;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The settings of a model (general, equipment and animations) edited from inside the form editor, with the same sections the
 * dashboard panel uses, docked as there. The geometry editor stays in the dashboard panel.
 */
public final class UIFormModelSettings extends UIElement implements IModelSettingsHost
{
    private static final int BAR_HEIGHT = 20;

    final UIElement dockArea = new UIElement();
    final Map<String, UIElement> panels = new LinkedHashMap<>();

    private final UIHomeBackground homeBackground = new UIHomeBackground();
    private final UIModelSettingsPreview preview = new UIModelSettingsPreview();
    private final UIScrollView general = UI.scrollView(5, 5);
    private final UIScrollView equipment = UI.scrollView(5, 5);
    private final UIModelAnimations animations = new UIModelAnimations(this);
    private final UIModelSettingsGeneral generalFields = new UIModelSettingsGeneral(this, this.general);
    private final UIModelEquipment equipmentFields = new UIModelEquipment(this, this.equipment);
    private final UIElement equipmentPanel = new UIHomePropertiesPanel(this.equipment);
    private final FormModelDock host = new FormModelDock(this);
    private final FilmDockLayout dock = new FilmDockLayout(this.host);
    private final UIElement bar = new UIElement();
    /** Runs after the panels move, for what stands over them. */
    private Runnable layoutCallback;

    private ModelSettings settings;
    private ModelSettingsHistory history;
    private MapType saved;
    private MapType onDisk;
    private boolean active;
    /** Whether the settings have to be compared with what was saved again, and the answer of the last comparison. */
    private boolean recheck = true;
    private boolean unsaved;
    private final UIIcon saveIcon;
    private final SaveFlash saveFlash = new SaveFlash();

    public UIFormModelSettings()
    {
        UILabel name = UI.label(() -> this.settings == null ? "" : this.settings.getId(), BAR_HEIGHT);
        UIIcon layout = new UIIcon(Icons.LAYOUT, (b) -> this.getContext().replaceContextMenu((menu) -> this.host.fillLayoutMenu(menu, this.dock)));

        this.saveIcon = new UIIcon(() -> this.hasUnsavedChanges() ? Icons.SAVE : Icons.SAVED, (b) -> this.saveManually());
        this.saveIcon.tooltip(UIKeys.GENERAL_SAVE_SHORTCUT, Direction.LEFT);
        layout.tooltip(UIKeys.FILM_WORKSPACE_LAYOUT, Direction.LEFT);

        this.bar.relative(this).w(1F).h(BAR_HEIGHT);
        name.labelAnchor(0F, 0.5F).relative(this.bar).x(6).w(1F, -BAR_HEIGHT * 2 - 12).h(1F);
        layout.relative(this.bar).x(1F, -BAR_HEIGHT * 2).wh(BAR_HEIGHT, BAR_HEIGHT);
        this.saveIcon.relative(this.bar).x(1F, -BAR_HEIGHT).wh(BAR_HEIGHT, BAR_HEIGHT);
        this.bar.add(name, layout, this.saveIcon);

        this.panels.put("preview", this.preview);
        this.panels.put("general", new UIHomePropertiesPanel(this.general));
        this.panels.put("equipment", this.equipmentPanel);
        this.panels.put("animations", new UIHomePropertiesPanel(this.animations.view));

        this.dockArea.relative(this).y(BAR_HEIGHT).w(1F).h(1F, -BAR_HEIGHT);
        this.panels.values().forEach(this.dockArea::add);
        this.dockArea.add(new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();
        this.keys().register(Keys.DOCK_MAXIMIZE, this.dock::toggleMaximizeUnderCursor);
        this.keys().register(Keys.DOCK_UNDO_LAYOUT, this.dock::undoLayout);

        this.add(this.bar, this.dockArea);
        this.add(new UIUndoKeys(() -> this.history(false), () -> this.history(true)).full(this));

        /* Over the rest and while something is typed, as the undo */
        UIElement saveKeys = new UIElement().noCulling();

        saveKeys.keys().ignoreFocus().register(Keys.SAVE, this::saveManually).active(() -> this.settings != null);
        this.add(saveKeys);
        this.refill();
    }

    public void onLayout(Runnable callback)
    {
        this.layoutCallback = callback;
    }

    /** Opens the settings of a model, keeping the ones already open when the model is the same and nothing else wrote its file. */
    public void open(String modelId)
    {
        if (modelId == null || modelId.isEmpty())
        {
            this.settings = null;
            this.refill();

            return;
        }

        if (this.settings != null && this.settings.getId().equals(modelId)
            && (this.hasUnsavedChanges() || BBSModClient.getModels().readOwnConfig(modelId).equals(this.onDisk)))
        {
            return;
        }

        try
        {
            ContentType.MODELS.getRepository().load(modelId, (value) ->
            {
                this.settings = (ModelSettings) value;
                this.history = new ModelSettingsHistory();
                this.saved = this.settings.toData().asMap();
                this.onDisk = BBSModClient.getModels().readOwnConfig(modelId);
            });
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.settings = null;
        }

        this.recheck = true;
        this.preview.setSettings(this.settings);
        this.refill();
        this.dock.setup(true);
    }

    public boolean hasUnsavedChanges()
    {
        if (this.settings == null)
        {
            return false;
        }

        if (this.recheck)
        {
            this.unsaved = !this.settings.toData().asMap().equals(this.saved);
            this.recheck = false;
        }

        return this.unsaved;
    }

    /** Called when the editor is shown or hidden. */
    public void setActive(boolean active)
    {
        this.active = active;
        this.updateEquipmentPreview();
    }

    /** The armor and the items are on the model only while their panel is seen. */
    void updateEquipmentPreview()
    {
        if (this.active && this.equipmentPanel.isVisible())
        {
            this.equipmentFields.activatePreview();
        }
        else
        {
            this.equipmentFields.deactivatePreview();
        }
    }

    /** A save the user asked for (the shortcut or the icon): the same save, confirmed as the one of a film. */
    private void saveManually()
    {
        if (this.settings != null && this.save())
        {
            this.saveFlash.start();
        }
    }

    /** @return whether what is on the disk is what is edited */
    public boolean save()
    {
        this.recheck = true;

        if (!this.hasUnsavedChanges())
        {
            return true;
        }

        String id = this.settings.getId();
        MapType state = this.settings.toData().asMap();

        try
        {
            if (!BBSModClient.getModels().readOwnConfig(id).equals(this.onDisk))
            {
                throw new IllegalStateException("Model config changed outside this document: " + id);
            }

            ContentType.MODELS.getRepository().save(id, state);
            this.saved = state;
            this.recheck = true;
            this.onDisk = BBSModClient.getModels().readOwnConfig(id);

            return true;
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);

            return false;
        }
    }

    public void history(boolean redo)
    {
        if (this.settings != null && (redo ? this.history.redo(this.settings) : this.history.undo(this.settings)))
        {
            this.recheck = true;
            this.refill();
        }
    }

    @Override
    public UIModelSettingsPreview preview()
    {
        return this.preview;
    }

    @Override
    public void beginChange()
    {
        if (this.settings != null)
        {
            this.history.begin(this.settings);
        }
    }

    @Override
    public void endChange()
    {
        if (this.settings != null)
        {
            this.recheck = true;
            this.history.end(this.settings);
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
        if (this.settings == null)
        {
            return;
        }

        ModelSettings target = this.settings;
        UITexturePicker picker = UITexturePicker.open(this.getContext(), this.preview.texture(), (link) -> this.change(() -> target.texture.set(link)));

        if (picker != null)
        {
            picker.previewModel(target.getId());
        }
    }

    @Override
    public void refill()
    {
        this.generalFields.fill(this.settings);
        this.equipmentFields.fill(this.settings);
        this.animations.fill(this.settings);
        this.preview.dirty();
    }

    @Override
    public void render(UIContext context)
    {
        /* What is being typed is not taken away */
        if (this.animations.isOutdated(this.settings) && !context.isFocused())
        {
            this.refill();
        }

        /* What is behind is the form editor, or the world when a model block is edited */
        this.homeBackground.render(context, this.area);

        this.bar.area.render(context.batcher, BBSSettings.surfaceDark());
        this.saveFlash.render(context, this.saveIcon.area);

        super.render(context);
    }

    @Override
    public void resize()
    {
        super.resize();
        this.dock.syncSplitterHandleBoundsIfReady();

        if (this.layoutCallback != null)
        {
            this.layoutCallback.run();
        }
    }
}
