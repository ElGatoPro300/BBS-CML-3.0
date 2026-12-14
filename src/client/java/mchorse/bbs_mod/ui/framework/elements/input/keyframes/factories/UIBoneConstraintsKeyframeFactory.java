package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Editor for the {@code constraints} keyframe track: the rotation limits of one bone at a time, laid out like the Constraints tab of the form editor. */
public class UIBoneConstraintsKeyframeFactory extends UIChainKeyframeFactory<BoneConstraint, BoneConstraints>
{
    public UIToggle limitX;
    public UIToggle limitY;
    public UIToggle limitZ;
    public UITrackpad minX;
    public UITrackpad minY;
    public UITrackpad minZ;
    public UITrackpad maxX;
    public UITrackpad maxY;
    public UITrackpad maxZ;

    /** The angle pairs, shown only for the axes whose switch is on. */
    private final UIElement limitRowX;
    private final UIElement limitRowY;
    private final UIElement limitRowZ;

    public UIBoneConstraintsKeyframeFactory(Keyframe<BoneConstraints> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.limitX = this.axisToggle(UIKeys.GENERAL_X, (c, v) -> c.limitX = v);
        this.limitY = this.axisToggle(UIKeys.GENERAL_Y, (c, v) -> c.limitY = v);
        this.limitZ = this.axisToggle(UIKeys.GENERAL_Z, (c, v) -> c.limitZ = v);
        this.minX = this.angle((c, v) -> c.minX = v, Colors.RED, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format(UIKeys.GENERAL_X));
        this.minY = this.angle((c, v) -> c.minY = v, Colors.GREEN, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format(UIKeys.GENERAL_Y));
        this.minZ = this.angle((c, v) -> c.minZ = v, Colors.BLUE, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format(UIKeys.GENERAL_Z));
        this.maxX = this.angle((c, v) -> c.maxX = v, Colors.RED, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format(UIKeys.GENERAL_X));
        this.maxY = this.angle((c, v) -> c.maxY = v, Colors.GREEN, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format(UIKeys.GENERAL_Y));
        this.maxZ = this.angle((c, v) -> c.maxZ = v, Colors.BLUE, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format(UIKeys.GENERAL_Z));
        this.limitRowX = UI.row(this.minX, this.maxX);
        this.limitRowY = UI.row(this.minY, this.maxY);
        this.limitRowZ = UI.row(this.minZ, this.maxZ);

        this.setup(
            this.axisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_X), this.limitX).marginTop(UIConstants.SECTION_GAP),
            this.limitRowX,
            this.axisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Y), this.limitY),
            this.limitRowY,
            this.axisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Z), this.limitZ),
            this.limitRowZ
        );
    }

    /** Any bone of the model can be keyed, not only the ones the form already stores a constraint for. */
    @Override
    protected List<String> chainBones()
    {
        ModelInstance model = this.form == null ? null : BBSModClient.getModels().getModel(this.form.model.get());

        return model == null ? new ArrayList<>() : new ArrayList<>(model.model.getAllGroupKeys());
    }

    @Override
    protected boolean hasChain(FormBone bone)
    {
        return true;
    }

    @Override
    protected void sync(BoneConstraint c)
    {
        this.limitX.setValue(c.limitX);
        this.limitY.setValue(c.limitY);
        this.limitZ.setValue(c.limitZ);
        this.limitRowX.setVisible(c.limitX);
        this.limitRowY.setVisible(c.limitY);
        this.limitRowZ.setVisible(c.limitZ);
        this.minX.setValue(c.minX);
        this.minY.setValue(c.minY);
        this.minZ.setValue(c.minZ);
        this.maxX.setValue(c.maxX);
        this.maxY.setValue(c.maxY);
        this.maxZ.setValue(c.maxZ);
        this.resize();
    }

    /** What a bone the keyframe has not touched yet starts from: its own setting in the form. */
    @Override
    protected BoneConstraint configControl(String bone)
    {
        FormBone formBone = this.form == null ? null : this.form.bones.getBone(bone);

        return formBone == null ? new BoneConstraint() : formBone.constraints.getOriginalValue().copy();
    }

    private UIToggle axisToggle(IKey axis, BiConsumer<BoneConstraint, Boolean> setter)
    {
        UIToggle toggle = new UIToggle(IKey.EMPTY, b ->
        {
            this.edit(c -> setter.accept(c, b.getValue()));
            this.update();
        });

        toggle.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LIMIT.format(axis));

        return this.input(toggle);
    }

    private UITrackpad angle(BiConsumer<BoneConstraint, Float> setter, int color, IKey tooltip)
    {
        UITrackpad trackpad = new UITrackpad(v -> this.edit((Consumer<BoneConstraint>) c -> setter.accept(c, v.floatValue())));

        trackpad.limit(-180D, 180D).degrees();
        trackpad.textbox.setColor(color);
        trackpad.tooltip(tooltip);

        return this.input(trackpad);
    }

    /** An axis' header: its name on the left, its switch pinned right. */
    private UIElement axisHeader(IKey label, UIToggle limit)
    {
        UIElement row = new UIElement();

        row.row(UIConstants.MARGIN).preferred(0).height(UIConstants.CONTROL_HEIGHT);
        row.add(UI.label(label, UIConstants.CONTROL_HEIGHT).labelAnchor(0, 0.5F), limit.w(26));

        return row;
    }
}
