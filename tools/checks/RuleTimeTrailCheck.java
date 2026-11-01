import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseTracks;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailInstance;
import mchorse.bbs_mod.modifiers.trail.TrailLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPhases;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.io.File;
import java.util.List;

/**
 * Checks (TM3) what the age {@code var.tick - var.copy.time} is for the instances the Trail planner really produces, and that a
 * Pose Overlay after the Trail, driven by the rule <code>time = var.tick - var.copy.time</code>, plays its track at that age
 * through the pose walk of a model (the path that bakes the final pose and walks the modifiers after the Trail onto it): following
 * copies, Freeze stamps (the age grows each tick and a new stamp starts at 0), a warped axis, nested Trails and the original.
 */
public class RuleTimeTrailCheck
{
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

    /** The host of a planner run: the form existed since tick 0 and the freeze switch is fixed. */
    private static TrailHost host(String id, boolean freeze, TrailAxis axis)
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
            public TrailAxis axis()
            {
                return axis;
            }

            @Override
            public String generatorId()
            {
                return id;
            }
        };
    }

    private static TrailSettings settings(int copies, double delay, double freezeInterval)
    {
        return new TrailSettings(copies, delay, 0.1D, "linear", false, freezeInterval, 0, false, 0D);
    }

    /** A replay stack [Trail, Variables, Pose Overlay] and a track on the bone "head" whose value is the tick divided by 10. */
    private static class Setup
    {
        private final Form form = new LabelForm();
        private final ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final TrailModifier trail = new TrailModifier();
        private final OverlayPoseModifier overlay = new OverlayPoseModifier();
        private final VariablesModifier variables = new VariablesModifier();
        private VariableRule rule;

        private Setup()
        {
            String id = this.overlay.instanceId.get();
            KeyframeChannel channel = this.maps.getOrCreate(
                OverlayPoseTracks.pathOf(id, this.maps.getActiveBank(id), "limb/head"), OverlayPoseTracks.factoryOf("limb/head")
            );

            for (int tick = 0; tick <= 120; tick++)
            {
                PoseTransform value = new PoseTransform();

                value.translate.set(0F, tick / 10F, 0F);
                channel.insert((float) tick, value);
            }

            VariableRule rule = new VariableRule("age");

            this.rule = rule;

            rule.targetModifier.set(id);
            rule.targetParam.set("time");
            rule.mode.set(RuleMode.EXPRESSION.id);
            rule.condition.set("var.index > 0");
            rule.expression.set("var.tick - var.copy.time");
            this.variables.rules.addRule(rule);

            this.context.addModifier(this.trail);
            this.context.addModifier(this.variables);
            this.context.addModifier(this.overlay);
        }

        private List<Modifier> ordered()
        {
            return ModifierEvaluationOrder.merge(this.form.modifiers, this.context);
        }

        /** What the Pose Overlay adds to the head for an instance at {@code tick}: the pose walk the baked model uses for the modifiers after the Trail. */
        private double head(InstanceContext instance, double tick)
        {
            float shows = (float) instance.copyTime(tick);
            Pose pose = new Pose();

            pose.get("head");
            this.form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context);
            this.form.modifierPlayback.setInstance(instance);
            this.form.modifierPlayback.setPoseResultSide(TrailPhases.resultSide(this.ordered(), this.trail));
            ModifierPosePlayback.applyToPose(
                pose, this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context,
                TrailPhases.resultOnly(TrailPhases.resultSide(this.ordered(), this.trail))
            );

            return pose.get("head").translate.y;
        }

        /** The deltas a baked copy gets from the modifiers after the Trail (what {@code getResultPoseDeltas} hands the three adapters). */
        private double bakedHead(InstanceContext instance, double tick)
        {
            float shows = (float) instance.copyTime(tick);
            Pose pose = new Pose();

            pose.get("head");
            this.form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context);
            this.form.modifierPlayback.setInstance(instance);
            ModifierPosePlayback.applyToPose(
                pose, this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context,
                TrailPhases.resultOnly(TrailPhases.resultSide(this.ordered(), this.trail))
            );

            TrailLimbDeltas.Bone bone = TrailLimbDeltas.fromPose(pose).bones().get("head");

            return bone == null ? 0D : bone.translate(1);
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "rule-time-trail-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        Setup setup = new Setup();
        String id = setup.trail.instanceId.get();

        /* Following copies: the age is index * delay, the same every tick */
        for (double tick : new double[] {40D, 41D, 57D})
        {
            List<TrailInstance> follow = TrailPlanner.plan(settings(3, 5D, 0D), host(id, false, TrailAxis.IDENTITY), tick);

            for (TrailInstance instance : follow)
            {
                double age = instance.index() * 5D;

                check(near(instance.context().getTimeOffset(), age), "following, tick " + tick + ": the copy " + instance.index() + " has the age " + age);
                check(near(tick - instance.time(), age), "following, tick " + tick + ": the age is the present minus the time the copy shows");

                double expected = instance.index() == 0 ? tick / 10D : age / 10D;

                check(near(setup.head(instance.context(), tick), expected), "following, tick " + tick + ": the Pose Overlay of the copy " + instance.index() + " reads its track at " + (instance.index() == 0 ? tick : age));
            }
        }

        /* Freeze stamps: a stamp stays where it was left and its age grows with the tick; a new stamp starts at 0 */
        double[][] frozenAges = {{47D, 7D, 17D, 27D}, {48D, 8D, 18D, 28D}, {49D, 9D, 19D, 29D}, {50D, 0D, 10D, 20D}, {51D, 1D, 11D, 21D}};

        for (double[] row : frozenAges)
        {
            double tick = row[0];
            List<TrailInstance> frozen = TrailPlanner.plan(settings(3, 5D, 10D), host(id, true, TrailAxis.IDENTITY), tick);

            for (int k = 1; k <= 3; k++)
            {
                TrailInstance instance = frozen.get(k);

                check(instance.frozen(), "freeze, tick " + tick + ": the copy " + k + " is a stamp");
                check(near(instance.context().getTimeOffset(), row[k]), "freeze, tick " + tick + ": the stamp " + k + " has the age " + row[k] + " (" + instance.context().getTimeOffset() + ")");
                check(near(setup.head(instance.context(), tick), row[k] / 10D), "freeze, tick " + tick + ": the Pose Overlay of the stamp " + k + " reads its track at " + row[k]);
                check(near(setup.bakedHead(instance.context(), tick), row[k] / 10D), "freeze, tick " + tick + ": the deltas of the baked stamp " + k + " carry that value (" + setup.bakedHead(instance.context(), tick) + ")");
            }

            check(near(setup.head(frozen.get(0).context(), tick), tick / 10D), "freeze, tick " + tick + ": the original keeps the tick it shows");
        }

        /* A warped axis (twice the speed): the age is still the present minus the time the copy shows */
        List<TrailInstance> warped = TrailPlanner.plan(settings(3, 5D, 0D), host(id, false, TrailAxis.scaled(2D)), 40D);

        for (TrailInstance instance : warped)
        {
            check(near(instance.context().getTimeOffset(), 40D - instance.time()), "warped axis: the age of the copy " + instance.index() + " is the present minus its time");
        }

        check(near(warped.get(1).context().getTimeOffset(), 2.5D), "warped axis: five units of axis are 2.5 ticks at twice the speed");

        /* Nested Trails: the ages add up, and the rule reads the sum. var.index is the index of the innermost Trail, so the condition
         * of the guide for nested Trails is the age itself: the first copy of the outer Trail (1, 0) is an original for the inner one */
        setup.rule.condition.set("var.tick - var.copy.time > 0");

        TrailSettings outer = settings(2, 10D, 0D);
        TrailSettings inner = settings(2, 3D, 0D);
        List<TrailInstance> outers = TrailPlanner.plan(outer, host(id, false, TrailAxis.IDENTITY), 60D);

        for (TrailInstance a : outers)
        {
            List<TrailInstance> inners = TrailPlanner.plan(inner, host(id, false, TrailAxis.IDENTITY), 60D, a.context());

            for (TrailInstance b : inners)
            {
                double age = a.index() * 10D + b.index() * 3D;

                check(near(b.context().getTimeOffset(), age), "nested: the copy (" + a.index() + ", " + b.index() + ") has the age " + age);

                if (a.index() + b.index() > 0)
                {
                    check(near(setup.head(b.context(), 60D), age / 10D), "nested: the Pose Overlay of the copy (" + a.index() + ", " + b.index() + ") reads its track at " + age);
                }
            }
        }

        /* The case of the guide for copies that follow: keys from tick 16, the animation starts when the clock of the copy reaches 0 */
        Setup user = new Setup();
        TrailSettings following = settings(3, 4D, 0D);
        double now = 30D;

        user.rule.condition.set("var.index > 0");
        user.rule.expression.set("var.copy.time + 16");

        List<TrailInstance> copies = TrailPlanner.plan(following, host(id, false, TrailAxis.IDENTITY), now);

        for (TrailInstance instance : copies)
        {
            double expected = instance.index() == 0 ? now / 10D : (now - instance.index() * 4D + 16D) / 10D;

            check(near(user.head(instance.context(), now), expected), "follow, 16 + copy time: the instance " + instance.index() + " reads the track at " + expected * 10D);
        }

        /* The original is not left out by the condition: with no rule on it the overlay still plays the track at the present */
        check(user.head(copies.get(0).context(), now) != 0D, "follow: a condition on var.index > 0 leaves the original with the overlay at the present tick");

        /* To keep the overlay off the original a second rule switches it off for the index 0 */
        VariableRule off = new VariableRule("off");

        off.targetModifier.set(user.overlay.instanceId.get());
        off.targetParam.set("enabled");
        off.mode.set(RuleMode.EXPRESSION.id);
        off.condition.set("var.index == 0");
        off.expression.set("0");
        user.variables.rules.addRule(off);

        for (TrailInstance instance : copies)
        {
            double expected = instance.index() == 0 ? 0D : (now - instance.index() * 4D + 16D) / 10D;

            check(near(user.head(instance.context(), now), expected), "follow, original switched off: the instance " + instance.index() + " reads " + expected);
        }

        /* The same for Freeze stamps: keys from tick 16, 16 + age, and the original switched off by its own rule */
        user.rule.expression.set("16 + (var.tick - var.copy.time)");

        List<TrailInstance> stamps = TrailPlanner.plan(settings(3, 5D, 10D), host(id, true, TrailAxis.IDENTITY), 47D);

        for (TrailInstance instance : stamps)
        {
            double expected = instance.index() == 0 ? 0D : (16D + instance.context().getTimeOffset()) / 10D;

            check(near(user.head(instance.context(), 47D), expected), "freeze, 16 + age, original switched off: the instance " + instance.index() + " reads " + expected);
        }

        user.variables.rules.getAllTyped().get(1).enabled.set(false);
        check(user.head(stamps.get(0).context(), 47D) != 0D, "freeze: without the rule that switches it off the original plays the overlay at the present tick");

        /* The life of a copy (TM6): the age of a stamp, the time since the start for a copy that follows, 0 for the original */
        for (TrailInstance instance : copies)
        {
            double life = instance.index() == 0 ? 0D : now - instance.index() * 4D;

            check(near(instance.context().getLife(), life), "life, following: the instance " + instance.index() + " has the life " + life);
        }

        for (TrailInstance instance : TrailPlanner.plan(following, host(id, false, TrailAxis.IDENTITY), 6D))
        {
            double life = instance.index() == 0 ? 0D : Math.max(0D, 6D - instance.index() * 4D);

            check(near(instance.context().getLife(), life), "life, following, early: the copy " + instance.index() + " has not been alive before the start (" + life + ")");
        }

        for (TrailInstance instance : stamps)
        {
            check(near(instance.context().getLife(), instance.index() == 0 ? 0D : instance.context().getTimeOffset()), "life, freeze: the stamp " + instance.index() + " has its age as life");
        }

        /* One rule for both kinds of copy: 16 + var.copy.life, the original switched off by the second rule */
        user.rule.expression.set("16 + var.copy.life");
        user.variables.rules.getAllTyped().get(1).enabled.set(true);

        for (TrailInstance instance : stamps)
        {
            double expected = instance.index() == 0 ? 0D : (16D + instance.context().getTimeOffset()) / 10D;

            check(near(user.head(instance.context(), 47D), expected), "one rule, freeze: the instance " + instance.index() + " reads 16 + life");
        }

        for (TrailInstance instance : copies)
        {
            double expected = instance.index() == 0 ? 0D : (16D + now - instance.index() * 4D) / 10D;

            check(near(user.head(instance.context(), now), expected), "one rule, following: the instance " + instance.index() + " reads 16 + life");
        }

        Setup innermost = new Setup();
        TrailInstance outerCopy = outers.get(1);
        TrailInstance innerOriginal = TrailPlanner.plan(inner, host(id, false, TrailAxis.IDENTITY), 60D, outerCopy.context()).get(0);

        check(innerOriginal.context().getIndex() == 0 && near(innerOriginal.context().getTimeOffset(), 10D), "nested: var.index is the innermost index (0), the age already includes the outer copy (10)");
        check(near(innermost.head(innerOriginal.context(), 60D), 5D), "nested: a condition on var.index > 0 leaves the copy (1, 0) at the tick it was given (50 here)");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("RuleTimeTrailCheck ok");
    }
}
