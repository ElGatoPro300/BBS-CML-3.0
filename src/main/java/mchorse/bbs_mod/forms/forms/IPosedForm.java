package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValuePose;

/**
 * A form whose skeleton is posed by a {@link mchorse.bbs_mod.utils.pose.Pose}.
 */
public interface IPosedForm
{
    public ValuePose getPose();

    public ValuePose getPoseOverlay();

    /** Whether the timeline should offer this form's bones as tracks of their own. */
    public boolean hasBoneTracks();
}
