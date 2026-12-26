package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.forms.entities.IEntity;

/**
 * Where an actor is for a camera clip that follows it.
 *
 * @param entity what has the position and the angles: the actor itself, or a stand-in placed where it was
 * @param transition the transition to read {@code entity} at
 * @param live the actor itself, the only one that has the pose of its form
 * @param liveTransition the transition to read {@code live} at
 */
public record ActorPose(IEntity entity, float transition, IEntity live, float liveTransition)
{
    public static ActorPose live(IEntity entity, float transition)
    {
        return new ActorPose(entity, transition, entity, transition);
    }

    public boolean isPast()
    {
        return this.entity != this.live;
    }
}
