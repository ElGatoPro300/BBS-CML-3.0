package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.forms.entities.IEntity;

import java.util.List;

public interface IAnimator
{
    public List<String> getActions();

    public void setup(IModelInstance model, ActionsConfig actionsConfig, boolean fade);

    public void applyActions(IEntity entity, IModelInstance cubicModel, float transition);

    public void playAnimation(String name);

    public void update(IEntity entity);

    /**
     * Whether the animator turns the head bone by {@code headYaw - bodyYaw}. A copy of a Trail that has another body yaw offset than
     * the original had when the pose was baked has to correct that head ({@link mchorse.bbs_mod.cubic.HeadYawCompensation}).
     */
    public default boolean drivesHeadFromYaw()
    {
        return false;
    }
}
