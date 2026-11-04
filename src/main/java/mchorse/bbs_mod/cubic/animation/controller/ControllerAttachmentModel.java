package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.pose.Pose;

/** Each instance owns its attachment skeleton and playback data. */
public final class ControllerAttachmentModel implements IModelInstance
{
    private final ControllerProfile profile;
    private final Model model;
    private final Animations animations;

    public ControllerAttachmentModel(MapType data)
    {
        this.profile = new ControllerProfile(data.getMap("controller"));
        this.model = new Model(this.profile.parser);
        this.model.fromData(data.getMap("model"));
        this.model.initialize();
        this.animations = new Animations(this.profile.parser);
        this.animations.fromData(data.getMap("animations"));
    }

    @Override
    public IModel getModel()
    {
        return this.model;
    }

    @Override
    public Pose getSneakingPose()
    {
        return new Pose();
    }

    @Override
    public Animations getAnimations()
    {
        return this.animations;
    }

    @Override
    public ControllerProfile getAnimationController()
    {
        return this.profile;
    }
}
