package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.utils.pose.Pose;

public interface IModelInstance
{
    public record HeadLook(String bone, float limit, boolean pitch) {}

    public default HeadLook getHeadLook()
    {
        return new HeadLook("head", 45F, true);
    }

    public IModel getModel();

    public Pose getSneakingPose();

    public Animations getAnimations();

    public default ControllerProfile getAnimationController()
    {
        return null;
    }
}
