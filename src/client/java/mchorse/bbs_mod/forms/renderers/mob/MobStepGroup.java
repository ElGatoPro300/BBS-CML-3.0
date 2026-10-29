package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.modifiers.trail.MobAnimationState;

import java.util.Set;

/**
 * Some bones of a mob that a Step shows at a time of their own: they are drawn apart from the rest of the mob. A mob that is drawn live
 * takes the values of the entity of that time ({@code motion}); a copy of a Trail replays the animation state it had at that time
 * ({@code baked}).
 *
 * @param bones  the names of the bones
 * @param motion the values of the entity those bones are animated from, or {@code null} for a copy
 * @param baked  the animation state of the copy at that time, or {@code null} when the group is drawn live
 */
public record MobStepGroup(Set<String> bones, MobMotion motion, MobAnimationState baked)
{
    public MobStepGroup
    {
        bones = Set.copyOf(bones);
    }

    /** A group of a live mob. */
    public MobStepGroup(Set<String> bones, MobMotion motion)
    {
        this(bones, motion, null);
    }
}
