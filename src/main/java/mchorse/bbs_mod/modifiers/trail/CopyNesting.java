package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.ArrayList;
import java.util.Arrays;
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
    /** Every copy of a level takes part, and not one. */
    private static final int ALL = -1;

    private CopyNesting()
    {
    }

    /** The place of the copies of a generator that moves them around the form (an Array with an offset object), relative to the form. */
    @FunctionalInterface
    public interface Motion
    {
        /** @return the translation (X, Y, Z) of the copy {@code copy} of the generator at a time */
        double[] offset(int copy, double time);

        /** Whether the translation is in the frame of the form (it turns with the form) and not in the world axes. */
        default boolean local()
        {
            return false;
        }

        /**
         * What the translation of a copy depends on besides the time, for a path of it to be kept from one frame to the next; {@code null} when
         * the past of the copy changes with the present (its generator has keys on what places the copies).
         */
        default Object key(int copy)
        {
            return null;
        }
    }

    /** One copy of a generator that moves its copies; {@code level} is the place of the generator in the nesting. */
    public record Place(int level, Motion motion, int copy)
    {
        public double[] at(double time)
        {
            return this.motion.offset(this.copy, time);
        }

        public boolean local()
        {
            return this.motion.local();
        }

        public Object key()
        {
            return this.motion.key(this.copy);
        }
    }

    /** What a Trail spaced by distance needs to follow the path of a copy the generators after it make, instead of the path of the form. */
    @FunctionalInterface
    public interface Retarget
    {
        /**
         * @param places   the places that together set the copy apart from the form, one for each generator that moves it
         * @param earliest the earliest time the planner is asked at
         * @return the planner of the Trail whose axis is the path of that copy
         */
        CopyPlanner following(List<Place> places, double earliest);
    }

    /**
     * One generator of the nesting, outermost first.
     *
     * @param planner  the planner with its settings and host bound
     * @param window   how far back in time the generator reads the history
     * @param motion   the place of the copies of a generator that moves them around the form, or {@code null}
     * @param retarget how a Trail spaced by distance follows the path of a copy the generators after it move, or {@code null}
     */
    public record Level(CopyPlanner planner, double window, Motion motion, Retarget retarget)
    {
        /** A level that follows nothing and offers nothing. */
        public Level(CopyPlanner planner, double window)
        {
            this(planner, window, null, null);
        }

        /** A Trail level. */
        public Level(TrailSettings settings, TrailHost host)
        {
            this(settings, host, null);
        }

        /** A Trail level that can follow the copies of the generators after it. */
        public Level(TrailSettings settings, TrailHost host, Retarget retarget)
        {
            this(TrailPlanner.of(settings, host), settings.window(), null, retarget);
        }
    }

    /**
     * The copies of every generator, each one on the copies of the ones before it.
     *
     * <p>A Trail spaced by distance follows the path of what it leaves behind. When generators after it move their copies around the form (they turn
     * around an object), each of those copies has a path of its own: the form plus its places. So the plan is made once for each of them (a
     * branch), and every Trail before them is spaced on that path: its copies keep trailing the one that moves when the form stands still. The
     * copy 0 of such a generator is the form, and the Trail follows the form for it.</p>
     */
    public static List<CopyInstance> plan(List<Level> levels, double tick)
    {
        if (levels.isEmpty())
        {
            return TrailPlanner.plan(new TrailSettings(0, 0D, 0D, "linear", false, 0D, 0, false, 0D), null, tick);
        }

        int follower = follower(levels);
        List<CopyInstance> shared = null;

        /* What comes before the first Trail that follows is the same in every branch */
        for (int i = 0; i < follower; i++)
        {
            shared = step(levels.get(i).planner(), shared, tick, ALL);
        }

        List<CopyInstance> instances = new ArrayList<>();

        for (int[] branch : branches(levels, follower, tick))
        {
            List<CopyInstance> current = shared;

            for (int i = follower; i < levels.size(); i++)
            {
                current = step(planner(levels, i, branch, current, tick), current, tick, branch[i]);
            }

            for (CopyInstance instance : current)
            {
                if (isDrawable(instance))
                {
                    instances.add(instance);
                }
            }
        }

        return order(fade(instances), tick);
    }

    /** @return the first Trail that has something after it to follow, or the number of levels when there is none */
    private static int follower(List<Level> levels)
    {
        for (int i = 0; i < levels.size(); i++)
        {
            if (levels.get(i).retarget() == null)
            {
                continue;
            }

            for (int j = i + 1; j < levels.size(); j++)
            {
                if (levels.get(j).motion() != null)
                {
                    return i;
                }
            }
        }

        return levels.size();
    }

    /** Every combination of one copy of each generator that moves its copies after the follower; {@link #ALL} for the other levels. */
    private static List<int[]> branches(List<Level> levels, int follower, double tick)
    {
        List<int[]> branches = new ArrayList<>();
        int[] all = new int[levels.size()];

        Arrays.fill(all, ALL);
        branches.add(all);

        for (int i = follower + 1; i < levels.size(); i++)
        {
            if (levels.get(i).motion() == null)
            {
                continue;
            }

            int count = levels.get(i).planner().plan(tick, InstanceContext.ROOT).size();
            List<int[]> next = new ArrayList<>(branches.size() * count);

            for (int[] branch : branches)
            {
                for (int copy = 0; copy < count; copy++)
                {
                    int[] chosen = branch.clone();

                    chosen[i] = copy;
                    next.add(chosen);
                }
            }

            branches = next;
        }

        return branches;
    }

    /** The planner of a level in a branch: a Trail that follows is spaced on the path of the copy the branch is about. */
    private static CopyPlanner planner(List<Level> levels, int index, int[] branch, List<CopyInstance> outers, double tick)
    {
        Level level = levels.get(index);

        if (level.retarget() == null)
        {
            return level.planner();
        }

        List<Place> places = new ArrayList<>();

        for (int i = index + 1; i < levels.size(); i++)
        {
            if (branch[i] > 0)
            {
                places.add(new Place(i, levels.get(i).motion(), branch[i]));
            }
        }

        if (places.isEmpty())
        {
            return level.planner();
        }

        double earliest = tick;

        if (outers != null)
        {
            for (CopyInstance outer : outers)
            {
                earliest = Math.min(earliest, outer.time());
            }
        }

        return level.retarget().following(places, earliest);
    }

    /**
     * Adds a generator to the nesting.
     *
     * @param outers what the generators before it drew, or {@code null} for the first one
     * @param only   the copy of the generator to keep, or {@link #ALL}
     */
    private static List<CopyInstance> step(CopyPlanner planner, List<CopyInstance> outers, double tick, int only)
    {
        List<CopyInstance> instances = new ArrayList<>();

        if (outers == null)
        {
            for (CopyInstance instance : planner.plan(tick, InstanceContext.ROOT))
            {
                instances.add(withAges(instance, List.of(tick - instance.time())));
            }

            return instances;
        }

        for (CopyInstance outer : outers)
        {
            /* The copies of a copy that is not drawn are not drawn either (the visibility and the opacity multiply) */
            if (!outer.visible() || outer.alpha() <= HIDDEN_ALPHA)
            {
                continue;
            }

            for (CopyInstance inner : planner.plan(outer.time(), outer.context()))
            {
                if (only != ALL && inner.context().getIndex() != only)
                {
                    continue;
                }

                CopyInstance composed = compose(outer, inner);

                if (isDrawable(composed))
                {
                    instances.add(composed);
                }
            }
        }

        return instances;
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
        int anchor = inner.isAnchored() ? inner.anchor() : outer.anchor();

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
            inner.fade() != null ? inner.fade() : outer.fade(),
            outer.along() || inner.along()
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
            instance.localOffset(), instance.fade(), instance.along()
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
                instance.localOffset(), null, instance.along()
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
