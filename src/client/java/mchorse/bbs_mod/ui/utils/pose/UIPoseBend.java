package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

import org.joml.Vector3f;

/** The angle of the joint inside a bone, in degrees. Only the axes the bone bends around can be edited. */
public class UIPoseBend extends UIElement
{
    private final UITrackpad[] angles = new UITrackpad[3];

    public interface Callback
    {
        public void accept(int axis, float value);
    }

    /** Whether any bone of the model bends. */
    public static boolean canBend(IModel model)
    {
        return model instanceof Model cubic && cubic.getAllGroups().stream().anyMatch((group) -> group.joint != null);
    }

    /** The joint of a bone, or {@code null} when it does not bend. */
    public static BoneBend jointOf(IModel model, String bone)
    {
        ModelGroup group = model instanceof Model cubic && bone != null ? cubic.getGroup(bone) : null;

        return group == null ? null : group.joint;
    }

    public UIPoseBend(Callback callback)
    {
        for (int i = 0; i < 3; i++)
        {
            int axis = i;

            this.angles[i] = new UITrackpad((v) -> callback.accept(axis, v.floatValue()));
            this.angles[i].degrees();
            this.angles[i].tooltip(UIKeys.POSE_BEND_TOOLTIP);
        }

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(UI.label(UIKeys.POSE_BEND), UI.row(this.angles));
    }

    public void setValue(Vector3f bend, BoneBend joint)
    {
        for (int i = 0; i < 3; i++)
        {
            this.angles[i].setValue(bend == null ? 0F : bend.get(i));
            this.angles[i].setEnabled(joint != null && joint.isEnabled(i));
        }
    }
}
