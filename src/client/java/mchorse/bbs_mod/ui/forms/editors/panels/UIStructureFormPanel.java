package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIStructureOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;

/**
 * UIStructureFormPanel
 *
 * Properties panel for StructureForm: structure file picker, biome override selector,
 * color & lighting controls, fluid rendering, and collision hitbox options.
 */
public class UIStructureFormPanel extends UIFormPanel<StructureForm>
{
    public UIButton pickStructure;
    public UITextbox structure;

    public UIButton pickBiome;
    public UITextbox biome;

    public UIColor color;
    public UIToggle emitLight;
    public UITrackpad lightIntensity;
    public UIToggle tintBlockEntities;

    public UIToggle renderFluid;
    public UIToggle solidHitbox;

    public UISection structureSection;
    public UISection colorSection;
    public UISection optionsSection;

    public UIStructureFormPanel(UIForm editor)
    {
        super(editor);

        /* Structure file selection */
        this.pickStructure = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_STRUCTURE, (b) -> this.openStructurePicker());
        this.structure = new UITextbox(100, (s) -> this.form.structure.set(s)).path().border();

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

        /* Assemble Sections */
        this.structureSection = new UISection(
            UIKeys.FORMS_EDITORS_STRUCTURE_TITLE,
            this.pickStructure,
            this.structure.marginTop(4),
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
            this.solidHitbox.marginTop(4)
        );

        this.options.add(
            this.structureSection,
            this.colorSection.marginTop(4),
            this.optionsSection.marginTop(4)
        );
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

        UIOverlay.addOverlay(this.getContext(), overlay, 0.4F, 0.6F);
    }

    private void openBiomePicker()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null)
        {
            return;
        }

        Registry<Biome> registry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        List<String> biomes = new ArrayList<>();

        registry.getIds().forEach((id) -> biomes.add(id.toString()));

        UIListOverlayPanel overlay = new UIListOverlayPanel(
            UIKeys.FORMS_EDITORS_STRUCTURE_PICK_BIOME,
            (value) ->
            {
                this.form.biome.set(value);
                this.biome.setText(value);
            }
        );

        overlay.addValues(biomes);
        overlay.setValue(this.form.biome.get());

        UIOverlay.addOverlay(this.getContext(), overlay, 0.35F, 0.5F);
    }

    @Override
    public void startEdit(StructureForm form)
    {
        super.startEdit(form);

        this.structure.setText(this.form.structure.get());
        this.biome.setText(this.form.biome.get());
        this.color.setColor(this.form.color.get().getARGBColor());
        this.emitLight.setValue(this.form.emitLight.get());
        this.lightIntensity.setValue(this.form.lightIntensity.get());
        this.tintBlockEntities.setValue(this.form.tintBlockEntities.get());

        this.renderFluid.setValue(this.form.renderFluid.get());
        this.solidHitbox.setValue(this.form.solidHitbox.get());
    }
}
