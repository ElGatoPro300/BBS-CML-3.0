package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.TimeTarget;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The time the whole form shows its procedural animation at, and the bones that show it at another one (the Limb scope of a Step reaches some
 * bones only), grouped by that time in the order they were given. A mob needs it: it draws its bones from one set of values of the entity, so
 * each group needs its own set (see the mob limb plan, M6). A form whose bones all show the same time has no groups.
 *
 * @param formTime the time of the whole form
 * @param bones    time to the bones (names, not limb ids) shown at it, only those that differ from {@code formTime}
 */
public record ProceduralSplit(float formTime, Map<Float, Set<String>> bones)
{
    /** @param bones the names of the bones of the form, the owner of the stack */
    public static ProceduralSplit of(ModifierTimeline timeline, Collection<String> bones, float tick)
    {
        if (timeline.isEmpty())
        {
            return new ProceduralSplit(tick, Map.of());
        }

        float formTime = timeline.timeOf(TimeTarget.PROCEDURAL, tick);
        Map<Float, Set<String>> groups = new LinkedHashMap<>();

        for (String bone : bones)
        {
            float time = timeline.timeOf(TimeTarget.procedural("", bone), tick);

            if (time != formTime)
            {
                groups.computeIfAbsent(time, (key) -> new LinkedHashSet<>()).add(bone);
            }
        }

        return new ProceduralSplit(formTime, groups);
    }

    /** @return whether every bone shows the animation at the time of the whole form */
    public boolean isUniform()
    {
        return this.bones.isEmpty();
    }
}
