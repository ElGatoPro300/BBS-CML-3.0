package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.SplineIkModifier;
import mchorse.bbs_mod.modifiers.constraint.SplineThickness;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/** The inspector of Spline IK: which path, how many bones go along it and how they do. */
public class UISplineIkModifierPanel extends UIConstraintPanel<UIPathTarget>
{
    private final UIButton create;
    private final UITrackpad length;
    private final UIText bonesText = new UIText();
    private final UIToggle keepPlace;
    private final UIToggle stretch;
    private final UIToggle even;
    private final UICirculate thickness;
    private final UIToggle pointSize;
    private final UITrackpad twist;

    private SplineIkModifier spline;

    public UISplineIkModifierPanel()
    {
        super(UIPathTarget::new);

        this.create = new UIButton(ConstraintLabels.spline("create"), (b) -> this.createCurve());
        this.create.tooltip(ConstraintLabels.splineTip("create"));

        this.length = new UITrackpad((v) ->
        {
            if (this.spline != null)
            {
                this.spline.chainLength.set(v.intValue());
                this.fillBones();
            }
        });
        this.length.limit(0, 256, true);
        this.length.tooltip(ConstraintLabels.splineTip("chain_length"));
        this.bonesText.color(Colors.GRAY, true);

        this.keepPlace = this.keyedToggle(SplineIkModifier.class, ConstraintLabels.spline("keep_place"), "keep_place", (spline, v) -> spline.keepPlace.set(v));
        this.keepPlace.tooltip(ConstraintLabels.splineTip("keep_place"));
        this.stretch = this.keyedToggle(SplineIkModifier.class, ConstraintLabels.spline("stretch"), "stretch", (spline, v) -> spline.stretch.set(v));
        this.stretch.tooltip(ConstraintLabels.splineTip("stretch"));
        this.even = this.keyedToggle(SplineIkModifier.class, ConstraintLabels.spline("even"), "even", (spline, v) -> spline.even.set(v));
        this.even.tooltip(ConstraintLabels.splineTip("even"));
        this.thickness = new UICirculate((b) ->
        {
            if (this.spline != null)
            {
                this.spline.thickness.set(SplineThickness.values()[b.getValue()].id);
            }
        });

        for (SplineThickness thickness : SplineThickness.values())
        {
            this.thickness.addLabel(ConstraintLabels.spline("thickness." + thickness.id));
        }

        this.thickness.tooltip(ConstraintLabels.splineTip("thickness"));
        this.pointSize = this.keyedToggle(SplineIkModifier.class, ConstraintLabels.spline("point_size"), "point_size", (spline, v) -> spline.pointSize.set(v));
        this.pointSize.tooltip(ConstraintLabels.splineTip("point_size"));
        this.twist = this.keyedFloat(SplineIkModifier.class, "twist", (spline, v) -> spline.twist.set(v));
        this.twist.tooltip(ConstraintLabels.splineTip("twist"));

        this.mountConstraint();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section("spline_ik.target", UIKeys.FORMS_PATH_TITLE, true, this.target, this.create));
        this.addTypeControl(UIModifierSections.section(
            "spline_ik.chain", ConstraintLabels.spline("chain"), true,
            UI.labelRow(ConstraintLabels.spline("chain_length"), this.length),
            this.bonesText,
            this.keepPlace,
            this.stretch,
            this.even,
            UI.labelRow(ConstraintLabels.spline("thickness"), this.thickness),
            this.pointSize,
            UI.labelRow(ConstraintLabels.spline("twist"), this.twist)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.spline = modifier instanceof SplineIkModifier value ? value : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (this.spline == null)
        {
            return;
        }

        this.length.setValue(this.spline.chainLength.get());
        this.keepPlace.setValue(this.read("keep_place", this.spline.keepPlace.get()));
        this.stretch.setValue(this.read("stretch", this.spline.stretch.get()));
        this.even.setValue(this.read("even", this.spline.even.get()));
        this.thickness.setValue(SplineThickness.of(this.spline.thickness.get()).ordinal());
        this.pointSize.setValue(this.read("point_size", this.spline.pointSize.get()));
        this.twist.setValue(this.read("twist", this.spline.twist));
        this.fillBones();
    }

    @Override
    protected void onLimbSelectionChanged()
    {
        this.fillBones();
    }

    /** The form of the limb tree that is seen, whose bones are the ones to choose. */
    private ModelForm getModelForm()
    {
        Form form = this.selectedLimbForm();

        return (form == null ? this.form : form) instanceof ModelForm model ? model : null;
    }

    /** The bone the chain ends at, or {@code null}: the first one of the chosen ones, as each of them has a chain of its own. */
    private String getTip()
    {
        ModelForm form = this.getModelForm();

        for (String bone : form == null ? List.<String>of() : FormUtilsClient.getBones(form))
        {
            if (this.isLimbChecked(this.selectedLimbPrefix() + LimbTarget.boneId(bone)))
            {
                return bone;
            }
        }

        return null;
    }

    /** Names the bones that go along the path, as choosing the last one and a number does not show which ones they are. */
    private void fillBones()
    {
        if (this.spline == null)
        {
            return;
        }

        String tip = this.getTip();
        ModelInstance model = tip != null && FormUtilsClient.getRenderer(this.getModelForm()) instanceof ModelFormRenderer renderer ? renderer.getModel() : null;
        IKey text = model == null
            ? ConstraintLabels.spline("no_bone")
            : IKey.constant(String.join(" → ", ModelIKRuntime.chainBones(model.model, tip, this.spline.chainLength.get())));

        this.create.setEnabled(model != null);

        if (!text.get().equals(this.bonesText.getText().get()))
        {
            this.bonesText.text(text);
            this.relayoutInspector();
        }
    }

    private void createCurve()
    {
        ModelForm form = this.getModelForm();
        String tip = this.getTip();

        if (this.spline != null && form != null && tip != null)
        {
            SplineCurve.create(this, form, tip, this.spline.chainLength.get(), (member) -> this.choose("", TargetChoice.keep(this.form, member)));
        }
    }
}
