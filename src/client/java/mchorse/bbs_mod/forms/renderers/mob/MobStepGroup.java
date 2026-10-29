package mchorse.bbs_mod.forms.renderers.mob;

import java.util.Set;

/**
 * Some bones of a mob that a Step shows at a time of their own: they are drawn with the values of the entity of that time, apart from the rest
 * of the mob.
 *
 * @param bones  the names of the bones
 * @param motion the values of the entity those bones are animated from
 */
public record MobStepGroup(Set<String> bones, MobMotion motion)
{
    public MobStepGroup
    {
        bones = Set.copyOf(bones);
    }
}
