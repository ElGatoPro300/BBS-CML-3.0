package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureParts;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIBiomePickerOverlay;
import mchorse.bbs_mod.ui.forms.editors.utils.UIStructureOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.List;
import java.util.function.Consumer;

/**
 * UIStructureFormPanel
 *
 * Properties panel for StructureForm: structure template picker & reload, palette/overrides,
 * biome selector, color & lighting controls, rendering/entity options, and reveal/slicing animation.
 */
public class UIStructureFormPanel extends UIFormPanel<StructureForm>
{
    /** From how many blocks on it asks before separating them, and how many it separates at most. */
    private static final int MANY_PARTS = 50;
    private static final int MAX_PARTS = 200;

    public UIButton pickStructure;
    public UIButton reloadStructure;
    public UITextbox structure;
    public UITrackpad paletteIndex;
    public UITextbox blockOverrides;

    public UIButton pickBiome;
    public UITextbox biome;

    public UIColor color;
    public UIToggle emitLight;
    public UITrackpad lightIntensity;
    public UIToggle tintBlockEntities;

    public UIToggle renderFluid;
    public UIToggle solidHitbox;
    public UIToggle skyOcclusion;
    public UIToggle animateBlockEntities;
    public UIToggle renderEntities;

    public UIButton separate;
    public UIButton restore;

    public UITrackpad repeatX;
    public UITrackpad repeatY;
    public UITrackpad repeatZ;

    public UITrackpad revealProgress;
    public UICirculate revealAxis;
    public UIToggle capCutFaces;
    public UITrackpad clipMinX;
    public UITrackpad clipMinY;
    public UITrackpad clipMinZ;
    public UITrackpad clipMaxX;
    public UITrackpad clipMaxY;
    public UITrackpad clipMaxZ;

    public UISection structureSection;
    public UISection colorSection;
    public UISection optionsSection;
    public UISection repeatSection;
    public UISection slicingSection;

    public UIStructureFormPanel(UIForm editor)
    {
        super(editor);

        /* Structure file selection & reload */
        this.pickStructure = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_STRUCTURE, (b) -> this.openStructurePicker());
        this.reloadStructure = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_RELOAD, (b) -> StructureManager.reload());
        this.structure = new UITextbox(256, (s) -> this.form.structure.set(s)).path().border();
        this.paletteIndex = new UITrackpad((v) -> this.form.paletteIndex.set(v.intValue())).limit(0, 256, true);
        this.blockOverrides = new UITextbox(2048, (s) -> this.form.blockOverrides.set(s)).border();

        /* Biome selection */
        this.pickBiome = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_BIOME, (b) -> this.openBiomePicker());
        this.biome = new UITextbox(100, (s) -> this.form.biome.set(s)).path().border();

        /* Color & Lighting */
        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.emitLight = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT, (t) -> this.form.emitLight.set(t.getValue()));
        this.lightIntensity = new UITrackpad((v) -> this.form.lightIntensity.set(v.intValue())).limit(0, 15, true);
        this.tintBlockEntities = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_TINT_BLOCK_ENTITIES, (t) -> this.form.tintBlockEntities.set(t.getValue()));

        /* Options */
        this.renderFluid = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_FLUID, (t) -> this.form.renderFluid.set(t.getValue()));
        this.solidHitbox = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_HITBOX, (t) -> this.form.solidHitbox.set(t.getValue()));
        this.skyOcclusion = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_SKY_OCCLUSION, (t) -> this.form.skyOcclusion.set(t.getValue()));
        this.animateBlockEntities = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_ANIMATE_BLOCK_ENTITIES, (t) -> this.form.animateBlockEntities.set(t.getValue()));
        this.renderEntities = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_RENDER_ENTITIES, (t) -> this.form.renderEntities.set(t.getValue()));

        /* Blocks that move as body parts */
        this.separate = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE, (b) -> this.openSeparate());
        this.restore = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_RESTORE, (b) -> this.openRestore());
        this.separate.tooltip(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE_TOOLTIP);

        /* Copies side by side */
        this.repeatX = new UITrackpad((v) -> this.form.repeatX.set(v.intValue())).limit(1, 64, true);
        this.repeatY = new UITrackpad((v) -> this.form.repeatY.set(v.intValue())).limit(1, 64, true);
        this.repeatZ = new UITrackpad((v) -> this.form.repeatZ.set(v.intValue())).limit(1, 64, true);

        /* Reveal & Clip Box */
        this.revealProgress = new UITrackpad((v) -> this.form.revealProgress.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.revealAxis = new UICirculate((b) -> this.form.revealAxis.set(b.getValue()));
        this.revealAxis.addLabel(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_AXIS_Y);
        this.revealAxis.addLabel(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_AXIS_X);
        this.revealAxis.addLabel(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_AXIS_Z);
        this.revealAxis.addLabel(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_AXIS_ORDER);
        this.capCutFaces = new UIToggle(UIKeys.FORMS_EDITORS_STRUCTURE_CAP_CUT_FACES, (t) -> this.form.capCutFaces.set(t.getValue()));

        this.clipMinX = new UITrackpad((v) -> this.form.clipMinX.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.clipMinY = new UITrackpad((v) -> this.form.clipMinY.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.clipMinZ = new UITrackpad((v) -> this.form.clipMinZ.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.clipMaxX = new UITrackpad((v) -> this.form.clipMaxX.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.clipMaxY = new UITrackpad((v) -> this.form.clipMaxY.set(v.floatValue())).limit(0, 1).increment(0.05D);
        this.clipMaxZ = new UITrackpad((v) -> this.form.clipMaxZ.set(v.floatValue())).limit(0, 1).increment(0.05D);

        /* Assemble Sections */
        this.structureSection = new UISection(
            UIKeys.FORMS_EDITORS_STRUCTURE_TITLE,
            UI.row(this.pickStructure, this.reloadStructure),
            this.structure.marginTop(4),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_PALETTE_INDEX).marginTop(6),
            this.paletteIndex.marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_BLOCK_OVERRIDES).marginTop(6),
            this.blockOverrides.marginTop(2),
            this.pickBiome.marginTop(8),
            this.biome.marginTop(4)
        );

        this.colorSection = new UISection(
            UIKeys.FORMS_EDITORS_MODEL_COLORS,
            this.color,
            this.emitLight.marginTop(8),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_LIGHT_INTENSITY_LABEL).marginTop(4),
            this.lightIntensity.marginTop(2),
            this.tintBlockEntities.marginTop(6)
        );

        this.optionsSection = new UISection(
            UIKeys.FORMS_EDITORS_STRUCTURE_OPTIONS,
            this.renderFluid,
            this.solidHitbox.marginTop(4),
            this.skyOcclusion.marginTop(4),
            this.animateBlockEntities.marginTop(4),
            this.renderEntities.marginTop(4),
            this.separate.marginTop(8),
            this.restore.marginTop(4)
        );

        this.repeatSection = new UISection(
            UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SECTION,
            UI.label(UIKeys.FORMS_EDITORS_BLOCK_REPEAT_COUNT),
            UI.row(this.repeatX, this.repeatY, this.repeatZ).marginTop(2)
        );

        this.slicingSection = new UISection(
            UIKeys.FORMS_EDITORS_STRUCTURE_SLICING_SECTION,
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_PROGRESS),
            this.revealProgress.marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_REVEAL_AXIS).marginTop(6),
            this.revealAxis.marginTop(2),
            this.capCutFaces.marginTop(6),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_CLIP_MIN).marginTop(6),
            UI.row(this.clipMinX, this.clipMinY, this.clipMinZ).marginTop(2),
            UI.label(UIKeys.FORMS_EDITORS_STRUCTURE_CLIP_MAX).marginTop(6),
            UI.row(this.clipMaxX, this.clipMaxY, this.clipMaxZ).marginTop(2)
        );

        this.options.add(
            this.structureSection,
            this.colorSection.marginTop(4),
            this.optionsSection.marginTop(4),
            this.repeatSection.marginTop(4),
            this.slicingSection.marginTop(4)
        );
    }

    private void openSeparate()
    {
        List<StructureParts.Moving> blocks = StructureParts.find(this.form);

        if (blocks.isEmpty())
        {
            this.getContext().notifyInfo(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE_NONE);

            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIStructurePartsOverlayPanel(blocks, this::separate), 0.5F, 0.7F);
    }

    private void separate(List<StructureParts.Moving> blocks)
    {
        if (blocks.size() > MAX_PARTS)
        {
            this.getContext().notifyError(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE_MAX.format(MAX_PARTS));
        }
        else if (blocks.size() >= MANY_PARTS)
        {
            this.confirm(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE, UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE_MANY.format(blocks.size()), (form) -> StructureParts.separate(form, blocks));
        }
        else
        {
            this.edit((form) -> StructureParts.separate(form, blocks));
        }
    }

    private void openRestore()
    {
        if (!this.form.hiddenBlocks.get().isEmpty())
        {
            this.confirm(UIKeys.FORMS_EDITORS_STRUCTURE_RESTORE, UIKeys.FORMS_EDITORS_STRUCTURE_RESTORE_CONFIRM, StructureParts::restore);
        }
    }

    private void confirm(IKey title, IKey message, Consumer<StructureForm> callback)
    {
        UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(title, message, (confirmed) ->
        {
            if (confirmed)
            {
                this.edit(callback);
            }
        }));
    }

    private void edit(Consumer<StructureForm> callback)
    {
        BaseValue.edit(this.form, callback);
        this.editor.editor.refreshFormList();
    }

    private void openStructurePicker()
    {
        UIStructureOverlayPanel overlay = new UIStructureOverlayPanel(
            UIKeys.FORMS_EDITORS_STRUCTURE_PICK_STRUCTURE,
            (value) ->
            {
                this.form.structure.set(value);
                this.structure.setText(value);
            }
        );

        overlay.setValue(this.form.structure.get());
        UIOverlay.addOverlay(this.getContext(), overlay, 0.62F, 0.72F);
    }

    private void openBiomePicker()
    {
        UIBiomePickerOverlay.open(this.getContext(), this.form.biome.get(), (value) ->
        {
            this.form.biome.set(value);
            this.biome.setText(value);
        });
    }

    @Override
    public void startEdit(StructureForm form)
    {
        super.startEdit(form);

        this.structure.setText(this.form.structure.get());
        this.paletteIndex.setValue(this.form.paletteIndex.get());
        this.blockOverrides.setText(this.form.blockOverrides.get());
        this.biome.setText(this.form.biome.get());
        this.color.setColor(this.form.color.get().getARGBColor());
        this.emitLight.setValue(this.form.emitLight.get());
        this.lightIntensity.setValue(this.form.lightIntensity.get());
        this.tintBlockEntities.setValue(this.form.tintBlockEntities.get());

        this.renderFluid.setValue(this.form.renderFluid.get());
        this.solidHitbox.setValue(this.form.solidHitbox.get());
        this.skyOcclusion.setValue(this.form.skyOcclusion.get());
        this.animateBlockEntities.setValue(this.form.animateBlockEntities.get());
        this.renderEntities.setValue(this.form.renderEntities.get());

        this.repeatX.setValue(this.form.repeatX.get());
        this.repeatY.setValue(this.form.repeatY.get());
        this.repeatZ.setValue(this.form.repeatZ.get());

        this.revealProgress.setValue(this.form.revealProgress.get());
        this.revealAxis.setValue(this.form.revealAxis.get());
        this.capCutFaces.setValue(this.form.capCutFaces.get());
        this.clipMinX.setValue(this.form.clipMinX.get());
        this.clipMinY.setValue(this.form.clipMinY.get());
        this.clipMinZ.setValue(this.form.clipMinZ.get());
        this.clipMaxX.setValue(this.form.clipMaxX.get());
        this.clipMaxY.setValue(this.form.clipMaxY.get());
        this.clipMaxZ.setValue(this.form.clipMaxZ.get());
    }
}
