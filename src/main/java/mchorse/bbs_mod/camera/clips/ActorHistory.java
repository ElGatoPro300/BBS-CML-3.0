package mchorse.bbs_mod.camera.clips;

/**
 * Tells the camera clips where the actors were (or will be).
 */
public interface ActorHistory
{
    /**
     * The result is only valid until the next call.
     *
     * @param index the index of the replay of the actor
     * @param lag how many ticks ago, negative for the ticks to come
     * @param transition the transition the actors are drawn at now
     * @return {@code null} when only the present of the actor is known
     */
    public ActorPose sample(int index, double lag, float transition);
}
