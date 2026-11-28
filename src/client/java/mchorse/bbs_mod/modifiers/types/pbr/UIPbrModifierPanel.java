package mchorse.bbs_mod.modifiers.types.pbr;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;
import mchorse.bbs_mod.modifiers.pbr.PbrModifier;
import mchorse.bbs_mod.modifiers.pbr.PbrModifierType;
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
 * Inspector for {@link PbrModifier}: exposes the five LabPBR procedural channels
 * (smoothness, metallic, SSS, emission, relief) and an optional material filter for
 * multi-material {@link ModelForm}s.
 */
public class UIPbrModifierPanel extends UIModifierPanel
{
    public static final IKey SMOOTHNESS = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.smoothness_label");
    public static final IKey METALLIC = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.metallic_label");
    public static final IKey SSS = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.sss_label");
    public static final IKey EMISSION = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.emission_label");
    public static final IKey RELIEF = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.relief_label");
    public static final IKey FORMAT = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.format");
    public static final IKey MATERIAL = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.material");
    public static final IKey MATERIAL_ALL = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.material_all");
    public static final IKey MATERIAL_PICK_TITLE = L10n.lang("bbs.ui.forms.editors.modifiers.pbr.material_pick_title");

    public final UICirculate format;
    public final UITrackpad smoothness;
    public final UITrackpad metallic;
    public final UITrackpad sss;
    public final UITrackpad emission;
    public final UITrackpad relief;
    public final UIButton pickMaterial;
    private final UIElement materialRow = new UIElement().h(20);
    private UIElement sssRow;

    private PbrModifier pbr;

    public UIPbrModifierPanel()
    {
        this.format = new UICirculate((b) ->
        {
            if (this.pbr != null)
            {
                this.pbr.format.set(PbrFormat.values()[b.getValue()].id);
                this.syncFormatVisibility(true);
            }
        });
        this.format.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.pbr.format.labpbr"));
        this.format.addLabel(L10n.lang("bbs.ui.forms.editors.modifiers.pbr.format.seus"));
        this.format.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.format"));

        this.smoothness = this.channelTrackpad("smoothness", (m, v) -> m.smoothness.set(v));
        this.metallic = this.channelTrackpad("metallic", (m, v) -> m.metallic.set(v));
        this.sss = this.channelTrackpad("sss", (m, v) -> m.sss.set(v));
        this.emission = this.channelTrackpad("emission", (m, v) -> m.emission.set(v));
        this.relief = this.channelTrackpad("relief", (m, v) -> m.relief.set(v));

        this.smoothness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.smoothness"));
        this.metallic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.metallic"));
        this.sss.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.sss"));
        this.emission.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.emission"));
        this.relief.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.relief"));

        this.pickMaterial = new UIButton(MATERIAL_ALL, (b) -> this.openMaterialPicker(b));
        this.pickMaterial.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.material"));

        UIIcon clearMaterial = new UIIcon(Icons.CLOSE, (b) ->
        {
            if (this.pbr != null)
            {
                this.pbr.material.set("");
                this.syncMaterialLabel();
            }
        });
        clearMaterial.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("pbr.clear_material"));

        this.pickMaterial.relative(this.materialRow).xy(0, 0).w(1F, -22).h(20);
        clearMaterial.relative(this.materialRow).x(1F, -20).y(0).wh(20, 20);
        this.materialRow.add(this.pickMaterial, clearMaterial);

        this.mountLayout();
    }

    private UITrackpad channelTrackpad(String param, BiConsumer<PbrModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.pbr == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.pbr, v.floatValue());
            }
        });

        trackpad.limit(0D, 1D);
        trackpad.values(0.05D, 0.01D, 0.1D);
        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    private void openMaterialPicker(UIButton button)
    {
        if (this.pbr == null)
        {
            return;
        }

        List<String> names = this.collectMaterialNames();

        UIListOverlayPanel panel = new UIListOverlayPanel(MATERIAL_PICK_TITLE, (selected) ->
        {
            if (this.pbr != null)
            {
                this.pbr.material.set(selected == null ? "" : selected);
                this.syncMaterialLabel();
            }
        });

        panel.addValues(names);
        panel.list.list.sort();

        String current = this.pbr.material.get();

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
        String current = this.pbr == null ? "" : this.pbr.material.get();

        this.pickMaterial.label = current == null || current.isEmpty() ? MATERIAL_ALL : IKey.constant(current);
    }

    private void syncFormatVisibility(boolean relayout)
    {
        if (this.sssRow != null && this.pbr != null)
        {
            boolean showSss = PbrFormat.fromId(this.pbr.format.get()) == PbrFormat.LAB_PBR;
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

        this.addTypeControl(UIModifierSections.section(
            "pbr.channels", UIKeys.C_MODIFIER_TYPE.get(PbrModifierType.ID), true,
            UI.labelRow(FORMAT, this.format),
            UI.labelRow(SMOOTHNESS, this.smoothness),
            UI.labelRow(METALLIC, this.metallic),
            this.sssRow,
            UI.labelRow(EMISSION, this.emission),
            UI.labelRow(RELIEF, this.relief),
            UI.labelRow(MATERIAL, this.materialRow)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.pbr = modifier instanceof PbrModifier ? (PbrModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.pbr == null)
        {
            return;
        }

        this.format.setValue(PbrFormat.fromId(this.pbr.format.get()).ordinal());
        this.smoothness.setValue(this.read("smoothness", this.pbr.smoothness.get()));
        this.metallic.setValue(this.read("metallic", this.pbr.metallic.get()));
        this.sss.setValue(this.read("sss", this.pbr.sss.get()));
        this.emission.setValue(this.read("emission", this.pbr.emission.get()));
        this.relief.setValue(this.read("relief", this.pbr.relief.get()));
        this.syncMaterialLabel();
        this.syncFormatVisibility(false);
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }
}
