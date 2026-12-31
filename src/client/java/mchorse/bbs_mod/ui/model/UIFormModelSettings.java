package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.models.editor.ModelSettingsHistory;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * The settings of a model (general, equipment and animations) edited from inside the form editor, with the same sections the
 * dashboard panel uses. The geometry editor stays in the dashboard panel.
 */
public final class UIFormModelSettings extends UIElement implements IModelSettingsHost
{
    private static final int LEFT_WIDTH = 240;
    private static final int RIGHT_WIDTH = 260;
    private static final int TAB_HEIGHT = 20;

    private final UIHomeBackground homeBackground = new UIHomeBackground();
    private final UIModelSettingsPreview preview = new UIModelSettingsPreview();
    private final UIScrollView general = UI.scrollView(5, 5);
    private final UIScrollView equipment = UI.scrollView(5, 5);
    private final UIModelAnimations animations = new UIModelAnimations(this);
    private final UIModelSettingsGeneral generalFields = new UIModelSettingsGeneral(this, this.general);
    private final UIModelEquipment equipmentFields = new UIModelEquipment(this, this.equipment);
    private final UIElement rightPanel = new UIElement();

    private ModelSettings settings;
    private ModelSettingsHistory history;
    private MapType saved;
    private MapType onDisk;
    private boolean showEquipment = true;

    public UIFormModelSettings()
    {
        this.preview.relative(this).x(LEFT_WIDTH).w(1F, -(LEFT_WIDTH + RIGHT_WIDTH)).h(1F);

        this.general.relative(this).w(LEFT_WIDTH).h(1F);
        this.rightPanel.relative(this).x(1F, -RIGHT_WIDTH).w(RIGHT_WIDTH).h(1F);

        UIButton equipmentTab = new UIButton(UIKeys.MODEL_BLOCKS_EQUIPMENT, (b) -> this.showTab(true));
        UIButton animationsTab = new UIButton(UIKeys.FORMS_EDITORS_ACTIONS_ANIMATIONS, (b) -> this.showTab(false));
        UITabStrip tabs = new UITabStrip(ScrollDirection.HORIZONTAL).active(() -> this.showEquipment ? 0 : 1).fixed();
        UIIcon save = new UIIcon(Icons.SAVED, (b) -> this.save());

        save.tooltip(UIKeys.GENERAL_SAVE, Direction.BOTTOM);

        for (UIButton tab : new UIButton[] {equipmentTab, animationsTab})
        {
            tab.background(false).w((RIGHT_WIDTH - TAB_HEIGHT) / 2).h(TAB_HEIGHT);
            tabs.addTab(tab);
        }

        tabs.relative(this.rightPanel).w(1F, -TAB_HEIGHT).h(TAB_HEIGHT);
        save.relative(this.rightPanel).x(1F, -TAB_HEIGHT).wh(TAB_HEIGHT, TAB_HEIGHT);
        this.equipment.relative(this.rightPanel).y(TAB_HEIGHT + 2).w(1F).h(1F, -(TAB_HEIGHT + 2));
        this.animations.view.relative(this.rightPanel).y(TAB_HEIGHT + 2).w(1F).h(1F, -(TAB_HEIGHT + 2));
        this.rightPanel.add(tabs, save, this.equipment, this.animations.view);

        this.add(this.preview, this.general, this.rightPanel);
        this.add(new UIUndoKeys(() -> this.history(false), () -> this.history(true)).full(this));
        this.showTab(true);
        this.refill();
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

        this.preview.setSettings(this.settings);
        this.refill();
    }

    public boolean hasUnsavedChanges()
    {
        return this.settings != null && !this.settings.toData().asMap().equals(this.saved);
    }

    /** Called when the editor is shown or hidden: the equipment preview only shows while its tab is in front. */
    public void setActive(boolean active)
    {
        if (active && this.showEquipment)
        {
            this.equipmentFields.activatePreview();
        }
        else
        {
            this.equipmentFields.deactivatePreview();
        }
    }

    public void save()
    {
        if (this.settings == null || !this.hasUnsavedChanges())
        {
            return;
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
            this.onDisk = BBSModClient.getModels().readOwnConfig(id);
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    public void history(boolean redo)
    {
        if (this.settings != null && (redo ? this.history.redo(this.settings) : this.history.undo(this.settings)))
        {
            this.refill();
        }
    }

    private void showTab(boolean equipment)
    {
        this.showEquipment = equipment;
        this.equipment.setVisible(equipment);
        this.animations.view.setVisible(!equipment);

        if (this.isVisible())
        {
            this.setActive(true);
            this.rightPanel.resize();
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

        context.batcher.box(this.general.area.x, this.general.area.y, this.general.area.ex(), this.general.area.ey(), Colors.A50);
        context.batcher.box(this.rightPanel.area.x, this.rightPanel.area.y, this.rightPanel.area.ex(), this.rightPanel.area.ey(), Colors.A50);

        super.render(context);
    }
}
