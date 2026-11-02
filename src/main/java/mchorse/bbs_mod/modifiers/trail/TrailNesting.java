package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Composes the plans of nested Trails (a Trail after another one in the stack).
 * Each instance of the outer Trail is the "original" the next Trail copies, so
 * the delays add up, the opacities multiply and the offsets / scales compose;
 * the contexts nest (the inner one sees the outer one as its parent). The
 * result keeps the contract of {@link TrailPlanner#plan}: index 0 is the
 * original and the rest run from the newest to the oldest, so a renderer can
 * draw them from the end. Zero-UI.
 */
public final class TrailNesting
{
    private TrailNesting()
    {
    }

    /**
     * One generator of the nesting, outermost first.
     *
     * @param planner the planner with its settings and host bound
     * @param window  how far back in time the generator reads the history
     */
    public record Level(CopyPlanner planner, double window)
    {
        /** A Trail level. */
        public Level(TrailSettings settings, TrailHost host)
        {
            this(TrailPlanner.of(settings, host), settings.window());
        }
    }

    public static List<TrailInstance> plan(List<Level> levels, double tick)
    {
        if (levels.isEmpty())
        {
            return TrailPlanner.plan(new TrailSettings(0, 0D, 0D, "linear", false, 0D, 0, false, 0D), null, tick);
        }

        Level first = levels.get(0);
        List<TrailInstance> instances = new ArrayList<>();

        for (TrailInstance instance : first.planner().plan(tick, InstanceContext.ROOT))
        {
            instances.add(withAges(instance, List.of(tick - instance.time())));
        }

        for (int i = 1; i < levels.size(); i++)
        {
            Level level = levels.get(i);
            List<TrailInstance> next = new ArrayList<>();

            for (TrailInstance outer : instances)
            {
                for (TrailInstance inner : level.planner().plan(outer.time(), outer.context()))
                {
                    next.add(compose(outer, inner));
                }
            }

            instances = next;
        }

        return order(instances, tick);
    }

    /** Sum of the history windows of every Trail: how far back the composition can reach. */
    public static double window(List<Level> levels)
    {
        double window = 0D;

        for (Level level : levels)
        {
            window += level.window();
        }

        return window;
    }

    private static TrailInstance compose(TrailInstance outer, TrailInstance inner)
    {
        List<Double> ages = new ArrayList<>(outer.ages());

        ages.add(outer.time() - inner.time());

        boolean frozen = inner.frozen() || outer.frozen();
        int anchor = inner.frozen() ? inner.anchor() : outer.anchor();

        return new TrailInstance(
            0,
            frozen,
            inner.time(),
            outer.visible() && inner.visible(),
            outer.alpha() * inner.alpha(),
            outer.shadow() && inner.shadow(),
            anchor,
            outer.offsetX() + inner.offsetX(),
            outer.offsetY() + inner.offsetY(),
            outer.offsetZ() + inner.offsetZ(),
            outer.scaleX() * inner.scaleX(),
            outer.scaleY() * inner.scaleY(),
            outer.scaleZ() * inner.scaleZ(),
            inner.context(),
            ages,
            compose(outer.rotation(), inner.rotation()),
            TrailLimbDeltas.compose(outer.limbs(), inner.limbs()),
            outer.livePose() || inner.livePose(),
            (outer.livePose() ? outer.poseLag() : 0D) + (inner.livePose() ? inner.poseLag() : 0D),
            outer.localOffset().plus(inner.localOffset())
        );
    }

    /** Angles add up; the pivot of the inner copy wins when it rotates, else the outer one stays. */
    private static TrailRotation compose(TrailRotation outer, TrailRotation inner)
    {
        TrailRotation pivot = inner.isRotated() || inner.hasPivot() ? inner : outer;

        return new TrailRotation(
            outer.x() + inner.x(), outer.y() + inner.y(), outer.z() + inner.z(),
            pivot.pivotX(), pivot.pivotY(), pivot.pivotZ()
        );
    }

    private static TrailInstance withAges(TrailInstance instance, List<Double> ages)
    {
        return new TrailInstance(
            instance.index(), instance.frozen(), instance.time(), instance.visible(), instance.alpha(), instance.shadow(),
            instance.anchor(), instance.offsetX(), instance.offsetY(), instance.offsetZ(),
            instance.scaleX(), instance.scaleY(), instance.scaleZ(), instance.context(), ages, instance.rotation(), instance.limbs(), instance.livePose(), instance.poseLag(),
            instance.localOffset()
        );
    }

    /** The original first, then the others from the newest to the oldest, indexed by position. */
    private static List<TrailInstance> order(List<TrailInstance> instances, double tick)
    {
        List<TrailInstance> sorted = new ArrayList<>(instances);

        sorted.sort(Comparator.comparingDouble((TrailInstance instance) -> tick - instance.time()));

        List<TrailInstance> result = new ArrayList<>(sorted.size());

        for (TrailInstance instance : sorted)
        {
            if (isOriginal(instance))
            {
                result.add(instance);
            }
        }

        for (TrailInstance instance : sorted)
        {
            if (!isOriginal(instance))
            {
                result.add(instance);
            }
        }

        List<TrailInstance> indexed = new ArrayList<>(result.size());

        for (int i = 0; i < result.size(); i++)
        {
            TrailInstance instance = result.get(i);

            indexed.add(new TrailInstance(
                i, instance.frozen(), instance.time(), instance.visible(), instance.alpha(), instance.shadow(),
                instance.anchor(), instance.offsetX(), instance.offsetY(), instance.offsetZ(),
                instance.scaleX(), instance.scaleY(), instance.scaleZ(), instance.context(), instance.ages(), instance.rotation(), instance.limbs(), instance.livePose(), instance.poseLag(),
                instance.localOffset()
            ));
        }

        return indexed;
    }

    /** Every Trail of the nesting is at its own index 0. */
    private static boolean isOriginal(TrailInstance instance)
    {
        for (int index : instance.context().getPath())
        {
            if (index != 0)
            {
                return false;
            }
        }

        return true;
    }
}
