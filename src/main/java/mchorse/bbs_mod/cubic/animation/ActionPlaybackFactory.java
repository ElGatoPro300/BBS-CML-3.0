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
        if (previous != null && previous.action == animation)
        {
            previous.configure(config);
            return previous;
        }
        return new ActionPlayback(animation, config.copy(), looping, priority);
    }
}
