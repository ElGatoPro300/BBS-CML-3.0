package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.List;

/** The two item pose roots are serialized slot identifiers, independent of the arm model's bones. */
public final class UIPovItemPoseKeyframeFactory extends UIPoseKeyframeFactory
{
    public UIPovItemPoseKeyframeFactory(Keyframe<Pose> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.poseEditor.fillGroups(List.of("main", "off"), false);
    }

    @Override
    protected UIElement[] poseWidgets(boolean groups)
    {
        return groups ? new UIElement[] {this.poseEditor.transform, this.poseEditor.groupsSearch}
            : new UIElement[] {this.poseEditor.transform};
    }
}
