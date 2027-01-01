import mchorse.bbs_mod.modifiers.array.ArrayFitType;

import org.joml.Vector3d;
import mchorse.bbs_mod.modifiers.array.ArrayHost;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayModifierType;
import mchorse.bbs_mod.modifiers.array.ArrayObjectMode;
import mchorse.bbs_mod.modifiers.array.ArrayObjectOffset;
import mchorse.bbs_mod.modifiers.array.ArrayPlanner;
import mchorse.bbs_mod.modifiers.array.ArraySettings;
import mchorse.bbs_mod.modifiers.array.ArraySpace;
import mchorse.bbs_mod.modifiers.array.ArrayStep;
import mchorse.bbs_mod.modifiers.array.ArrayTransform;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierNames;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyTiming;
import mchorse.bbs_mod.modifiers.trail.CopyVariables;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailCopyPath;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailLazyAxis;
import mchorse.bbs_mod.modifiers.trail.TrailLimbVariable;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.trail.TrailThreshold;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * Checks (AR2) the Array in the domain: the step and the place of each copy, the count of both fit types and its
 * cap, local and world space, the delay of the pose and of the position, the fade, a rule per copy, the nesting
 * with a Trail and the shape of the type. Nothing draws it yet.
 */
public class ArrayModifierCheck
{
    private static final double NOW = 50D;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < 1.0E-6D;
    }

    private static ArrayHost host(String id, double[] size, DoubleFunction<ArrayTransform> object, BiFunction<InstanceContext, Double, ModifierOverrides> overrides)
    {
        return new ArrayHost()
        {
            @Override
            public double firstTick()
            {
                return 0D;
            }

            @Override
            public String generatorId()
            {
                return id;
            }

            @Override
            public double[] formSize()
            {
                return size == null ? ArrayHost.super.formSize() : size;
            }

            @Override
            public ArrayTransform objectOffset(double time)
            {
                return object == null ? null : object.apply(time);
            }

            @Override
            public ModifierOverrides overrides(InstanceContext base, double tick)
            {
                return overrides == null ? null : overrides.apply(base, tick);
            }
        };
    }

    private static ArraySettings settings(ArrayFitType fit, int count, double length, double relativeX, double constantX, ArraySpace space, double delay, boolean delayPosition)
    {
        return new ArraySettings(
            fit, count, length, relativeX, 0D, 0D, constantX, 0D, 0D, space, delay, delayPosition,
            1D, "linear", null, false, false, 0D, 1D, ArraySettings.DEFAULT_MAX_COPIES
        );
    }

    private static TrailHost trailHost(TrailAxis axis)
    {
        return new TrailHost()
        {
            @Override
            public double firstTick()
            {
                return 0D;
            }

            @Override
            public boolean freezeAt(double time)
            {
                return false;
            }

            @Override
            public String generatorId()
            {
                return "trail-d";
            }

            @Override
            public TrailAxis axis()
            {
                return axis;
            }

            @Override
            public TrailAxis pathAxis()
            {
                return axis;
            }
        };
    }

    private static ArraySettings fixed(int count, double relativeX, double constantX, ArraySpace space)
    {
        return settings(ArrayFitType.FIXED_COUNT, count, 0D, relativeX, constantX, space, 0D, false);
    }

    /** The form goes along X and an object turns around it; the paths are kept as a film does. */
    private static final class Walk implements CopyEnvironment.FormPath
    {
        private final double speed;
        private final double from;
        private final Map<String, Object> keys = new HashMap<>();
        private final Map<String, TrailAxis> paths = new HashMap<>();

        private Walk(double speed, double from)
        {
            this.speed = speed;
            this.from = from;
        }

        @Override
        public CopyEnvironment.FormPlace at(double time)
        {
            return new CopyEnvironment.FormPlace(time * this.speed, 0D, 0D, 0D, null);
        }

        @Override
        public boolean active(TrailModifier trail, double time)
        {
            return time >= this.from;
        }

        @Override
        public TrailAxis kept(String slot, Object key, Supplier<TrailAxis> path)
        {
            if (!key.equals(this.keys.put(slot, key)))
            {
                this.paths.put(slot, path.get());
            }

            return this.paths.get(slot);
        }
    }

    /** The times of the copies whose indices after the first Trail are the given ones, oldest first. */
    private static List<Double> times(Walk walk, List<Modifier> stack, Set<Modifier> turning, float tick, Integer... after)
    {
        TrailAxis form = new TrailLazyAxis(0D, 0.25D, (t) -> walk.active(null, t), (t, step) -> walk.speed * step, 0D);
        CopyEnvironment environment = new CopyEnvironment(
            (trail, distance) -> distance ? form : null, null,
            (generator, context, maps, at) -> !turning.contains(generator) ? null : (time) ->
                new ArrayTransform(2D * Math.cos(time * 0.1D), 0D, 2D * Math.sin(time * 0.1D), 0D, 0D, 0D, 1D, 1D, 1D),
            walk
        );
        List<CopyNesting.Level> levels = new ArrayList<>();

        for (Modifier modifier : stack)
        {
            levels.add(((CopyGenerator) modifier).level(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, 0D, tick, true, environment));
        }

        return CopyNesting.plan(levels, tick).stream()
            .filter((copy) -> copy.visible() && copy.context().getPath().subList(1, stack.size()).equals(List.of(after)))
            .map((copy) -> Math.round(copy.time() * 1000D) / 1000D).sorted().toList();
    }

    private static TrailModifier byDistance(float distance)
    {
        TrailModifier trail = new TrailModifier();

        trail.copies.set(3);
        trail.spacing.set(1);
        trail.distance.set(distance);

        return trail;
    }

    private static ArrayModifier pair()
    {
        ArrayModifier array = new ArrayModifier();

        array.count.set(2F);

        return array;
    }

    /** A Trail spaced by distance follows what the generators after it move, wherever they are in the nesting. */
    private static void checkFollowing()
    {
        TrailModifier trail = byDistance(1F);
        TrailModifier second = byDistance(0.5F);
        ArrayModifier around = pair();
        ArrayModifier still = pair();
        ArrayModifier other = pair();
        Set<Modifier> turning = Set.of(around, other);
        List<Double> two = times(new Walk(0D, 0D), List.of(trail, around), turning, 60F, 1);

        check(two.size() == 4, "the copies trail the copy that turns while the form stands still: " + two);
        check(times(new Walk(0D, 0D), List.of(trail, around), turning, 60F, 0).size() == 1, "and none is left behind the form");
        check(times(new Walk(0D, 0D), List.of(trail, still, around), turning, 60F, 0, 1).equals(two), "an Array in between that does not move its copies changes nothing");
        check(times(new Walk(0D, 0D), List.of(trail, still, around), turning, 60F, 1, 1).equals(two), "for any of its copies");
        check(times(new Walk(0D, 0D), List.of(trail, around, still), turning, 60F, 1, 1).equals(two), "nor does one after it");
        check(times(new Walk(0D, 0D), List.of(trail, around, other), turning, 60F, 1, 0).equals(two), "with two that turn, the copy only one of them moves has the path of that one");

        List<Double> both = times(new Walk(0D, 0D), List.of(trail, around, other), turning, 60F, 1, 1);

        check(both.size() == 4 && both.get(2) > two.get(2), "and the copy both move travels more, so its copies are closer in time: " + both);
        check(times(new Walk(0D, 0D), List.of(trail, second, around), turning, 60F, 0, 1).equals(two), "a Trail before another one follows the copy too");
        check(times(new Walk(0D, 0D), List.of(trail, second, around), turning, 60F, 1, 1).size() == 4, "and the Trail in between leaves its own copies on each of them");

        /* The stamps of the freeze mode stay where they were left, however long the film is */
        Walk walk = new Walk(0.2D, 0D);

        trail.freeze.set(true);
        trail.freezeInterval.set(2F);
        trail.lookback.set(60F);

        List<Double> before = times(walk, List.of(trail, around), turning, 301F, 1);
        List<Double> after = times(walk, List.of(trail, around), turning, 302F, 1);

        check(before.size() == 4 && before.subList(0, 3).equals(after.subList(0, 3)), "a stamp left behind a copy that turns stays where it was left: " + before + " " + after);

        /* A Trail that was off left nothing behind */
        trail.freeze.set(false);
        check(times(new Walk(0.2D, 100D), List.of(trail, around), turning, 104F, 1).get(0) >= 100D, "no copy is from before the Trail was on");
    }

    public static void main(String[] args)
    {
        String id = "array-a";

        /* The step: relative offset times the size of the form, plus the constant offset */
        ArrayStep step = ArrayStep.of(fixed(4, 1D, 0.5D, ArraySpace.LOCAL), new double[] {2D, 1D, 1D}, null);

        check(near(step.length(), 2.5D), "the step is relative times size plus constant");

        List<ArrayTransform> row = step.placements(4);

        check(row.size() == 4 && near(row.get(0).tx(), 0D) && near(row.get(1).tx(), 2.5D) && near(row.get(3).tx(), 7.5D), "the copies are the step applied i times");
        check(near(row.get(3).sx(), 1D) && near(row.get(3).rx(), 0D) && near(row.get(3).ry(), 0D), "a plain step does not scale or turn");

        /* Fit length: as many steps as fit in the length, at least one, at most the cap */
        ArraySettings fit = settings(ArrayFitType.FIT_LENGTH, 4, 10D, 0D, 2D, ArraySpace.LOCAL, 0D, false);

        check(ArrayPlanner.count(fit, host(id, null, null, null), NOW) == 5, "fit length 10 with a step of 2 gives 5 copies, the original included");
        check(ArrayPlanner.count(settings(ArrayFitType.FIT_LENGTH, 4, 10D, 0D, 0D, ArraySpace.LOCAL, 0D, false), host(id, null, null, null), NOW) == 1, "a step of zero gives one copy");
        check(ArrayPlanner.count(settings(ArrayFitType.FIT_LENGTH, 4, 1D, 0D, 2D, ArraySpace.LOCAL, 0D, false), host(id, null, null, null), NOW) == 1, "a length shorter than a step gives one copy");

        ArraySettings capped = new ArraySettings(
            ArrayFitType.FIT_LENGTH, 4, 1000000D, 0D, 0D, 0D, 1D, 0D, 0D, ArraySpace.LOCAL, 0D, false, 1D, "linear", null, false, false, 0D, 1D, 20
        );

        check(ArrayPlanner.count(capped, host(id, null, null, null), NOW) == 20, "the cap clamps a huge length");
        check(ArrayPlanner.count(fixed(5000, 1D, 0D, ArraySpace.LOCAL), host(id, null, null, null), NOW) == ArraySettings.DEFAULT_MAX_COPIES, "the cap clamps a huge fixed count");
        check(ArrayModifier.maxCopies() == 1000, "the maximum of copies is 1000 by default");

        /* The object offset: 90 degrees about Y and a translation of 1 along X, scaled by 2 */
        ArrayStep spiral = ArrayStep.of(fixed(3, 0D, 0D, ArraySpace.LOCAL), new double[] {1D, 1D, 1D}, new ArrayTransform(1D, 0D, 0D, 0D, 90D, 0D, 2D, 2D, 2D));
        List<ArrayTransform> turned = spiral.placements(3);

        check(near(turned.get(1).tx(), 1D) && near(turned.get(1).tz(), 0D), "the first step of an object offset is its translation");
        check(near(turned.get(2).tx(), 1D) && near(turned.get(2).tz(), -2D), "the second step is turned and scaled by the object (1 + turn(2, 0, 0) = (1, 0, -2))");
        check(near(turned.get(2).sx(), 4D), "the scale of the copies is the step scale to the power i");
        check(near(turned.get(1).ry(), 90D), "the first copy is turned by the object");

        List<ArrayTransform> slow = ArrayStep.of(fixed(3, 0D, 0D, ArraySpace.LOCAL), new double[] {1D, 1D, 1D}, new ArrayTransform(0D, 0D, 0D, 0D, 40D, 0D, 1D, 1D, 1D)).placements(3);

        check(near(slow.get(2).ry(), 80D) && near(slow.get(2).rx(), 0D) && near(slow.get(2).rz(), 0D), "the rotation of the copies adds up (" + slow.get(2).ry() + ")");

        /* Local space: the translation goes to the local offset; world space: to the offset of the world */
        List<CopyInstance> local = ArrayPlanner.plan(fixed(4, 0D, 2D, ArraySpace.LOCAL), host(id, null, null, null), NOW);

        check(local.size() == 4 && local.get(0).index() == 0 && local.get(0).alpha() == 1D && !local.get(0).localOffset().isMoved(), "the original is index 0, untouched");
        check(near(local.get(2).localOffset().x(), 4D) && near(local.get(2).offsetX(), 0D), "local space: the place is the local offset");
        check(local.get(2).hasLocalTransform(), "a copy with a local offset needs a local transform");

        List<CopyInstance> world = ArrayPlanner.plan(fixed(4, 0D, 2D, ArraySpace.WORLD), host(id, null, null, null), NOW);

        check(near(world.get(2).offsetX(), 4D) && !world.get(2).localOffset().isMoved(), "world space: the place is the offset of the world");

        /* The delay of the pose: the place is the present, the pose runs behind */
        List<CopyInstance> lagged = ArrayPlanner.plan(settings(ArrayFitType.FIXED_COUNT, 4, 0D, 1D, 0D, ArraySpace.LOCAL, 3D, false), host(id, null, null, null), NOW);

        for (int k = 1; k < 4; k++)
        {
            CopyInstance copy = lagged.get(k);

            check(near(copy.time(), NOW) && copy.livePose() && near(copy.poseLag(), 3D * k) && near(copy.poseTime(NOW), NOW - 3D * k), "delay: the pose of the copy " + k + " runs " + 3 * k + " ticks behind");
            check(!copy.frozen() && copy.ages().isEmpty(), "delay: the copy " + k + " is not a stamp");
        }

        /* The time of the modifiers of those copies: the ones before the Array at the delay, the ones after at the present unless asked */
        VariablesModifier above = new VariablesModifier();
        VariablesModifier below = new VariablesModifier();
        ArrayModifier timed = new ArrayModifier();
        List<Modifier> ordered = List.of(above, timed, below);
        CopyInstance second = lagged.get(2);
        Map<Modifier, Float> ticks = CopyTiming.modifierTicks(ordered, List.of(timed), second, NOW);

        check(near(ticks.get(above), NOW - 6D) && near(ticks.get(below), NOW), "delay: before the Array at the copy's time, after it at the present");

        timed.laterUseCopyTime.set(true);
        ticks = CopyTiming.modifierTicks(ordered, List.of(timed), second, NOW);
        check(near(ticks.get(above), NOW - 6D) && near(ticks.get(below), NOW - 6D), "delay: after the Array at the copy's time when it says so");

        /* Under a Step the copies are planned a little behind the present: the option still gives the time their pose is shown at */
        ticks = CopyTiming.modifierTicks(ordered, List.of(timed), second, NOW + 2D);
        check(near(ticks.get(below), second.poseTime(NOW)), "delay: and under a Step it is the time of the pose");

        /* The delay of the position: the copy is the form as it was */
        List<CopyInstance> train = ArrayPlanner.plan(settings(ArrayFitType.FIXED_COUNT, 4, 0D, 1D, 0D, ArraySpace.LOCAL, 3D, true), host(id, null, null, null), NOW);

        check(near(train.get(2).time(), NOW - 6D) && !train.get(2).livePose() && near(train.get(2).poseTime(NOW), NOW - 6D), "delay position: place and pose are both read 6 ticks ago");

        /* The object read at the instant of a delayed copy */
        List<CopyInstance> moving = ArrayPlanner.plan(
            settings(ArrayFitType.FIXED_COUNT, 3, 0D, 0D, 0D, ArraySpace.LOCAL, 10D, true),
            host(id, null, time -> new ArrayTransform(time, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D), null), NOW
        );

        check(near(moving.get(1).localOffset().x(), NOW - 10D), "delay position: the object is read at the instant of the copy (" + moving.get(1).localOffset().x() + ")");

        List<CopyInstance> present = ArrayPlanner.plan(
            settings(ArrayFitType.FIXED_COUNT, 3, 0D, 0D, 0D, ArraySpace.LOCAL, 10D, false),
            host(id, null, time -> new ArrayTransform(time, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D), null), NOW
        );

        check(near(present.get(1).localOffset().x(), NOW), "delay of the pose only: the object is read at the present");

        /* Copies whose pose would be from before the form existed are hidden */
        List<CopyInstance> early = ArrayPlanner.plan(settings(ArrayFitType.FIXED_COUNT, 4, 0D, 1D, 0D, ArraySpace.LOCAL, 10D, false), host(id, null, null, null), 15D);

        check(early.get(1).visible() && !early.get(2).visible() && early.get(2).alpha() == 0D, "a copy with no past is hidden");

        /* The fade along the copies */
        ArraySettings fade = new ArraySettings(
            ArrayFitType.FIXED_COUNT, 5, 0D, 1D, 0D, 0D, 0D, 0D, 0D, ArraySpace.LOCAL, 0D, false, 0.2D, "linear", null, false, false, 0D, 1D, 1000
        );
        List<CopyInstance> faded = ArrayPlanner.plan(fade, host(id, null, null, null), NOW);

        check(near(faded.get(4).alpha(), 0.2D) && faded.get(1).alpha() > faded.get(2).alpha() && faded.get(2).alpha() > faded.get(4).alpha(), "the opacity falls to the minimum at the last copy");

        /* A rule per copy: the odd ones are scaled, and a rule on the delay moves the pose */
        List<CopyInstance> ruled = ArrayPlanner.plan(fixed(4, 1D, 0D, ArraySpace.LOCAL), host(id, null, null, (base, tick) ->
        {
            ModifierOverrides overrides = new ModifierOverrides();

            if (base.getIndex() % 2 == 1)
            {
                overrides.add(id, CopyVariables.SCALE_X.id(), OverrideOp.SET, 3D);
                overrides.add(id, CopyVariables.DELAY.id(), OverrideOp.SET, 4D);
            }

            return overrides;
        }), NOW);

        check(near(ruled.get(1).scaleX(), 3D) && near(ruled.get(2).scaleX(), 1D) && near(ruled.get(3).scaleX(), 3D), "a rule on the scale sets it per copy");
        check(ruled.get(1).livePose() && near(ruled.get(1).poseLag(), 4D) && !ruled.get(2).livePose(), "a rule on the delay sets the lag per copy");

        /* The Limbs scope: the type offers it, and a rule moves the bone of a copy (the deltas are those of the Trail) */
        ArrayModifierType scoped = new ArrayModifierType();

        check(scoped.getSupportedScopes().contains(ModifierScope.LIMB) && scoped.getSupportedScopes().contains(ModifierScope.FORM), "the Array works in the Form and the Limbs scope");
        check(!scoped.getVariableFamilies().isEmpty() && scoped.getVariableFamilies().get(0) == CopyVariables.LIMB, "the Array exposes the per-limb family of the Trail");

        String armX = TrailLimbVariable.id("arm", 0, 0);
        List<CopyInstance> limbs = ArrayPlanner.plan(fixed(3, 1D, 0D, ArraySpace.LOCAL), host(id, null, null, (base, tick) ->
        {
            ModifierOverrides overrides = new ModifierOverrides();

            if (base.getIndex() == 2)
            {
                overrides.add(id, armX, OverrideOp.SET, 1.5D);
            }

            return overrides;
        }), NOW);

        check(limbs.get(1).limbs().isEmpty() && !limbs.get(2).limbs().isEmpty(), "a rule gives a limb delta to one copy only");
        check(near(limbs.get(2).limbs().bones().get("arm").translate(0), 1.5D), "the limb delta of a copy is the one the rule set");
        check(new ArrayModifier().targetFilter != null, "the Array carries the target filter the limb filter reads");

        /* The names of a modifier are kept per language */
        ArrayModifier named = new ArrayModifier();

        check(ModifierNames.get(named, "es_es").isEmpty(), "a modifier has no name until it is given one");
        check(ModifierNames.set(named, "es_es", "  Órbita \"A\"  "), "a name is set for a language");
        check(ModifierNames.set(named, "en_us", "Orbit"), "another language gets its own");
        check("Órbita \"A\"".equals(ModifierNames.get(named, "es_es")), "the name is trimmed and kept as it was typed");
        check("Orbit".equals(ModifierNames.get(named, "en_us")), "a language does not change the name of another one");
        check(!ModifierNames.set(named, "en_us", "Orbit"), "the same name changes nothing");
        ModifierNames.set(named, "en_us", "");
        ModifierNames.set(named, "es_es", "");
        check(named.names.get().isEmpty(), "an empty name takes it away and the stored names are empty again");

        /* The size of the form scales the relative offset */
        List<CopyInstance> big = ArrayPlanner.plan(fixed(3, 1D, 0D, ArraySpace.LOCAL), host(id, new double[] {3D, 1D, 1D}, null, null), NOW);

        check(near(big.get(1).localOffset().x(), 3D) && near(big.get(2).localOffset().x(), 6D), "the relative offset follows the size of the form");

        /* Nested with a Trail: the counts multiply and the local offsets add */
        CopyNesting.Level trail = new CopyNesting.Level(
            new TrailSettings(2, 5D, 0.1D, "linear", false, 0D, 0, false, 0D),
            new TrailHost()
            {
                @Override
                public double firstTick()
                {
                    return 0D;
                }

                @Override
                public boolean freezeAt(double time)
                {
                    return false;
                }

                @Override
                public String generatorId()
                {
                    return "trail-a";
                }
            }
        );
        CopyNesting.Level array = new CopyNesting.Level(ArrayPlanner.of(fixed(3, 0D, 2D, ArraySpace.LOCAL), host(id, null, null, null)), 0D);
        List<CopyInstance> nested = CopyNesting.plan(List.of(trail, array), NOW);

        check(nested.size() == 9, "a Trail of 3 instances and an Array of 3 give 9 (" + nested.size() + ")");
        check(nested.get(0).index() == 0 && !nested.get(0).localOffset().isMoved(), "the original of the nesting is untouched");

        double farthest = 0D;

        for (CopyInstance instance : nested)
        {
            farthest = Math.max(farthest, instance.localOffset().x());
        }

        check(near(farthest, 4D), "the local offsets of the nesting are those of the Array");

        /* A Trail spaced by distance after which an Array turns around an object: the form stands still and the copy of the Array moves, so the
         * Trail follows the path of that copy instead of staying where the form stopped */
        TrailAxis standing = new TrailAxis()
        {
            @Override
            public double value(double time)
            {
                return 0D;
            }

            @Override
            public double timeAt(double value, double notBefore, double now)
            {
                return Double.NaN;
            }
        };
        TrailSettings byDistance = new TrailSettings(2, 0D, 0.1D, "linear", false, 0D, 0, false, 0D, true, 1D, 100D);
        CopyNesting.Retarget following = (places, earliest) -> TrailPlanner.of(byDistance, trailHost(
            TrailCopyPath.axis((t) -> new CopyEnvironment.FormPlace(0D, 0D, 0D, 0D, null), places, (t) -> true, 0D, 0D)
        ));
        CopyNesting.Level distanceTrail = new CopyNesting.Level(byDistance, trailHost(standing), following);
        CopyNesting.Level turning = new CopyNesting.Level(
            ArrayPlanner.of(fixed(3, 0D, 2D, ArraySpace.WORLD), host(id, null, null, null)), 0D,
            (copy, time) -> new double[] {Math.sin(0.1D * time) * 3D * copy, 0D, 0D}, null
        );
        List<CopyInstance> trailed = CopyNesting.plan(List.of(distanceTrail, turning), NOW);
        boolean left = false;

        for (CopyInstance instance : trailed)
        {
            List<Integer> path = instance.context().getPath();

            left |= path.size() == 2 && path.get(0) > 0 && path.get(1) == 1 && instance.time() < NOW - 1D;
        }

        check(left, "a Trail by distance follows a copy of the Array that moves while the form stands still");

        /* A Trail that counts the separation: copies set apart by the Array are not faded as if they had not moved */
        TrailAxis still = new TrailAxis()
        {
            @Override
            public double value(double time)
            {
                return 5D;
            }

            @Override
            public double timeAt(double value, double notBefore, double now)
            {
                return now;
            }
        };

        for (boolean counts : new boolean[] {false, true})
        {
            CopyNesting.Level fading = new CopyNesting.Level(
                new TrailSettings(1, 5D, 1D, "linear", false, 0D, 0, false, 0D).withThreshold(new TrailThreshold(1D, 0.25D, true, counts)),
                new TrailHost()
                {
                    @Override
                    public double firstTick()
                    {
                        return 0D;
                    }

                    @Override
                    public boolean freezeAt(double time)
                    {
                        return false;
                    }

                    @Override
                    public String generatorId()
                    {
                        return "trail-b";
                    }

                    @Override
                    public TrailAxis pathAxis()
                    {
                        return still;
                    }
                }
            );
            List<CopyInstance> separated = CopyNesting.plan(List.of(fading, array), NOW);
            double best = 0D;

            for (CopyInstance instance : separated)
            {
                if (instance.localOffset().isMoved() && !instance.context().getPath().isEmpty() && instance.context().getPath().get(0) != 0)
                {
                    best = Math.max(best, instance.alpha());
                }
            }

            check(counts ? best > 0.9D : best == 0D, "the copies of the Trail set apart by an Array " + (counts ? "show when the Trail counts the separation (" + best + ")" : "stay hidden by a still form when it does not"));
        }

        /* The longest life of a copy: the Trail of copies 5, 10 and 15 ticks old with a life of 12 keeps two of them */
        TrailHost steady = new TrailHost()
        {
            @Override
            public double firstTick()
            {
                return 0D;
            }

            @Override
            public boolean freezeAt(double time)
            {
                return false;
            }

            @Override
            public String generatorId()
            {
                return "trail-c";
            }
        };
        TrailSettings lives = new TrailSettings(3, 5D, 1D, "linear", false, 0D, 0, false, 0D);
        List<CopyInstance> unlimited = TrailPlanner.plan(lives, steady, NOW);
        List<CopyInstance> limited = TrailPlanner.plan(lives.withMaxLife(12D), steady, NOW);

        check(unlimited.get(3).alpha() > 0D, "without a limit the oldest copy is there");
        check(limited.get(1).alpha() > 0D && limited.get(2).alpha() > 0D && limited.get(3).alpha() == 0D, "a copy older than the longest life is gone");
        check(lives.withMaxLife(12D, 8D).withMaster(1D).withTimeSpacing().lifeFade() == 8D, "the longest life survives the other changes of the settings");

        List<CopyInstance> fading = TrailPlanner.plan(new TrailSettings(3, 5D, 1D, "linear", false, 0D, 0, false, 0D).withMaxLife(12D, 8D), steady, NOW);

        check(fading.get(2).alpha() > 0D && fading.get(2).alpha() < 1D, "a copy near the end of its life fades out over the fade ticks (" + fading.get(2).alpha() + ")");

        List<CopyInstance> inverted = CopyNesting.plan(List.of(array, trail), NOW);

        check(inverted.size() == 9, "the Array outside the Trail gives 9 too");
        check(new CopyInstance(0, false, 0D, true, 1D, true, 0, 0D, 0D, 0D, 1D, 1D, 1D, InstanceContext.ROOT).localOffset().x() == 0D, "a Trail instance has no local offset");

        /* The modifier and its type */
        ArrayModifierType type = new ArrayModifierType();
        ArrayModifier modifier = (ArrayModifier) type.create();

        check(type.getId().equals(modifier.getType()), "the modifier is of its type");
        check(type.getAnimatableParams().contains("enabled") && !type.getDopeTrackParams().contains("enabled"), "enabled is the package row, not a child");
        check(new HashSet<>(type.getAnimatableParams()).containsAll(type.getDopeTrackParams()), "every child row is animatable");
        check(modifier.getInstanceCount() == 5, "a new Array has 5 instances");

        modifier.fitType.set(1F);

        check(modifier.getInstanceCount() == 1, "a fit to length has no count without a host");

        HashSet<String> exposed = new HashSet<>();

        for (ExposedVariable variable : type.getExposedVariables())
        {
            check(exposed.add(variable.id()), "no variable is listed twice: " + variable.id());
        }

        check(exposed.contains(TrailVariables.OPACITY.id()) && exposed.contains(CopyVariables.TRANSLATE_X.id()) && exposed.contains("relative_x"), "the shared and the own variables are exposed");
        check(TrailVariables.SCALE_X == CopyVariables.SCALE_X && TrailVariables.INSTANCE.contains(CopyVariables.OPACITY), "the Trail keeps the shared variables");

        /* The draw state of a copy carries the local offset to the renderer */
        InstanceDrawState state = InstanceDrawState.of(local.get(2));

        check(near(state.localX(), 4D) && near(state.translateX(), 0D) && state.hasLocalTransform(), "the draw state keeps the local offset apart from the translation");
        check(!InstanceDrawState.of(local.get(0)).hasLocalTransform(), "the original needs no local transform");
        check(near(InstanceDrawState.of(world.get(2)).translateX(), 4D) && near(InstanceDrawState.of(world.get(2)).localX(), 0D), "world space stays in the translation");

        /* The level an adapter gets: the size of the form it hands over, the window the lags need */
        ArrayModifier carried = new ArrayModifier();

        carried.delay.set(2F);

        List<Modifier> stack = List.of(carried);
        CopyNesting.Level level = carried.level(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, 0D, 50F, true, new CopyEnvironment(null, new double[] {3D, 1D, 1D}, null));
        List<CopyInstance> built = CopyNesting.plan(List.of(level), 50D);

        check(built.size() == 5 && near(built.get(1).localOffset().x(), 3D) && near(built.get(4).localOffset().x(), 12D), "the level uses the size the adapter hands over");
        check(near(level.window(), 8D), "the window reaches back as far as the lag of the last copy (" + level.window() + ")");
        check(carried.drawsCopies(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, 50F), "an Array with copies draws");

        carried.count.set(1F);

        check(!carried.drawsCopies(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, 50F), "an Array of one instance draws nothing");

        carried.count.set(5F);
        carried.enabled.set(false);

        check(!carried.drawsCopies(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, 50F), "a disabled Array draws nothing");

        /* Saved and loaded: every stored value comes back, an Array saved by default loads by default */
        ArrayModifier saved = new ArrayModifier();

        saved.fitType.set(1F);
        saved.count.set(12F);
        saved.length.set(7.5F);
        saved.relativeX.set(-2F);
        saved.constantZ.set(0.25F);
        saved.offsetSpace.set(1F);
        saved.delay.set(3F);
        saved.delayPosition.set(true);
        saved.minOpacity.set(0.4F);
        saved.reverseOpacity.set(true);
        saved.shadows.set(true);
        saved.fadeIn.set(5F);
        saved.targetFilter.includeBodyParts.set(false);
        saved.laterUseCopyTime.set(true);
        saved.objectReplay.set("replay-uid");
        saved.objectMode.set(1F);
        saved.objectMember.set("1/arm");

        ArrayModifier loaded = new ArrayModifier();

        loaded.fromData(saved.toData());

        check(
            loaded.fitType.get() == 1 && loaded.count.get() == 12 && near(loaded.length.get(), 7.5D) && near(loaded.relativeX.get(), -2D)
                && near(loaded.constantZ.get(), 0.25D) && loaded.offsetSpace.get() == 1 && near(loaded.delay.get(), 3D) && loaded.delayPosition.get()
                && near(loaded.minOpacity.get(), 0.4D) && loaded.reverseOpacity.get() && loaded.shadows.get() && near(loaded.fadeIn.get(), 5D)
                && !loaded.targetFilter.includeBodyParts.get() && loaded.laterUseCopyTime.get() && "replay-uid".equals(loaded.objectReplay.get()) && loaded.objectMode.get() == 1 && "1/arm".equals(loaded.objectMember.get()),
            "a saved Array loads with the same values"
        );

        ArrayModifier plain = new ArrayModifier();

        plain.fromData(new ArrayModifier().toData());

        check(plain.fitType.get() == 0 && plain.count.get() == 5 && near(plain.relativeX.get(), 1D) && plain.targetFilter.includeBodyParts.get() && !plain.delayPosition.get(), "a default Array loads by default");

        /* The offset object: where another replay stands in the frame of the carrier */
        ArrayObjectOffset.Place origin = new ArrayObjectOffset.Place(0D, 0D, 0D, 0D);
        ArrayTransform ahead = ArrayObjectOffset.relative(ArrayObjectOffset.frame(origin), ArrayObjectOffset.frame(new ArrayObjectOffset.Place(2D, 1D, 3D, 0D)));

        check(near(ahead.tx(), 2D) && near(ahead.ty(), 1D) && near(ahead.tz(), 3D) && near(ahead.ry(), 0D), "a replay in front of a replay with no turn is just its position");

        ArrayTransform turnedCarrier = ArrayObjectOffset.relative(ArrayObjectOffset.frame(new ArrayObjectOffset.Place(0D, 0D, 0D, 90D)), ArrayObjectOffset.frame(new ArrayObjectOffset.Place(0D, 0D, 2D, 120D)));

        check(near(turnedCarrier.tx(), 2D) && near(turnedCarrier.tz(), 0D), "the position is measured in the frame of the carrier (" + turnedCarrier.tx() + ", " + turnedCarrier.tz() + ")");
        check(near(turnedCarrier.ry(), -30D), "the turn is the difference of the body yaws (" + turnedCarrier.ry() + ")");

        /* The object of an Array is where its groups have it, seen from where the ones of the carrier have that one */
        Matrix4d carrier = new Matrix4d().translation(4D, 1D, 2D).rotateY(-1.1D).scale(2D);
        Matrix4d target = new Matrix4d().translation(-3D, 2D, 8D).rotateY(0.4D).scale(3D);
        ArrayTransform grouped = ArrayObjectOffset.relative(carrier, target);

        check(near(new Matrix4d(carrier).translate(grouped.tx(), grouped.ty(), grouped.tz()).getTranslation(new Vector3d()).distance(-3D, 2D, 8D), 0D) && near(grouped.sx(), 1.5D), "one step from the carrier is the object");
        check(ArrayObjectOffset.relative(new Matrix4d().scale(0D), target) == ArrayTransform.IDENTITY, "what has no size has no step");

        ArrayObjectOffset.Place same = new ArrayObjectOffset.Place(4D, 5D, 6D, 33D);
        ArrayTransform none = ArrayObjectOffset.relative(ArrayObjectOffset.frame(same), ArrayObjectOffset.frame(same));

        check(near(none.tx(), 0D) && near(none.ty(), 0D) && near(none.tz(), 0D) && near(none.ry(), 0D), "a replay that is the carrier gives no step");

        /* A limb of the form of the target: a matrix reads as translation, rotation and scale */
        Matrix4d limbMatrix = new Matrix4d().translation(1D, 2D, 3D).rotateY(Math.toRadians(40D)).scale(2D, 3D, 4D);
        ArrayTransform limb = ArrayObjectOffset.fromMatrix(limbMatrix);

        check(near(limb.tx(), 1D) && near(limb.ty(), 2D) && near(limb.tz(), 3D), "a limb matrix gives its translation");
        check(near(limb.ry(), 40D) && near(limb.rx(), 0D) && near(limb.rz(), 0D), "a limb matrix gives its rotation (" + limb.ry() + ")");
        check(near(limb.sx(), 2D) && near(limb.sy(), 3D) && near(limb.sz(), 4D), "a limb matrix gives its scale");
        check(ArrayObjectMode.fromIndex(1) == ArrayObjectMode.MEMBERS && ArrayObjectMode.fromIndex(9) == ArrayObjectMode.MEMBERS, "the object mode has two values");

        List<CopyInstance> grown = ArrayPlanner.plan(
            settings(ArrayFitType.FIXED_COUNT, 3, 0D, 0D, 0D, ArraySpace.LOCAL, 0D, false), host(id, null, time -> limb, null), NOW
        );

        check(near(grown.get(2).scaleX(), 4D) && near(grown.get(2).scaleZ(), 16D), "the scale of a limb grows the copies");

        List<CopyInstance> staircase = ArrayPlanner.plan(
            settings(ArrayFitType.FIXED_COUNT, 4, 0D, 0D, 0D, ArraySpace.LOCAL, 0D, false),
            host(id, null, time -> ahead, null), NOW
        );

        check(near(staircase.get(3).localOffset().x(), 6D) && near(staircase.get(3).localOffset().y(), 3D) && near(staircase.get(3).localOffset().z(), 9D), "an offset object steps every copy");
        check(near(new ArrayModifier().objectReplay.get().length(), 0D), "a new Array has no offset object");

        /* Everything is keyable: the options are read at the tick from the keys of the film */
        ArrayModifier keyed = new ArrayModifier();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("keys");
        keyed.count.set(5F);
        ((KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "count"), KeyframeFactories.FLOAT)).insert(0F, 3F);
        ((KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "fit_type"), KeyframeFactories.FLOAT)).insert(0F, 0F);
        ((KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "offset_space"), KeyframeFactories.FLOAT)).insert(0F, 1F);
        ((KeyframeChannel<Boolean>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "delay_position"), KeyframeFactories.BOOLEAN)).insert(0F, true);
        ((KeyframeChannel<Boolean>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "shadows"), KeyframeFactories.BOOLEAN)).insert(0F, true);
        ((KeyframeChannel<Boolean>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "later_use_copy_time"), KeyframeFactories.BOOLEAN)).insert(0F, true);

        ArraySettings atZero = keyed.settings(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        check(atZero.count() == 3 && atZero.fitType() == ArrayFitType.FIXED_COUNT, "the count is read from its keys, not the stored one");
        check(atZero.space() == ArraySpace.WORLD && atZero.delayPosition() && atZero.shadows(), "the space and the toggles are read from their keys");
        keyed.targetFilter.includeBodyParts.set(false);
        check(!keyed.copiesBodyParts(ModifierKeyframeContext.FILM_REPLAY, maps, 0F) && keyed.laterUsesCopyTime(ModifierKeyframeContext.FILM_REPLAY, maps, 0F), "the options the adapters read come from their keys");
        keyed.targetFilter.includeBodyParts.set(true);
        check(keyed.copiesBodyParts(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F) && !keyed.laterUsesCopyTime(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F), "without keys the stored options are used");

        /* The keyed text of the object: the replay at the tick, not the stored one */
        ((KeyframeChannel<String>) maps.getOrCreate(ModifierKeyframePaths.path(keyed.instanceId.get(), "object_replay"), KeyframeFactories.STRING)).insert(0F, "uid-b");
        keyed.objectReplay.set("uid-a");

        check("uid-b".equals(ModifierParamResolver.resolveString(ModifierKeyframeContext.FILM_REPLAY, maps, keyed.instanceId.get(), "object_replay", 0F, keyed.objectReplay.get())), "the object replay is read from its keys");
        check("uid-a".equals(ModifierParamResolver.resolveString(ModifierKeyframeContext.FORM_DEFAULTS, null, keyed.instanceId.get(), "object_replay", 0F, keyed.objectReplay.get())), "without keys the stored replay is used");

        /* The scope changes over the film with its keyed weights, like the Shake's */
        keyed.targetFilter.scope.set(ModifierScope.FORM.id);

        check(keyed.scope(ModifierKeyframeContext.FILM_REPLAY, maps, 5F) == ModifierScope.FORM, "no scope keys: the stored scope");

        ((KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.scopeFormPath(keyed.instanceId.get()), KeyframeFactories.FLOAT)).insert(0F, 0F);
        ((KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.scopeLimbPath(keyed.instanceId.get()), KeyframeFactories.FLOAT)).insert(0F, 1F);

        check(keyed.scope(ModifierKeyframeContext.FILM_REPLAY, maps, 5F) == ModifierScope.LIMB, "keyed scope weights switch the Array to the Limbs scope");
        check(new ArrayModifierType().supportsKeyedScopeWeights(), "the Array keys its scope like the Shake");

        /* Registered with the other types */
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        check(ModifierRegistry.INSTANCE.get(ArrayModifierType.ID) instanceof ArrayModifierType, "the Array is a built-in type");

        checkFollowing();

        System.out.println(failures == 0 ? "ArrayModifierCheck ok" : "ArrayModifierCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
