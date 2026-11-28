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

    /** @return whether the legs of a procedural model keep the tiny yaw and roll (0.005) that vanilla gives the legs of a standing player */
    public default boolean keepsProceduralLegNudge()
    {
        return false;
    }

    public IModel getModel();

    public Pose getSneakingPose();

    public Animations getAnimations();

    public default ControllerProfile getAnimationController()
    {
        return null;
    }
}
