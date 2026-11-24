package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The time each modifier of the stack is evaluated at while drawing a Trail
 * instance. A Trail delays the modifiers <em>before</em> it (they shape the
 * state that is copied); the ones after it run at the current tick unless the
 * Trail asks for "later modifiers use the copy's time". With nested Trails a
 * modifier is delayed by every Trail that comes after it. Zero-UI.
 */
public final class CopyTiming
{
    private CopyTiming()
    {
    }

    /** Enabled Trails of the stack in evaluation order. */
    public static List<CopyGenerator> trails(List<Modifier> ordered)
    {
        List<CopyGenerator> trails = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            if (modifier instanceof CopyGenerator generator)
            {
                trails.add(generator);
            }
        }

        return trails;
    }

    /**
     * @param ordered the modifiers in evaluation order
     * @param trails  the Trails of the nesting, outermost first (a subset of {@code ordered})
     * @param now     the current tick
     * @return the tick of every modifier whose time is not the copy's own time ({@code now} minus
     *         the instance's total age), or an empty map when all of them are
     */
    public static Map<Modifier, Float> modifierTicks(List<Modifier> ordered, List<? extends CopyGenerator> trails, CopyInstance instance, double now)
    {
        return modifierTicks(ordered, trails, instance, now, ModifierKeyframeContext.FORM_DEFAULTS, null);
    }

    /** The same, with the keys the options of the generators are read from. */
    public static Map<Modifier, Float> modifierTicks(
        List<Modifier> ordered,
        List<? extends CopyGenerator> trails,
        CopyInstance instance,
        double now,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps
    )
    {
        Map<Modifier, Float> ticks = new IdentityHashMap<>();
        List<Double> ages = instance.ages().isEmpty() ? List.of(now - instance.time()) : instance.ages();
        double total = 0D;

        for (double age : ages)
        {
            total += age;
        }

        /* A live copy shows the form as it is now (less its lag): what the Trail copies (the modifiers before it) is not delayed by its age */
        boolean live = instance.livePose();
        int[] positions = new int[trails.size()];

        for (int k = 0; k < positions.length; k++)
        {
            positions[k] = indexOf(ordered, trails.get(k).modifier());
        }

        for (int p = 0; p < ordered.size(); p++)
        {
            double shift = 0D;

            boolean before = false;

            for (int k = 0; k < positions.length && k < ages.size(); k++)
            {
                before |= p < positions[k];

                if (p < positions[k] ? !live : trails.get(k).laterUsesCopyTime(context, maps, (float) now))
                {
                    shift += ages.get(k);
                }
            }

            /* A live copy runs the form it copies at its own lag, not at the age it was left with */
            if (live && before)
            {
                shift += instance.poseLag();
            }

            if (Math.abs(shift - total) > 1.0E-9D)
            {
                ticks.put(ordered.get(p), (float) (now - shift));
            }
        }

        return ticks;
    }

    private static int indexOf(List<Modifier> ordered, Modifier modifier)
    {
        for (int i = 0; i < ordered.size(); i++)
        {
            if (ordered.get(i) == modifier)
            {
                return i;
            }
        }

        return -1;
    }
}
