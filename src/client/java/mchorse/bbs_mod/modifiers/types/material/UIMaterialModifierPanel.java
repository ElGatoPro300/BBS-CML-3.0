package mchorse.bbs_mod.modifiers.types.material;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.modifiers.material.MaterialModifier;
import mchorse.bbs_mod.modifiers.material.MaterialModifierType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Inspector for {@link MaterialModifier}: exposes the five LabPBR procedural channels
 * (smoothness, metallic, SSS, emission, relief) and an optional material filter for
 * multi-material {@link ModelForm}s.
 */
public class UIMaterialModifierPanel extends UIModifierPanel
{
    public static final IKey SMOOTHNESS = L10n.lang("bbs.ui.forms.editors.modifiers.material.smoothness_label");
    public static final IKey METALLIC = L10n.lang("bbs.ui.forms.editors.modifiers.material.metallic_label");
    public static final IKey SSS = L10n.lang("bbs.ui.forms.editors.modifiers.material.sss_label");
    public static final IKey EMISSION = L10n.lang("bbs.ui.forms.editors.modifiers.material.emission_label");
    public static final IKey RELIEF = L10n.lang("bbs.ui.forms.editors.modifiers.material.relief_label");
    public static final IKey FORMAT = L10n.lang("bbs.ui.forms.editors.modifiers.material.format");
    public static final IKey CULLING = L10n.lang("bbs.ui.forms.editors.modifiers.material.culling");
    public static final IKey CHANNELS = L10n.lang("bbs.ui.forms.editors.modifiers.material.section.channels");
    public static final IKey MATERIAL = L10n.lang("bbs.ui.forms.editors.modifiers.material.target");
    public static final IKey MATERIAL_ALL = L10n.lang("bbs.ui.forms.editors.modifiers.material.target_all");
    public static final IKey MATERIAL_PICK_TITLE = L10n.lang("bbs.ui.forms.editors.modifiers.material.target_pick_title");

    public final UICirculate format;
    public final UIModifierChoiceStrip culling;
    public final UITrackpad smoothness;
    public final UITrackpad metallic;
    public final UITrackpad sss;
    public final UITrackpad emission;
    public final UITrackpad relief;
    public final UIButton pickMaterial;
    private final UIElement materialRow = new UIElement().h(20);
    private UIElement sssRow;

    private MaterialModifier materialModifier;

    public UIMaterialModifierPanel()
    {
        this.format = new UICirculate((b) ->
        {
            if (this.materialModifier != null)
            {
                this.materialModifier.format.set(PbrFormat.values()[b.getValue()].id);
                this.syncFormatVisibility(true);
            }
        });
        this.format.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.material.format.labpbr"));
        this.format.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.material.format.seus"));
        this.format.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.format"));

        this.culling = new UIModifierChoiceStrip((b) ->
        {
            if (this.materialModifier == null)
            {
                return;
            }

            /* The index of the option is keyed as a step on a film, or stored */
            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat("culling", b.getValue());
            }
            else
            {
                this.materialModifier.culling.set((float) b.getValue());
            }
        });
        this.culling.option(Icons.MORPH, L10n.lang("bbs.ui.forms.editors.modifiers.material.culling.model"));
        this.culling.option(Icons.VISIBLE, L10n.lang("bbs.ui.forms.editors.modifiers.material.culling.on"));
        this.culling.option(Icons.INVISIBLE, L10n.lang("bbs.ui.forms.editors.modifiers.material.culling.off"));
        this.culling.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.culling"));

        this.smoothness = this.channelTrackpad("smoothness", (m, v) -> m.smoothness.set(v));
        this.metallic = this.channelTrackpad("metallic", (m, v) -> m.metallic.set(v));
        this.sss = this.channelTrackpad("sss", (m, v) -> m.sss.set(v));
        this.emission = this.channelTrackpad("emission", (m, v) -> m.emission.set(v));
        this.relief = this.channelTrackpad("relief", (m, v) -> m.relief.set(v));

        this.smoothness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.smoothness"));
        this.metallic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.metallic"));
        this.sss.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.sss"));
        this.emission.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.emission"));
        this.relief.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.relief"));

        this.pickMaterial = new UIButton(MATERIAL_ALL, (b) -> this.openMaterialPicker(b));
        this.pickMaterial.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.target"));

        UIIcon clearMaterial = new UIIcon(Icons.CLOSE, (b) ->
        {
            if (this.materialModifier != null)
            {
                this.materialModifier.material.set("");
                this.syncMaterialLabel();
            }
        });
        clearMaterial.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("material.clear_target"));

        this.pickMaterial.relative(this.materialRow).xy(0, 0).w(1F, -22).h(20);
        clearMaterial.relative(this.materialRow).x(1F, -20).y(0).wh(20, 20);
        this.materialRow.add(this.pickMaterial, clearMaterial);

        /* What the keyed controls that are not trackpads write, for the key markers of the sections */
        this.keyedParams(this.culling, "culling");

        this.mountLayout();
    }

    private UITrackpad channelTrackpad(String param, BiConsumer<MaterialModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.materialModifier == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.materialModifier, v.floatValue());
            }
        });

        trackpad.limit(0D, 1D);
        trackpad.values(0.05D, 0.01D, 0.1D);
        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    private void openMaterialPicker(UIButton button)
    {
        if (this.materialModifier == null)
        {
            return;
        }

        List<String> names = this.collectMaterialNames();

        UIListOverlayPanel panel = new UIListOverlayPanel(MATERIAL_PICK_TITLE, (selected) ->
        {
            if (this.materialModifier != null)
            {
                this.materialModifier.material.set(selected == null ? "" : selected);
                this.syncMaterialLabel();
            }
        });

        panel.addValues(names);
        panel.list.list.sort();

        String current = this.materialModifier.material.get();

        if (current != null && !current.isEmpty())
        {
            panel.setValue(current);
        }

        UIOverlay.addOverlay(button.getContext(), panel);
    }

    private List<String> collectMaterialNames()
    {
        List<String> names = new ArrayList<>();

        if (this.form instanceof ModelForm modelForm)
        {
            ModelInstance model = ModelFormRenderer.getModel(modelForm);

            if (model != null)
            {
                names.addAll(model.getMaterialNames());
            }
        }

        return names;
    }

    private void syncMaterialLabel()
    {
        String current = this.materialModifier == null ? "" : this.materialModifier.material.get();

        this.pickMaterial.label = current == null || current.isEmpty() ? MATERIAL_ALL : IKey.constant(current);
    }

    private void syncFormatVisibility(boolean relayout)
    {
        if (this.sssRow != null && this.materialModifier != null)
        {
            boolean showSss = PbrFormat.fromId(this.materialModifier.format.get()) == PbrFormat.LAB_PBR;
            boolean changed = this.sssRow.isVisible() != showSss;

            this.sssRow.setVisible(showSss);

            if (relayout && changed)
            {
                this.relayoutInspectorKeepingScroll();
            }
        }
    }

    @Override
    protected void addTypeControls()
    {
        this.sssRow = UI.labelRow(SSS, this.sss);

        /* What the modifier applies to and how, then the PBR channels it writes */
        this.addTypeControl(UIModifierSections.section(
            "material.target", UIKeys.C_MODIFIER_TYPE.get(MaterialModifierType.ID), true,
            UI.labelRow(MATERIAL, this.materialRow),
            UI.labelRow(FORMAT, this.format),
            UI.labelRow(CULLING, this.culling)
        ));
        this.addTypeControl(UIModifierSections.section(
            "material.pbr", CHANNELS, true,
            UI.labelRow(SMOOTHNESS, this.smoothness),
            UI.labelRow(METALLIC, this.metallic),
            this.sssRow,
            UI.labelRow(EMISSION, this.emission),
            UI.labelRow(RELIEF, this.relief)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.materialModifier = modifier instanceof MaterialModifier ? (MaterialModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.materialModifier == null)
        {
            return;
        }

        this.format.setValue(PbrFormat.fromId(this.materialModifier.format.get()).ordinal());
        this.smoothness.setValue(this.read("smoothness", this.materialModifier.smoothness.get()));
        this.metallic.setValue(this.read("metallic", this.materialModifier.metallic.get()));
        this.sss.setValue(this.read("sss", this.materialModifier.sss.get()));
        this.emission.setValue(this.read("emission", this.materialModifier.emission.get()));
        this.relief.setValue(this.read("relief", this.materialModifier.relief.get()));
        this.culling.setValue(MaterialCulling.fromIndex(Math.round(this.read("culling", this.materialModifier.culling.get()))).ordinal());
        this.syncMaterialLabel();
        this.syncFormatVisibility(false);
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }
}
