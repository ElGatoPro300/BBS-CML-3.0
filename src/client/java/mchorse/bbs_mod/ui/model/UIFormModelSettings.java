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
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.utils.SaveFlash;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * The settings and the geometry of a model edited from inside the form editor, with the same pages the dashboard panel uses, docked as
 * there. The settings save themselves when it closes; the geometry is only written when the user says so, as it is the one of every
 * form with the model.
 */
public final class UIFormModelSettings extends UIElement implements IModelSettingsHost
{
    private static final int BAR_HEIGHT = 20;

    private final UIHomeBackground homeBackground = new UIHomeBackground();
    private final UIModelSettingsPreview preview = new UIModelSettingsPreview();
    private final UIScrollView general = UI.scrollView(5, 5);
    private final UIScrollView equipment = UI.scrollView(5, 5);
    private final UIModelAnimations animations = new UIModelAnimations(this);
    private final UIModelSettingsGeneral generalFields = new UIModelSettingsGeneral(this, this.general);
    private final UIModelEquipment equipmentFields = new UIModelEquipment(this, this.equipment);
    private final ModelDock dock;
    private final UIElement bar = new UIElement();
    private final UIIcon tools;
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
        this.dock = new ModelDock(this, "model.form.tabs.v2", "model.form.geometry.v1", this.general, this.equipment, this.animations.view);

        UILabel name = UI.label(() -> this.settings == null ? "" : this.settings.getId(), BAR_HEIGHT);
        UIIcon layout = new UIIcon(Icons.LAYOUT, (b) -> this.getContext().replaceContextMenu((menu) -> this.dock.fillLayoutMenu(menu)));

        this.saveIcon = new UIIcon(() -> this.hasUnsavedChanges() ? Icons.SAVE : Icons.SAVED, (b) -> this.saveManually());
        this.saveIcon.tooltip(UIKeys.GENERAL_SAVE_SHORTCUT, Direction.LEFT);
        layout.tooltip(UIKeys.FILM_WORKSPACE_LAYOUT, Direction.LEFT);

        this.tools = new UIIcon(Icons.WRENCH, (b) -> this.getContext().replaceContextMenu((menu) -> this.dock.fillGeometryMenu(menu)));
        this.tools.tooltip(UIKeys.MENU_TOOLS, Direction.LEFT);

        this.bar.relative(this).w(1F).h(BAR_HEIGHT);
        name.labelAnchor(0F, 0.5F).relative(this.bar).x(6).w(1F, -BAR_HEIGHT * 3 - 12).h(1F);
        this.tools.relative(this.bar).x(1F, -BAR_HEIGHT * 3).wh(BAR_HEIGHT, BAR_HEIGHT);
        layout.relative(this.bar).x(1F, -BAR_HEIGHT * 2).wh(BAR_HEIGHT, BAR_HEIGHT);
        this.saveIcon.relative(this.bar).x(1F, -BAR_HEIGHT).wh(BAR_HEIGHT, BAR_HEIGHT);
        this.bar.add(name, this.tools, layout, this.saveIcon);

        this.dock.area.relative(this).y(BAR_HEIGHT).w(1F).h(1F, -BAR_HEIGHT);

        this.add(this.bar, this.dock.area);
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
        this.dock.rebind();
        this.refill();
        this.dock.setup();
    }

    public boolean hasUnsavedChanges()
    {
        return this.settings != null && (this.hasUnsavedSettings() || this.hasUnsavedGeometry());
    }

    public boolean hasUnsavedGeometry()
    {
        return this.settings != null && this.dock.geometry.isEdited(this.settings.getId());
    }

    /** The file the geometry is in. */
    public String getGeometryFile()
    {
        return this.dock.geometry.getFile(this.settings.getId());
    }

    /** Leaves the geometry as its file has it. */
    public void discardGeometry()
    {
        this.dock.setGeometryMode(false);
        this.dock.geometry.discard(this.settings);
        this.recheck = true;
    }

    private boolean hasUnsavedSettings()
    {
        if (this.recheck)
        {
            this.unsaved = !this.settings.toData().asMap().equals(this.saved);
            this.recheck = false;
        }

        return this.unsaved;
    }

    /** Called when the editor is shown or hidden. It opens with the settings in front. */
    public void setActive(boolean active)
    {
        this.active = active;

        if (!active)
        {
            this.dock.setGeometryMode(false);
        }

        this.dock.onDockLayoutApplied();
    }

    @Override
    public void showEquipmentPreview(boolean equipment)
    {
        if (this.active && equipment)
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
        if (this.settings != null && this.saveAll())
        {
            this.saveFlash.start();
        }
    }

    /** @return whether what is on the disk is what is edited, the geometry too */
    public boolean saveAll()
    {
        try
        {
            this.dock.geometry.save(this.settings.getId());
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);

            return false;
        }

        return this.save();
    }

    /** @return whether the settings on the disk are the ones that are edited */
    public boolean save()
    {
        this.recheck = true;

        if (this.settings == null || !this.hasUnsavedSettings())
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
        if (this.dock.isGeometryMode())
        {
            this.dock.geometry.history(redo);
        }
        else if (this.settings != null && (redo ? this.history.redo(this.settings) : this.history.undo(this.settings)))
        {
            this.recheck = true;
            this.refill();
        }
    }

    @Override
    public UIElement container()
    {
        return this;
    }

    @Override
    public ModelSettings settings()
    {
        return this.settings;
    }

    /** The settings change with it when a bone gets another name. */
    @Override
    public void geometryEdited()
    {
        this.recheck = true;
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

        this.tools.setVisible(this.dock.isGeometryMode());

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

        if (this.dock != null)
        {
            this.dock.syncHandles();
        }

        if (this.layoutCallback != null)
        {
            this.layoutCallback.run();
        }
    }
}
