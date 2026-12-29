package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIBlockStateEditor;
import mchorse.bbs_mod.ui.forms.editors.utils.UIBiomePickerOverlay;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.world.level.block.state.BlockState;

public class UIBlockFormPanel extends UIFormPanel<BlockForm>
{
    public UIColor color;
    public UIBlockStateEditor stateEditor;
    public UIButton pickBiome;
    public UITextbox biome;
    public UIToggle emitLight;
    public UITrackpad lightIntensity;
    public UIToggle renderFluid;
    public UITrackpad destroyStage;
    public UITrackpad openProgress;
    public UITextbox blockEntityNbt;

    public UITrackpad repeatX;
    public UITrackpad repeatY;
    public UITrackpad repeatZ;
    public UIToggle repeatSymmetricX;
    public UIToggle repeatSymmetricY;
    public UIToggle repeatSymmetricZ;
    public UITrackpad repeatSpacing;
    public UIToggle repeatHollow;
    public UIToggle randomModels;

    public UISection colorSection;
    public UISection blockSection;
    public UISection repeatSection;
    public UISection optionsSection;

    public UIBlockFormPanel(UIForm editor)
    {
        super(editor);

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.stateEditor = new UIBlockStateEditor((blockState) -> this.form.blockState.set(blockState));

        this.pickBiome = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_BIOME, (b) ->
            UIBiomePickerOverlay.open(this.getContext(), this.form.biome.get(), (value) ->
            {
                this.form.biome.set(value);
                this.biome.setText(value);
            })
        );
        this.biome = new UITextbox(100, (s) -> this.form.biome.set(s)).path().border();

        this.emitLight = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT, (t) -> this.form.emitLight.set(t.getValue()));
        this.lightIntensity = new UITrackpad((v) -> this.form.lightIntensity.set(v.intValue())).limit(0, 15, true);

        this.renderFluid = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_FLUID, (t) -> this.form.renderFluid.set(t.getValue()));
        this.destroyStage = new UITrackpad((v) -> this.form.destroyStage.set(v.floatValue())).limit(0, 10).increment(1D);
        this.openProgress = new UITrackpad((v) -> this.form.openProgress.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.blockEntityNbt = new UITextbox(2048, (s) -> this.form.blockEntityNbt.set(s)).border();

        this.repeatX = new UITrackpad((v) -> this.form.repeatX.set(v.intValue())).limit(1, 64, true);
        this.repeatY = new UITrackpad((v) -> this.form.repeatY.set(v.intValue())).limit(1, 64, true);
        this.repeatZ = new UITrackpad((v) -> this.form.repeatZ.set(v.intValue())).limit(1, 64, true);
        this.repeatSymmetricX = new UIToggle(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_X, (t) -> this.form.repeatSymmetricX.set(t.getValue()));
        this.repeatSymmetricY = new UIToggle(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_Y, (t) -> this.form.repeatSymmetricY.set(t.getValue()));
        this.repeatSymmetricZ = new UIToggle(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_Z, (t) -> this.form.repeatSymmetricZ.set(t.getValue()));
        this.repeatSpacing = new UITrackpad((v) -> this.form.repeatSpacing.set(v.floatValue())).limit(0, 16).increment(0.1D);
        this.repeatHollow = new UIToggle(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_HOLLOW, (t) -> this.form.repeatHollow.set(t.getValue()));
        this.randomModels = new UIToggle(UIKeys.FORMS_EDITORS_BLOCK_RANDOM_MODELS, (t) -> this.form.randomModels.set(t.getValue()));

        this.colorSection = new UISection(
            UIKeys.FORMS_EDITORS_MODEL_COLORS,
            this.color,
            this.emitLight.marginTop(8),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT_INTENSITY_LABEL).marginTop(4),
            this.lightIntensity.marginTop(2)
        );
        this.blockSection = new UISection(
            UIKeys.FORMS_EDITORS_BLOCK_TITLE,
            this.stateEditor,
            this.pickBiome.marginTop(8),
            this.biome.marginTop(4)
        );
        this.repeatSection = new UISection(
            UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SECTION,
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_COUNT),
            UI.row(this.repeatX, this.repeatY, this.repeatZ).marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYMMETRY).marginTop(6),
            UI.row(this.repeatSymmetricX, this.repeatSymmetricY, this.repeatSymmetricZ).marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SPACING).marginTop(6),
            this.repeatSpacing.marginTop(2),
            this.repeatHollow.marginTop(6),
            this.randomModels.marginTop(6)
        );
        this.optionsSection = new UISection(
            UIKeys.FORMS_EDITORS_STRUCTURE_OPTIONS,
            this.renderFluid,
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_DESTROY_STAGE).marginTop(6),
            this.destroyStage.marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_OPEN_PROGRESS).marginTop(6),
            this.openProgress.marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_ENTITY_NBT).marginTop(6),
            this.blockEntityNbt.marginTop(2)
        );

        this.options.add(
            this.colorSection,
            this.blockSection.marginTop(4),
            this.repeatSection.marginTop(4),
            this.optionsSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(BlockForm form)
    {
        super.startEdit(form);

        BlockState blockState = this.form.blockState.get();

        this.color.setColor(form.color.get().getARGBColor());
        this.stateEditor.setBlockState(blockState);
        this.biome.setText(form.biome.get());
        this.emitLight.setValue(form.emitLight.get());
        this.lightIntensity.setValue(form.lightIntensity.get());
        this.renderFluid.setValue(form.renderFluid.get());
        this.destroyStage.setValue(form.destroyStage.get());
        this.openProgress.setValue(form.openProgress.get());
        this.blockEntityNbt.setText(form.blockEntityNbt.get());

        this.repeatX.setValue(form.repeatX.get());
        this.repeatY.setValue(form.repeatY.get());
        this.repeatZ.setValue(form.repeatZ.get());
        this.repeatSymmetricX.setValue(form.repeatSymmetricX.get());
        this.repeatSymmetricY.setValue(form.repeatSymmetricY.get());
        this.repeatSymmetricZ.setValue(form.repeatSymmetricZ.get());
        this.repeatSpacing.setValue(form.repeatSpacing.get());
        this.repeatHollow.setValue(form.repeatHollow.get());
        this.randomModels.setValue(form.randomModels.get());
    }
}
