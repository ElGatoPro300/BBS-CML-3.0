package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.Animations;

/** Resolves configured animations and owns playback configuration snapshots. */
public final class ActionPlaybackFactory
{
    private ActionPlaybackFactory()
    {}

    public static ActionPlayback create(IModelInstance model, ActionPlayback previous,
        ActionConfig config, boolean looping, int priority)
    {
        Animations animations = model == null ? null : model.getAnimations();
        Animation animation = animations == null ? null : animations.get(config.name);
        if (animation == null)
        {
            return null;
        }
        config = config.copy();
        config.name = animation.id;
        if (previous != null && previous.action == animation)
        {
            previous.configure(config);
            previous.priority = config.priority < 0 ? priority : config.priority;
            return previous;
        }
        return new ActionPlayback(animation, config, looping, config.priority < 0 ? priority : config.priority);
    }
}
