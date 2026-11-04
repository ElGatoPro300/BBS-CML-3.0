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
public final class CopyNesting
{
    /** Opacity at or under which the renderers skip a copy. */
    private static final double HIDDEN_ALPHA = 0.001D;

    private CopyNesting()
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

    public static List<CopyInstance> plan(List<Level> levels, double tick)
    {
        if (levels.isEmpty())
        {
            return TrailPlanner.plan(new TrailSettings(0, 0D, 0D, "linear", false, 0D, 0, false, 0D), null, tick);
        }

        Level first = levels.get(0);
        List<CopyInstance> instances = new ArrayList<>();

        for (CopyInstance instance : first.planner().plan(tick, InstanceContext.ROOT))
        {
            instances.add(withAges(instance, List.of(tick - instance.time())));
        }

        for (int i = 1; i < levels.size(); i++)
        {
            Level level = levels.get(i);
            List<CopyInstance> next = new ArrayList<>();

            for (CopyInstance outer : instances)
            {
                /* The copies of a copy that is not drawn are not drawn either (the visibility and the opacity multiply) */
                if (!outer.visible() || outer.alpha() <= HIDDEN_ALPHA)
                {
                    continue;
                }

                for (CopyInstance inner : level.planner().plan(outer.time(), outer.context()))
                {
                    CopyInstance composed = compose(outer, inner);

                    if (isDrawable(composed))
                    {
                        next.add(composed);
                    }
                }
            }

            instances = next;
        }

        List<CopyInstance> drawable = new ArrayList<>(instances.size());

        for (CopyInstance instance : instances)
        {
            if (isDrawable(instance))
            {
                drawable.add(instance);
            }
        }

        return order(fade(drawable), tick);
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

    private static CopyInstance compose(CopyInstance outer, CopyInstance inner)
    {
        List<Double> ages = new ArrayList<>(outer.ages());

        ages.add(outer.time() - inner.time());

        boolean frozen = inner.frozen() || outer.frozen();
        int anchor = inner.frozen() ? inner.anchor() : outer.anchor();

        return new CopyInstance(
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
            CopyLimbDeltas.compose(outer.limbs(), inner.limbs()),
            outer.livePose() || inner.livePose(),
            (outer.livePose() ? outer.poseLag() : 0D) + (inner.livePose() ? inner.poseLag() : 0D),
            outer.localOffset().plus(inner.localOffset()),
            inner.fade() != null ? inner.fade() : outer.fade()
        );
    }

    /** Angles add up; the pivot of the inner copy wins when it rotates, else the outer one stays. */
    private static CopyRotation compose(CopyRotation outer, CopyRotation inner)
    {
        CopyRotation pivot = inner.isRotated() || inner.hasPivot() ? inner : outer;

        return new CopyRotation(
            outer.x() + inner.x(), outer.y() + inner.y(), outer.z() + inner.z(),
            pivot.pivotX(), pivot.pivotY(), pivot.pivotZ()
        );
    }

    private static CopyInstance withAges(CopyInstance instance, List<Double> ages)
    {
        return new CopyInstance(
            instance.index(), instance.frozen(), instance.time(), instance.visible(), instance.alpha(), instance.shadow(),
            instance.anchor(), instance.offsetX(), instance.offsetY(), instance.offsetZ(),
            instance.scaleX(), instance.scaleY(), instance.scaleZ(), instance.context(), ages, instance.rotation(), instance.limbs(), instance.livePose(), instance.poseLag(),
            instance.localOffset(), instance.fade()
        );
    }

    /**
     * The fade by distance of the copies whose Trail counts the separation: the distance is the path of the form plus how far the
     * offsets of the nesting (the Array) set the copy apart from it.
     */
    private static List<CopyInstance> fade(List<CopyInstance> instances)
    {
        List<CopyInstance> faded = new ArrayList<>(instances.size());

        for (CopyInstance instance : instances)
        {
            if (instance.fade() == null)
            {
                faded.add(instance);

                continue;
            }

            CopyLocalOffset local = instance.localOffset();
            double separation = Math.sqrt(
                instance.offsetX() * instance.offsetX() + instance.offsetY() * instance.offsetY() + instance.offsetZ() * instance.offsetZ()
                    + local.x() * local.x() + local.y() * local.y() + local.z() * local.z()
            );

            faded.add(instance.withAlpha(instance.alpha() * instance.fade().factor(separation)));
        }

        return faded;
    }

    /** The original first, then the others from the newest to the oldest, indexed by position. */
    private static List<CopyInstance> order(List<CopyInstance> instances, double tick)
    {
        List<CopyInstance> sorted = new ArrayList<>(instances);

        sorted.sort(Comparator.comparingDouble((CopyInstance instance) -> tick - instance.time()));

        List<CopyInstance> result = new ArrayList<>(sorted.size());

        for (CopyInstance instance : sorted)
        {
            if (isOriginal(instance))
            {
                result.add(instance);
            }
        }

        for (CopyInstance instance : sorted)
        {
            if (!isOriginal(instance))
            {
                result.add(instance);
            }
        }

        List<CopyInstance> indexed = new ArrayList<>(result.size());

        for (int i = 0; i < result.size(); i++)
        {
            CopyInstance instance = result.get(i);

            indexed.add(new CopyInstance(
                i, instance.frozen(), instance.time(), instance.visible(), instance.alpha(), instance.shadow(),
                instance.anchor(), instance.offsetX(), instance.offsetY(), instance.offsetZ(),
                instance.scaleX(), instance.scaleY(), instance.scaleZ(), instance.context(), instance.ages(), instance.rotation(), instance.limbs(), instance.livePose(), instance.poseLag(),
                instance.localOffset(), null
            ));
        }

        return indexed;
    }

    /**
     * The original, or a copy the renderers would draw: the hidden ones and those at or under the opacity they skip are left out of the
     * plan, so they cost nothing in the composition, the fade and the order (most copies of a nested generator).
     */
    private static boolean isDrawable(CopyInstance instance)
    {
        return isOriginal(instance) || (instance.visible() && instance.alpha() > HIDDEN_ALPHA);
    }

    /** Every Trail of the nesting is at its own index 0. */
    private static boolean isOriginal(CopyInstance instance)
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
