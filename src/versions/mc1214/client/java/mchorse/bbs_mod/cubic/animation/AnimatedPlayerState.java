package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.forms.entities.IEntity;

/** The state the game draws a humanoid from, with what its pose is taken from when it is an animated player of the mod. */
public interface AnimatedPlayerState
{
    /** @param target {@code null} for anyone else */
    public void bbs$setAnimation(IEntity target, float transition);

    public IEntity bbs$getTarget();

    public float bbs$getTransition();
}
