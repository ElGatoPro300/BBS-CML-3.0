package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.forms.renderers.mob.MobLimbFilter;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * The counterpart of {@link ColorLimbDraw} for a mob: the bones that no effect names take the effects of the whole form, each named bone
 * takes those and its own, and the bones with the same effects are drawn together, restricted to them with a {@link MobLimbFilter}.
 * Without an effect that names a bone it is a single draw of the whole plan, with no filter.
 */
public final class MobColorLimbs
{
    private static final String PREFIX = LimbTarget.LIMB_SEGMENT + "/";

    private MobColorLimbs()
    {}

    /** @param draw draws the mob with the plan, restricted by the filter (none for the whole mob) */
    public static void run(ColorPassPlan plan, ColorBounds bounds, BiConsumer<ColorPassPlan, Predicate<String>> draw)
    {
        Set<String> limbs = plan.colorLimbs();

        if (limbs.isEmpty())
        {
            draw.accept(plan, null);

            return;
        }

        Set<String> named = new HashSet<>();
        Map<ColorPassPlan, Set<String>> groups = new LinkedHashMap<>();

        for (String limb : limbs)
        {
            String bone = boneOf(limb);

            named.add(bone);
            groups.computeIfAbsent(planOf(plan, limb, bounds), (p) -> new HashSet<>()).add(bone);
        }

        draw.accept(planOf(plan, null, bounds), MobLimbFilter.except(named));

        for (Map.Entry<ColorPassPlan, Set<String>> entry : groups.entrySet())
        {
            draw.accept(entry.getKey(), MobLimbFilter.only(entry.getValue()));
        }
    }

    /**
     * @param bone the bone a piece of a captured mob belongs to ({@code null}: it belongs to none)
     * @return the effects to draw on that bone; the plan as it is when no effect names a bone
     */
    public static ColorPassPlan planOfBone(ColorPassPlan plan, ColorBounds bounds, String bone)
    {
        return plan.colorLimbs().isEmpty() ? plan : planOf(plan, bone == null ? null : LimbTarget.boneId(bone), bounds);
    }

    private static ColorPassPlan planOf(ColorPassPlan plan, String limb, ColorBounds bounds)
    {
        return plan.forLimb(limb).visibleIn(bounds);
    }

    private static String boneOf(String limb)
    {
        return limb.startsWith(PREFIX) ? limb.substring(PREFIX.length()) : limb;
    }
}
