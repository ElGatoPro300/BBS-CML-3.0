package mchorse.bbs_mod.modifiers.trail;

/**
 * Interpolation of two evaluated states of the form (transform, pose,
 * properties). The domain never looks inside a state: the render adapter
 * defines it and supplies this blend.
 */
@FunctionalInterface
public interface IStateBlend<S>
{
    /**
     * @param t 0 returns {@code a}, 1 returns {@code b}
     */
    S blend(S a, S b, double t);
}
