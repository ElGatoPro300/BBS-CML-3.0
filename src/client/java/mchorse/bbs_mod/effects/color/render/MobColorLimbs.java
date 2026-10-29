package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.forms.renderers.mob.MobLimbFilter;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The counterpart of {@link ColorLimbDraw} for a mob: the bones that no effect names take the effects of the whole form, each named bone
 * takes those and its own, and the bones with the same effects are drawn together, restricted to them with a {@link MobLimbFilter}.
 * The bones that an outline style names (see {@code ModelOutlineRenderer}) are told apart in the same way, so a group is never split by
 * a style. Without an effect or a style that names a bone it is a single draw of the whole plan, with no filter.
 */
public final class MobColorLimbs
{
    private static final String PREFIX = LimbTarget.LIMB_SEGMENT + "/";

    private MobColorLimbs()
    {}

    /** One draw of the mob: the effects to draw, the bones it is restricted to, and a limb of the group (null: the rest of the mob). */
    @FunctionalInterface
    public interface GroupDraw
    {
        void draw(ColorPassPlan plan, Predicate<String> filter, String limb);
    }

    /**
     * @param outlineLimbs the limb ids the styles of the outline name
     * @param outline      the styles that reach a limb, as a number: limbs with the same value can share a draw
     */
    public static void run(ColorPassPlan plan, ColorBounds bounds, Set<String> outlineLimbs, ToIntFunction<String> outline, GroupDraw draw)
    {
        Set<String> limbs = new HashSet<>(plan.colorLimbs());

        limbs.addAll(outlineLimbs);

        if (limbs.isEmpty())
        {
            draw.draw(plan, null, null);

            return;
        }

        Set<String> named = new HashSet<>();
        Map<Group, Set<String>> groups = new LinkedHashMap<>();
        Map<Group, String> representative = new LinkedHashMap<>();

        for (String limb : limbs)
        {
            String bone = boneOf(limb);
            Group key = new Group(planOf(plan, limb, bounds), outline.applyAsInt(limb));

            named.add(bone);
            groups.computeIfAbsent(key, (k) -> new HashSet<>()).add(bone);
            representative.putIfAbsent(key, limb);
        }

        draw.draw(planOf(plan, null, bounds), MobLimbFilter.except(named), null);

        for (Map.Entry<Group, Set<String>> entry : groups.entrySet())
        {
            draw.draw(entry.getKey().plan(), MobLimbFilter.only(entry.getValue()), representative.get(entry.getKey()));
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

    private record Group(ColorPassPlan plan, int outline)
    {}
}
