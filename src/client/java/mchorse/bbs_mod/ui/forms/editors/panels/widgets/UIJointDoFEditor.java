package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Reusable Joint DoF editor (axis locks, angular limits, and stiffness for X/Y/Z).
 */
public class UIJointDoFEditor extends UIElement
{
    public final UIIcon lockX;
    public final UIIcon lockY;
    public final UIIcon lockZ;
    public final UIToggle limitX;
    public final UIToggle limitY;
    public final UIToggle limitZ;
    public final UITrackpad limitMinX;
    public final UITrackpad limitMaxX;
    public final UITrackpad limitMinY;
    public final UITrackpad limitMaxY;
    public final UITrackpad limitMinZ;
    public final UITrackpad limitMaxZ;
    public final UITrackpad stiffnessX;
    public final UITrackpad stiffnessY;
    public final UITrackpad stiffnessZ;

    private final UIElement limitRowX;
    private final UIElement limitRowY;
    private final UIElement limitRowZ;

    private final Supplier<JointDoF> reader;
    private final Consumer<Consumer<JointDoF>> editor;
    private final Runnable onChange;

    public UIJointDoFEditor(Supplier<JointDoF> reader, Consumer<Consumer<JointDoF>> editor, Runnable onChange)
    {
        super();

        this.reader = reader;
        this.editor = editor;
        this.onChange = onChange;

        this.lockX = this.createLock(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LOCK.format("X"), (j) -> j.lockX, (j, v) -> j.lockX = v);
        this.lockY = this.createLock(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LOCK.format("Y"), (j) -> j.lockY, (j, v) -> j.lockY = v);
        this.lockZ = this.createLock(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LOCK.format("Z"), (j) -> j.lockZ, (j, v) -> j.lockZ = v);

        this.limitX = this.createLimitToggle(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LIMIT.format("X"), (j, v) -> j.limitX = v);
        this.limitY = this.createLimitToggle(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LIMIT.format("Y"), (j, v) -> j.limitY = v);
        this.limitZ = this.createLimitToggle(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LIMIT.format("Z"), (j, v) -> j.limitZ = v);

        this.limitMinX = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format("X"), Colors.RED, (j, v) -> j.minX = v);
        this.limitMaxX = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format("X"), Colors.RED, (j, v) -> j.maxX = v);
        this.limitMinY = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format("Y"), Colors.GREEN, (j, v) -> j.minY = v);
        this.limitMaxY = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format("Y"), Colors.GREEN, (j, v) -> j.maxY = v);
        this.limitMinZ = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MIN.format("Z"), Colors.BLUE, (j, v) -> j.minZ = v);
        this.limitMaxZ = this.createDegrees(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_MAX.format("Z"), Colors.BLUE, (j, v) -> j.maxZ = v);

        this.stiffnessX = this.createStiffness(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_STIFFNESS.format("X"), Colors.RED, (j, v) -> j.stiffnessX = v);
        this.stiffnessY = this.createStiffness(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_STIFFNESS.format("Y"), Colors.GREEN, (j, v) -> j.stiffnessY = v);
        this.stiffnessZ = this.createStiffness(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_STIFFNESS.format("Z"), Colors.BLUE, (j, v) -> j.stiffnessZ = v);

        this.limitRowX = UI.row(this.limitMinX, this.limitMaxX);
        this.limitRowY = UI.row(this.limitMinY, this.limitMaxY);
        this.limitRowZ = UI.row(this.limitMinZ, this.limitMaxZ);

        this.column().vertical().stretch();
        this.add(
            this.createAxisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_X), this.lockX, this.limitX),
            this.limitRowX,
            this.createAxisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Y), this.lockY, this.limitY),
            this.limitRowY,
            this.createAxisHeader(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_AXIS.format(UIKeys.GENERAL_Z), this.lockZ, this.limitZ),
            this.limitRowZ,
            UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_STIFFNESS_TITLE),
            UI.row(this.stiffnessX, this.stiffnessY, this.stiffnessZ)
        );
    }

    public void update(JointDoF joint, boolean canEdit)
    {
        this.limitX.setValue(joint.limitX);
        this.limitY.setValue(joint.limitY);
        this.limitZ.setValue(joint.limitZ);
        this.limitMinX.setValue(joint.minX);
        this.limitMaxX.setValue(joint.maxX);
        this.limitMinY.setValue(joint.minY);
        this.limitMaxY.setValue(joint.maxY);
        this.limitMinZ.setValue(joint.minZ);
        this.limitMaxZ.setValue(joint.maxZ);
        this.stiffnessX.setValue(joint.stiffnessX);
        this.stiffnessY.setValue(joint.stiffnessY);
        this.stiffnessZ.setValue(joint.stiffnessZ);

        this.limitRowX.setVisible(joint.limitX);
        this.limitRowY.setVisible(joint.limitY);
        this.limitRowZ.setVisible(joint.limitZ);

        this.setControlsEnabled(canEdit);
        this.limitMinX.setEnabled(canEdit && joint.limitX);
        this.limitMaxX.setEnabled(canEdit && joint.limitX);
        this.limitMinY.setEnabled(canEdit && joint.limitY);
        this.limitMaxY.setEnabled(canEdit && joint.limitY);
        this.limitMinZ.setEnabled(canEdit && joint.limitZ);
        this.limitMaxZ.setEnabled(canEdit && joint.limitZ);
    }

    public void setControlsEnabled(boolean enabled)
    {
        this.lockX.setEnabled(enabled);
        this.lockY.setEnabled(enabled);
        this.lockZ.setEnabled(enabled);
        this.limitX.setEnabled(enabled);
        this.limitY.setEnabled(enabled);
        this.limitZ.setEnabled(enabled);
        this.limitMinX.setEnabled(enabled);
        this.limitMaxX.setEnabled(enabled);
        this.limitMinY.setEnabled(enabled);
        this.limitMaxY.setEnabled(enabled);
        this.limitMinZ.setEnabled(enabled);
        this.limitMaxZ.setEnabled(enabled);
        this.stiffnessX.setEnabled(enabled);
        this.stiffnessY.setEnabled(enabled);
        this.stiffnessZ.setEnabled(enabled);
    }

    private UIElement createAxisHeader(IKey label, UIIcon lock, UIToggle limit)
    {
        UIElement row = new UIElement();

        row.row(UIConstants.MARGIN).preferred(0).height(UIConstants.CONTROL_HEIGHT);
        row.add(UI.label(label, UIConstants.CONTROL_HEIGHT).labelAnchor(0F, 0.5F), lock.w(20), limit.w(26));

        return row;
    }

    private UIIcon createLock(IKey tooltip, Predicate<JointDoF> getter, BiConsumer<JointDoF, Boolean> setter)
    {
        UIIcon icon = new UIIcon(() -> getter.test(this.reader.get()) ? Icons.LOCKED : Icons.UNLOCKED, (b) ->
        {
            this.editor.accept((j) -> setter.accept(j, !getter.test(j)));
            this.onChange.run();
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                if (getter.test(UIJointDoFEditor.this.reader.get()))
                {
                    context.batcher.highlight(this.area, Direction.BOTTOM);
                }

                super.renderSkin(context);
            }
        };

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.tooltip(tooltip);

        return icon;
    }

    private UIToggle createLimitToggle(IKey tooltip, BiConsumer<JointDoF, Boolean> setter)
    {
        UIToggle toggle = new UIToggle(IKey.EMPTY, (b) ->
        {
            this.editor.accept((j) -> setter.accept(j, b.getValue()));
            this.onChange.run();
        });

        toggle.tooltip(tooltip);

        return toggle;
    }

    private UITrackpad createDegrees(IKey tooltip, int color, BiConsumer<JointDoF, Float> setter)
    {
        UITrackpad pad = new UITrackpad((v) -> this.editor.accept((j) -> setter.accept(j, v.floatValue())));

        pad.limit(-180D, 180D).values(1D);
        pad.tooltip(tooltip);
        pad.textbox.setColor(color);

        return pad;
    }

    private UITrackpad createStiffness(IKey tooltip, int color, BiConsumer<JointDoF, Float> setter)
    {
        UITrackpad pad = new UITrackpad((v) -> this.editor.accept((j) -> setter.accept(j, v.floatValue())));

        pad.limit(0D, 1D).values(0.05D);
        pad.tooltip(tooltip);
        pad.textbox.setColor(color);

        return pad;
    }
}
