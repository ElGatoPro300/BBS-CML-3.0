import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.trail.IStateBlend;
import mchorse.bbs_mod.modifiers.trail.TimedHistory;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailFreezeMode;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailInstance;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailNesting;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.trail.TrailTiming;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Checks (FP0) the freeze mode of the Trail in the domain: the setting and the instance variable, the flag the planner puts on a frozen
 * copy that keeps only its position, a rule that sets the mode per copy, and the nesting. Nothing reads the flag yet but the check.
 */
public class TrailFreezeModeCheck
{
    private static final double NOW = 47D;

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
        return Math.abs(a - b) < 1.0E-4D;
    }

    private static TrailHost host(String id, boolean freeze, BiFunction<InstanceContext, Double, ModifierOverrides> overrides)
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
                return freeze;
            }

            @Override
            public String generatorId()
            {
                return id;
            }

            @Override
            public ModifierOverrides overrides(InstanceContext base, double tick)
            {
                return overrides == null ? null : overrides.apply(base, tick);
            }
        };
    }

    private static TrailSettings settings(int copies, double freezeInterval, int mode)
    {
        return new TrailSettings(copies, 5D, 0.1D, "linear", false, freezeInterval, 0, false, 0D).withFreezeMode(mode);
    }

    public static void main(String[] args)
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        String id = "trail-a";

        /* Following copies ignore the mode: one clock */
        for (TrailInstance instance : TrailPlanner.plan(settings(3, 0D, 1), host(id, false, null), NOW))
        {
            check(!instance.livePose() && near(instance.poseTime(NOW), instance.time()), "following copy " + instance.index() + ": the pose is read at the time of the copy");
        }

        /* Full keeps the photograph; Position only reads the pose at the present and the place at the stamp */
        for (TrailInstance instance : TrailPlanner.plan(settings(3, 10D, 0), host(id, true, null), NOW))
        {
            check(!instance.livePose() && near(instance.poseTime(NOW), instance.time()), "freeze, Full: the stamp " + instance.index() + " reads its pose at its own instant");
        }

        List<TrailInstance> stamps = TrailPlanner.plan(settings(3, 10D, 1), host(id, true, null), NOW);

        check(!stamps.get(0).livePose() && near(stamps.get(0).poseTime(NOW), NOW), "freeze, Position only: the original is the present");

        for (int k = 1; k <= 3; k++)
        {
            TrailInstance stamp = stamps.get(k);

            check(stamp.frozen() && stamp.livePose(), "freeze, Position only: the stamp " + k + " keeps only its position");
            check(near(stamp.poseTime(NOW), NOW), "freeze, Position only: the pose of the stamp " + k + " is read at the present");
            check(near(stamp.time(), NOW - stamp.context().getTimeOffset()) && stamp.time() < NOW, "freeze, Position only: the place of the stamp " + k + " is still its snapshot (" + stamp.time() + ")");
        }

        /* A rule sets the mode per copy: the odd ones keep only their position */
        TrailHost odd = host(id, true, (base, tick) ->
        {
            ModifierOverrides overrides = new ModifierOverrides();

            if (base.getIndex() % 2 == 1)
            {
                overrides.add(id, TrailVariables.FREEZE_MODE.id(), OverrideOp.SET, 1D);
            }

            return overrides;
        });
        List<TrailInstance> mixed = TrailPlanner.plan(settings(3, 10D, 0), odd, NOW);

        check(mixed.get(1).livePose() && !mixed.get(2).livePose() && mixed.get(3).livePose(), "a rule on freeze_mode sets the mode per copy");

        /* Nesting: a level that keeps only its position makes the composition read the present */
        TrailNesting.Level live = new TrailNesting.Level(settings(2, 10D, 1), host(id, true, null));
        TrailNesting.Level plain = new TrailNesting.Level(settings(2, 4D, 0), host(id, false, null));

        boolean anyLive = false;
        boolean anyPlainLive = false;

        for (TrailInstance instance : TrailNesting.plan(List.of(live, plain), NOW))
        {
            anyLive |= instance.livePose();
        }

        for (TrailInstance instance : TrailNesting.plan(List.of(new TrailNesting.Level(settings(2, 10D, 0), host(id, true, null)), plain), NOW))
        {
            anyPlainLive |= instance.livePose();
        }

        check(anyLive, "nested: an outer level that keeps only its position gives live copies");
        check(!anyPlainLive, "nested: no level in Position only, no live copies");

        /* The settings: the legacy shapes mean Full and the with-methods keep the mode */
        check(new TrailSettings(3, 2D, 0.1D, "linear", false, 10D, 0, false, 4D).freezeMode() == 0, "the old shapes of the settings mean Full");
        TrailSettings position = settings(3, 10D, 1);

        check(position.withTimeSpacing().freezeMode() == 1 && position.withMaster(0.5D).freezeMode() == 1
            && position.withThreshold(position.threshold()).freezeMode() == 1 && position.withOpacityCurve(Interpolations.LINEAR).freezeMode() == 1
            && position.withTransition(2D, Interpolations.LINEAR, Interpolations.LINEAR).freezeMode() == 1, "the copies of the settings keep the mode");

        /* The modifier: stored value, settings, instance variable, catalog */
        TrailModifier trail = new TrailModifier();

        check(trail.freezeMode.get() == 0 && trail.settings(null, null, 0F).freezeMode() == 0, "a new Trail freezes everything");

        trail.freezeMode.set(1);
        check(trail.settings(null, null, 0F).freezeMode() == 1, "the settings carry the stored mode");

        InstanceContext.Builder builder = InstanceContext.builder(null, 1, 3);

        trail.configureInstance(builder);
        check(near(builder.build().get(TrailVariables.FREEZE_MODE.id(), -1D), 1D), "the instance carries the mode of the Trail");

        ExposedVariable variable = ExposedVariableRegistry.INSTANCE.find(ModifierRegistry.INSTANCE.get(Link.create("bbs:trail")), "freeze_mode");

        check(variable != null && variable.isWritable() && variable.enumOptions().equals(TrailFreezeMode.OPTIONS), "freeze_mode is a writable enum of the catalog");
        check(TrailFreezeMode.fromIndex(1) == TrailFreezeMode.POSITION && TrailFreezeMode.fromIndex(9) == TrailFreezeMode.POSITION && TrailFreezeMode.fromIndex(-3) == TrailFreezeMode.FULL, "the index of the mode is clamped");

        /* FP1: a time just after the newest sample reads that sample (the present of a frame that has not recorded yet) */
        TimedHistory<Double> history = new TimedHistory<>(10D, 4D, 100);

        check(history.sampleOrLatest(1D, (x, y, t) -> x + (y - x) * t, 4D) == null, "no samples: nothing to read");

        history.record(0D, 0D);
        history.record(1D, 10D);
        history.record(2D, 20D);

        IStateBlend<Double> blend = (x, y, t) -> x + (y - x) * t;

        check(near(history.sampleOrLatest(1.5D, blend, 4D), 15D), "inside the range it interpolates as before");
        check(history.sample(2.5D, blend) == null, "after the newest sample the plain lookup finds nothing");
        check(near(history.sampleOrLatest(2.5D, blend, 4D), 20D), "after the newest sample, within the tolerance, it gives the newest");
        check(history.sampleOrLatest(9D, blend, 4D) == null, "beyond the tolerance it finds nothing");
        check(history.sampleOrLatest(-1D, blend, 4D) == null, "before the oldest sample it finds nothing");

        /* FP1: the modifiers before the Trail are not delayed in a copy that keeps only its position */
        VariablesModifier before = new VariablesModifier();
        VariablesModifier after = new VariablesModifier();
        TrailModifier trailModifier = new TrailModifier();
        List<Modifier> ordered = List.of(before, trailModifier, after);
        List<TrailModifier> trails = List.of(trailModifier);
        TrailInstance stamp = TrailPlanner.plan(settings(2, 10D, 0), host(id, true, null), NOW).get(1);
        TrailInstance liveStamp = TrailPlanner.plan(settings(2, 10D, 1), host(id, true, null), NOW).get(1);
        Map<Modifier, Float> photo = TrailTiming.modifierTicks(ordered, trails, stamp, NOW);
        Map<Modifier, Float> presentTicks = TrailTiming.modifierTicks(ordered, trails, liveStamp, NOW);

        check(!photo.containsKey(before) && near(photo.get(after), NOW), "a photograph: what is before the Trail follows the copy, what is after reads the present");
        check(near(presentTicks.get(before), NOW) && near(presentTicks.get(after), NOW), "keeping only the position: both sides read the present");

        trailModifier.laterUseCopyTime.set(true);

        Map<Modifier, Float> later = TrailTiming.modifierTicks(ordered, trails, liveStamp, NOW);

        check(near(later.get(before), NOW) && !later.containsKey(after), "the toggle of the copy time still leaves what is after the Trail on the time of the copy (the frame's own)");

        /* The anchors: the index 2 of the old "follow all" is now "follow rotation" with the same behaviour; follow all stays in the world and is live */
        check(TrailAnchor.fromIndex(2) == TrailAnchor.FOLLOW_ROTATION && TrailAnchor.fromIndex(3) == TrailAnchor.FOLLOW_ALL, "the old index of follow all is follow rotation");
        check(!TrailAnchor.WORLD.followsPosition() && TrailAnchor.FOLLOW_POSITION.followsPosition() && TrailAnchor.FOLLOW_ROTATION.followsPosition() && !TrailAnchor.FOLLOW_ALL.followsPosition(), "position is followed by follow position and follow rotation; follow all stays in the world");
        check(!TrailAnchor.FOLLOW_POSITION.followsRotation() && TrailAnchor.FOLLOW_ROTATION.followsRotation() && !TrailAnchor.FOLLOW_ALL.followsRotation(), "only follow rotation turns with the entity");
        check(TrailAnchor.FOLLOW_ALL.isLive() && !TrailAnchor.FOLLOW_ROTATION.isLive() && !TrailAnchor.WORLD.isLive(), "only follow all shows the form live");
        check(TrailAnchor.OPTIONS.size() == 4 && new TrailModifier().anchor.get() == 0, "four options, World by default");

        /* A stamp with follow all reads its pose at the present even in the mode Everything; the others do not */
        for (int anchorIndex = 0; anchorIndex < 4; anchorIndex++)
        {
            TrailSettings withAnchor = new TrailSettings(3, 5D, 0.1D, "linear", false, 10D, anchorIndex, false, 0D);
            TrailInstance anchoredStamp = TrailPlanner.plan(withAnchor, host(id, true, null), NOW).get(1);

            check(anchoredStamp.livePose() == (anchorIndex == 3), "anchor " + anchorIndex + ": the stamp " + (anchorIndex == 3 ? "is" : "is not") + " live in the mode Everything");
        }

        /* Follow all runs the pose at the lag of a copy that follows the form (index * delay); Position only runs it at the present */
        TrailSettings followAll = new TrailSettings(3, 5D, 0.1D, "linear", false, 10D, 3, false, 0D);
        List<TrailInstance> followStamps = TrailPlanner.plan(followAll, host(id, true, null), NOW);

        for (int k = 1; k <= 3; k++)
        {
            TrailInstance lagStamp = followStamps.get(k);

            double age = (NOW % 10D) + (k - 1) * 10D;

            check(lagStamp.livePose() && near(lagStamp.poseLag(), age * 0.5D) && near(lagStamp.poseTime(NOW), NOW - age * 0.5D), "follow all: the stamp " + k + " runs the form " + age * 0.5D + " ticks behind (its age times delay over interval)");
            check(near(lagStamp.time(), NOW - lagStamp.context().getTimeOffset()) && lagStamp.time() < NOW, "follow all: the place of the stamp " + k + " is its snapshot");
        }

        check(near(stamps.get(1).poseLag(), 0D), "Position only: no lag");
        check(!followStamps.get(0).livePose() && near(followStamps.get(0).poseLag(), 0D), "follow all: the original is the present");

        /* The modifiers before the Trail run at that lag in a live copy, not at the age of the stamp */
        TrailInstance lagged = followStamps.get(2);
        VariablesModifier laggedBefore = new VariablesModifier();
        TrailModifier laggedTrail = new TrailModifier();
        Map<Modifier, Float> laggedTicks = TrailTiming.modifierTicks(List.of(laggedBefore, laggedTrail), List.of(laggedTrail), lagged, NOW);

        check(near(laggedTicks.get(laggedBefore), NOW - lagged.poseLag()), "follow all: what is before the Trail runs at the lag of the copy (" + laggedTicks.get(laggedBefore) + ")");

        /* The lag of a stamp does not jump when a new one is left behind and its index goes up: the same stamp, a moment before and after */
        TrailInstance beforeLeaving = TrailPlanner.plan(followAll, host(id, true, null), 49.99D).get(1);
        TrailInstance afterLeaving = TrailPlanner.plan(followAll, host(id, true, null), 50.01D).get(2);

        check(near(beforeLeaving.time(), 40D) && near(afterLeaving.time(), 40D), "follow all: both are the stamp left at tick 40");
        check(Math.abs(beforeLeaving.poseLag() - afterLeaving.poseLag()) < 0.05D, "follow all: the lag of a stamp is continuous when its index changes (" + beforeLeaving.poseLag() + " -> " + afterLeaving.poseLag() + ")");
        check(near(TrailPlanner.plan(followAll, host(id, true, null), 50D).get(1).poseLag(), 0D), "follow all: the newest stamp is born at the present"); 

        TrailModifier anchored = new TrailModifier();

        anchored.anchor.set(3);
        check(anchored.anchor.get() == 3, "the stored anchor reaches follow all");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("TrailFreezeModeCheck ok");
    }
}
