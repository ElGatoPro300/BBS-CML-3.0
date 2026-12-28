package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.cubic.ik.IKBones;
import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.cubic.ik.ModelIKRuntime;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.ModelIKBoneMarkers;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIJointDoFEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBonePicker;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.ModelIKManager;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class UIModelIKFormPanel extends UIBoneListFormPanel
{
    /** The limb and its end. */
    private static final int BEND_LENGTH = 2;

    public UIToggle debug;
    public UIToggle enabled;
    public UIBonePicker target;
    public UITrackpad chainLength;
    public UILabel chainPreview;
    public UIToggle pole;
    public UIBonePicker poleTarget;
    public UITrackpad poleAngle;
    public UITrackpad softness;
    public UITrackpad weight;
    public UIToggle tipRotation;
    public UIToggle stretch;
    public UIToggle squash;
    public UIToggle classic;
    public UIToggle bend;

    private final UIJointDoFEditor jointEditor;

    private UIElement poleRow;
    private UIElement chainLengthRow;
    private UIElement weightRow;
    private UISection advancedSection;

    private final Map<String, UIBoneTreeList.Marker[]> boneMarkers = new HashMap<>();

    public UIModelIKFormPanel(UIForm editor)
    {
        super(editor);

        this.bones.markers(this.boneMarkers::get, UIKeys.FORMS_EDITORS_MODEL_IK_BONES_TOOLTIP);
        this.bonePresets(ModelIKManager.INSTANCE, "_CopyModelIK",
            UIKeys.FORMS_EDITORS_MODEL_IK_CONTEXT_COPY,
            UIKeys.FORMS_EDITORS_MODEL_IK_CONTEXT_PASTE,
            UIKeys.FORMS_EDITORS_MODEL_IK_CONTEXT_RESET,
            UIKeys.FORMS_EDITORS_MODEL_IK_CONTEXT_SAVE,
            UIKeys.FORMS_EDITORS_MODEL_IK_CONTEXT_NAME
        );

        this.debug = this.createDebugToggle(UIKeys.FORMS_EDITORS_MODEL_IK_DEBUG, BBSSettings.ikDebug);
        this.initChainControls();
        this.initAdvancedControls();
        this.jointEditor = new UIJointDoFEditor(this::currentJoint, this::editJoint, this::updateFields);
        this.buildLayout();
    }

    private void initChainControls()
    {
        this.enabled = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_ENABLED, (b) ->
        {
            this.editControl((c) -> c.enabled = b.getValue());
            this.updateFields();
        });
        this.enabled.h(UIConstants.CONTROL_HEIGHT);

        this.target = new UIBonePicker((bone) ->
        {
            if (this.form == null || this.selectedBone.isEmpty() || this.isCyclic(bone))
            {
                return;
            }

            this.form.bones.getOrCreate(this.selectedBone).ikTarget.set(bone);
            this.updateFields();
        });
        this.target.menu((picker) ->
        {
            if (!this.selectedBone.isEmpty())
            {
                this.fillBoneMenu(picker, this.readBone((b) -> b.ikTarget.get(), ""), this::isCyclic);
            }
        });
        this.target.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_TARGET);
        this.resetBone(this.target, (bone) -> bone.ikTarget);

        this.chainLength = new UITrackpad((v) ->
        {
            this.editBone((bone) -> bone.ikChainLength.set(Math.max(0, (int) v.floatValue())));
            this.updateFields();
        });
        this.chainLength.limit(0D).integer();
        this.chainLength.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_CHAIN_LENGTH);
        this.resetBone(this.chainLength, (bone) -> bone.ikChainLength);

        this.chainPreview = UI.label(IKey.EMPTY, UIConstants.LIST_ITEM_HEIGHT, Colors.LIGHTER_GRAY);
        this.chainPreview.labelAnchor(0F, 0.5F);

        this.pole = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_POLE, (b) ->
        {
            this.editControl((c) -> c.pole = b.getValue());
            this.updateFields();
        });
        this.pole.h(UIConstants.CONTROL_HEIGHT);

        this.poleTarget = new UIBonePicker((bone) ->
        {
            if (this.form == null || this.selectedBone.isEmpty())
            {
                return;
            }

            this.form.bones.getOrCreate(this.selectedBone).ikPoleTarget.set(bone);
            this.updateFields();
        });
        this.poleTarget.menu((picker) ->
        {
            if (!this.selectedBone.isEmpty())
            {
                this.fillBoneMenu(picker, this.readBone((b) -> b.ikPoleTarget.get(), ""), null);
            }
        });
        this.poleTarget.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_POLE_TARGET);
        this.resetBone(this.poleTarget, (bone) -> bone.ikPoleTarget);

        this.weight = new UITrackpad((v) -> this.editControl((c) -> c.weight = v.floatValue())).limit(0D, 1D).values(0.05D);
        this.weight.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_WEIGHT);
    }

    private void initAdvancedControls()
    {
        this.poleAngle = new UITrackpad((v) -> this.editControl((c) -> c.poleAngle = v.floatValue())).limit(-180D, 180D).values(1D);
        this.poleAngle.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_POLE_ANGLE);

        this.softness = new UITrackpad((v) -> this.editControl((c) -> c.softness = v.floatValue())).limit(0D, 1D).values(0.05D);
        this.softness.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_SOFTNESS);

        this.tipRotation = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_TIP_ROTATION, (b) -> this.editBone((bone) -> bone.ikTipRotation.set(b.getValue())));

        this.stretch = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_STRETCH, (b) -> this.editBone((bone) -> bone.ikStretch.set(b.getValue())));
        this.stretch.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_STRETCH_TOOLTIP);

        this.squash = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_SQUASH, (b) -> this.editBone((bone) -> bone.ikSquash.set(b.getValue())));
        this.squash.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_SQUASH_TOOLTIP);

        this.classic = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_CLASSIC, (b) ->
        {
            this.editBone((bone) -> bone.ikClassic.set(b.getValue()));
            this.updateFields();
        });
        this.classic.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_CLASSIC_TOOLTIP);

        this.bend = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_BEND, (b) ->
        {
            this.editBone((bone) -> this.setBend(bone, b.getValue()));
            this.updateFields();
        });
        this.bend.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_BEND_TOOLTIP);

        this.resetBone(this.bend, (bone) -> bone.ikBend);
        this.resetBone(this.tipRotation, (bone) -> bone.ikTipRotation);
        this.resetBone(this.stretch, (bone) -> bone.ikStretch);
        this.resetBone(this.squash, (bone) -> bone.ikSquash);
        this.resetBone(this.classic, (bone) -> bone.ikClassic);
    }

    private void buildLayout()
    {
        UISection settings = this.section(UIKeys.FORMS_EDITORS_MODEL_IK_SETTINGS, "ik.chain", true);

        this.poleRow = UI.labelRow(this.pole, this.poleTarget);
        this.chainLengthRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_CHAIN_LENGTH, this.chainLength);
        this.weightRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_WEIGHT, this.weight);

        settings.fields.add(
            UI.labelRow(this.enabled, this.target),
            this.poleRow,
            this.chainLengthRow,
            this.chainPreview,
            this.bend,
            this.weightRow
        );

        this.advancedSection = this.section(UIKeys.FORMS_EDITORS_MODEL_IK_ADVANCED, "ik.advanced", false);
        this.advancedSection.fields.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_POLE_ANGLE, this.poleAngle),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_SOFTNESS, this.softness),
            this.tipRotation,
            this.stretch,
            this.squash,
            this.classic
        );

        UISection joint = this.section(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT, "ik.joint", false);

        joint.fields.add(this.jointEditor);

        if (BBSSettings.ikDebug != null)
        {
            this.options.add(this.debugRow(this.debug, BBSSettings.ikDebug));
        }

        this.options.add(
            this.bonesSearch,
            settings,
            this.advancedSection,
            joint
        );
    }

    @Override
    public void startEdit(ModelForm form)
    {
        if (BBSSettings.ikDebug != null)
        {
            this.debug.setValue(BBSSettings.ikDebug.enabled.get());
        }

        super.startEdit(form);
    }

    @Override
    protected void setElementsEnabled(boolean enabled)
    {
        this.bonesSearch.setEnabled(enabled);
        this.bones.setEnabled(enabled);
        this.enabled.setEnabled(enabled);
        this.target.setEnabled(enabled);
        this.chainLength.setEnabled(enabled);
        this.pole.setEnabled(enabled);
        this.poleTarget.setEnabled(enabled);
        this.poleAngle.setEnabled(enabled);
        this.softness.setEnabled(enabled);
        this.weight.setEnabled(enabled);
        this.tipRotation.setEnabled(enabled);
        this.stretch.setEnabled(enabled);
        this.squash.setEnabled(enabled);
        this.classic.setEnabled(enabled);
        this.bend.setEnabled(enabled);
        this.jointEditor.setControlsEnabled(enabled);
    }

    private void fillBoneMenu(UIBonePickerContextMenu picker, String current, Predicate<String> disabled)
    {
        if (this.modelInstance == null || this.modelInstance.model == null)
        {
            return;
        }

        picker.bones(this.modelInstance.model, this.modelInstance.getEffectiveDisabledBones()).none().disabled(disabled).set(current);
    }

    private IKControl currentControl()
    {
        FormBone bone = this.selectedFormBone();

        return bone == null ? IKControl.DEFAULT : bone.ik.get();
    }

    private JointDoF currentJoint()
    {
        FormBone bone = this.selectedFormBone();

        return bone == null ? JointDoF.FREE : bone.joint.get();
    }

    @Override
    protected void editBone(Consumer<FormBone> edit)
    {
        super.editBone(edit);
        this.updateMarkers();
    }

    private void editControl(Consumer<IKControl> edit)
    {
        this.editBone((bone) ->
        {
            IKControl control = bone.ik.get().copy();

            edit.accept(control);
            bone.ik.set(control);
        });
    }

    private void editJoint(Consumer<JointDoF> edit)
    {
        this.editBone((bone) ->
        {
            JointDoF joint = bone.joint.get().copy();

            edit.accept(joint);
            bone.joint.set(joint);
        });
    }

    /** Turning it on also fills in what the chain lacks: the limb alone, and the controller and the pole that go with it. */
    private void setBend(FormBone bone, boolean bend)
    {
        IModel model = this.modelInstance == null ? null : this.modelInstance.model;

        bone.ikBend.set(bend);

        if (!bend || model == null || !ModelIKRuntime.isBendShape(model, this.selectedBone, BEND_LENGTH))
        {
            return;
        }

        String limb = model.getParentGroupKey(this.selectedBone);

        bone.ikChainLength.set(BEND_LENGTH);

        if (!bone.hasChain() && model.getAllGroupKeys().contains(IKBones.getController(limb)))
        {
            bone.ikTarget.set(IKBones.getController(limb));

            if (bone.ikPoleTarget.get().isEmpty() && model.getAllGroupKeys().contains(IKBones.getPole(limb)))
            {
                bone.ikPoleTarget.set(IKBones.getPole(limb));
            }
        }
    }

    private void updateMarkers()
    {
        IModel model = this.modelInstance == null ? null : this.modelInstance.model;

        ModelIKBoneMarkers.compute(model, this.form, this.boneMarkers);
    }

    @Override
    protected void updateFields()
    {
        if (this.target == null || this.enabled == null)
        {
            return;
        }

        this.updateMarkers();

        FormBone formBone = this.selectedFormBone();
        IKControl control = this.currentControl();
        IModel model = this.modelInstance == null ? null : this.modelInstance.model;

        String targetLabel = formBone == null ? "" : formBone.ikTarget.get();
        boolean hasChain = formBone != null && formBone.hasChain();
        boolean active = formBone != null && control.enabled;
        boolean poleOn = formBone != null && control.pole;
        boolean canEditJoint = !this.selectedBone.isEmpty() && this.bones.isEnabled();
        boolean canEdit = canEditJoint && active;
        int chainLength = formBone == null ? 0 : formBone.ikChainLength.get();

        boolean cyclicTarget = this.isCyclic(targetLabel);
        boolean cyclicPole = formBone != null && this.isCyclic(formBone.ikPoleTarget.get());
        String chain = hasChain ? this.chainPreviewText(chainLength) : "";

        this.target.setLabel(IKey.raw(this.formatBone(targetLabel) + (cyclicTarget ? UIKeys.FORMS_EDITORS_MODEL_IK_CYCLE.get() : "")));
        this.chainLength.setValue(chainLength);
        this.chainPreview.label = chain.isEmpty() ? UIKeys.FORMS_EDITORS_MODEL_IK_CHAIN_EMPTY : IKey.raw(chain);
        this.pole.setValue(poleOn);
        this.poleTarget.setLabel(IKey.raw(this.formatBone(formBone == null ? "" : formBone.ikPoleTarget.get()) + (cyclicPole ? UIKeys.FORMS_EDITORS_MODEL_IK_POLE_CYCLE.get() : "")));
        this.poleAngle.setValue(control.poleAngle);
        this.softness.setValue(control.softness);
        this.weight.setValue(control.weight);
        this.tipRotation.setValue(formBone != null && formBone.ikTipRotation.get());
        this.stretch.setValue(formBone != null && formBone.ikStretch.get());
        this.squash.setValue(formBone != null && formBone.ikSquash.get());
        this.classic.setValue(formBone != null && formBone.ikClassic.get());

        boolean classicFallsBack = formBone != null && formBone.ikClassic.get()
            && ModelIKBoneMarkers.classicFallsBack(model, this.form, this.selectedBone, formBone);

        this.classic.label = classicFallsBack ? UIKeys.FORMS_EDITORS_MODEL_IK_CLASSIC_FALLBACK : UIKeys.FORMS_EDITORS_MODEL_IK_CLASSIC;

        boolean bend = formBone != null && formBone.ikBend.get();

        this.bend.setValue(bend);
        this.bend.label = bend && ModelIKBoneMarkers.bendFallsBack(model, this.form, this.selectedBone, formBone)
            ? UIKeys.FORMS_EDITORS_MODEL_IK_BEND_FALLBACK
            : UIKeys.FORMS_EDITORS_MODEL_IK_BEND;
        this.enabled.setEnabled(canEditJoint);
        this.enabled.setValue(active);

        this.jointEditor.update(this.currentJoint(), canEditJoint);

        this.target.setVisible(active);
        this.poleRow.setVisible(active);
        this.chainLengthRow.setVisible(active);
        this.chainPreview.setVisible(active);
        this.bend.setVisible(active);
        this.weightRow.setVisible(active);
        this.advancedSection.setVisible(active);
        this.options.resize();

        this.target.setEnabled(canEdit);
        this.chainLength.setEnabled(canEdit);
        this.pole.setEnabled(canEdit);
        this.poleTarget.setEnabled(canEdit && poleOn);
        this.poleAngle.setEnabled(canEdit && poleOn);
        this.softness.setEnabled(canEdit);
        this.weight.setEnabled(canEdit);
        this.bend.setEnabled(canEdit);
        /* The solver of the joint inside the limb has none of these */
        this.tipRotation.setEnabled(canEdit && !bend);
        this.stretch.setEnabled(canEdit && !bend);
        this.squash.setEnabled(canEdit && !bend);
        this.classic.setEnabled(canEdit && !bend);
    }

    private String chainPreviewText(int chainLength)
    {
        IModel model = this.modelInstance == null ? null : this.modelInstance.model;

        if (model == null || this.selectedBone.isEmpty())
        {
            return "";
        }

        return String.join(" → ", ModelIKRuntime.chainBones(model, this.selectedBone, chainLength));
    }

    private String formatBone(String bone)
    {
        return bone == null || bone.isEmpty() ? "-" : bone;
    }

    private boolean isCyclic(String bone)
    {
        if (bone == null || bone.isEmpty() || this.modelInstance == null || this.modelInstance.model == null)
        {
            return false;
        }

        int chainLength = this.readBone((b) -> b.ikChainLength.get(), 0);

        return ModelIKRuntime.isCyclicTarget(this.modelInstance.model, this.selectedBone, chainLength, bone);
    }

    @Override
    protected String resolvePresetGroup(ModelForm form, ModelInstance model)
    {
        return model != null && model.poseGroup != null && !model.poseGroup.isEmpty()
            ? model.poseGroup
            : super.resolvePresetGroup(form, model);
    }

    @Override
    protected MapType toPresetData()
    {
        return this.form == null ? new MapType() : BoneIKIO.write(this.form.bones);
    }

    @Override
    protected void applyPresetData(MapType map)
    {
        if (this.form == null)
        {
            return;
        }

        BoneIKIO.read(map, this.form.bones, true);
        this.updateFields();
    }
}
