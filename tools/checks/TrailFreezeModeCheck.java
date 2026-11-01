import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailFreezeMode;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailInstance;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailNesting;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.List;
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

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("TrailFreezeModeCheck ok");
    }
}
