import mchorse.bbs_mod.BBSSettings;

import java.util.LinkedHashMap;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.modifiers.trail.CopySource;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.cubic.animation.ActionConfigPatch;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsApplier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.step.StepModifier;
import mchorse.bbs_mod.modifiers.trail.CopyPhases;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Checks (TM1) that a rule on the time of a modifier moves the tick it reads its own keys at, through the walks the renderers use,
 * and that two of them agree: the pose walk (a Transform Overlay on the transform of the form) and the stack walk of the visitors
 * (Color, Glint, Outline). The example is the one of the blueprint: each copy of a Trail plays a keyed track from its own age
 * (<code>var.tick - var.copy.time</code>), the original is left alone, and a Step before the overlay snaps the time the rule gave.
 * The last part asks every walk for the time of one modifier: they have to agree (SC1), and none calls one that is off (SC3);
 * and how far the rules and the variables of a list go in a tree of body parts.
 */
public class RuleTimeCheck
{
    private static final int COPIES = 4;
    private static final double LAG = 10D;
    private static final float PRESENT = 40F;
    private static final float STEP = 8F;
    /** Where every walk is asked: a tick the Step does not fall on. */
    private static final float AT = 45F;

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

    /** A replay stack on a form, as a film replay holds it, with a track on the overlay: its value is the tick divided by 10, at keys every {@code every} ticks. */
    private static class Setup
    {
        private final Form form = new LabelForm();
        private final ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final TrailModifier trail = new TrailModifier();
        private final OverlayTransformModifier overlay = new OverlayTransformModifier();
        private final VariablesModifier variables = new VariablesModifier();
        private final StepModifier step = new StepModifier();
        private final VariableRule rule = new VariableRule("age");

        private Setup(boolean overlayAfterTrail, boolean stepBefore, float every)
        {
            String id = this.overlay.instanceId.get();
            KeyframeChannel<Float> channel = (KeyframeChannel<Float>) this.maps.getOrCreate(
                ModifierKeyframePaths.path(id, "translate_y"), KeyframeFactories.FLOAT
            );

            for (float tick = 0F; tick <= 60F; tick += every)
            {
                channel.insert(tick, tick / 10F);
            }

            /* The rule of the blueprint: the copies read the track at their age, the original keeps the tick it had */
            this.rule.targetModifier.set(id);
            this.rule.targetParam.set("time");
            this.rule.mode.set(RuleMode.EXPRESSION.id);
            this.rule.condition.set("var.index > 0");
            this.rule.expression.set("var.tick - var.copy.time");
            this.variables.rules.addRule(this.rule);

            this.step.step.set(STEP);

            if (stepBefore)
            {
                this.context.addModifier(this.step);
            }

            if (overlayAfterTrail)
            {
                this.context.addModifier(this.trail);
                this.context.addModifier(this.variables);
                this.context.addModifier(this.overlay);
            }
            else
            {
                this.context.addModifier(this.overlay);
                this.context.addModifier(this.variables);
                this.context.addModifier(this.trail);
            }
        }

        private List<Modifier> ordered()
        {
            return ModifierEvaluationOrder.merge(this.form.modifiers, this.context);
        }

        /** Arms the frame as the Trail does for the copy {@code index} (0 is the original) and returns the tick it shows. */
        private float arm(int index)
        {
            InstanceContext instance = index == 0
                ? InstanceContext.ROOT
                : InstanceContext.builder(null, index, COPIES).timeOffset(index * LAG).build();
            float shows = (float) (PRESENT - instance.getTimeOffset());

            this.form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context);
            this.form.modifierPlayback.setInstance(instance);

            if (index > 0)
            {
                this.form.modifierPlayback.setResultSide(CopyPhases.resultSide(this.ordered(), this.trail));
            }

            return shows;
        }

        /** The value the overlay adds to the group (it sits after the Trail), through the pose walk. */
        private double group(int index)
        {
            float shows = this.arm(index);
            Transform transform = new Transform();

            ModifierPosePlayback.applyToFormTransform(
                transform, this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context,
                CopyPhases.resultOnly(CopyPhases.resultSide(this.ordered(), this.trail))
            );

            return transform.translate.y;
        }

        /** The value the overlay adds inside the form (it sits before the Trail), through the pose walk. */
        private double source(int index)
        {
            float shows = this.arm(index);
            Transform transform = new Transform();

            ModifierPosePlayback.applyToFormTransform(
                transform, this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context,
                CopyPhases.sourceOnly(CopyPhases.resultSide(this.ordered(), this.trail))
            );

            return transform.translate.y;
        }

        /** The tick the stack walk of the visitors hands the overlay. */
        private float visited(int index)
        {
            float shows = this.arm(index);
            List<Float> ticks = new ArrayList<>();

            ModifierStackWalk.walk(
                this.form, ModifierKeyframeContext.FILM_REPLAY, this.maps, shows, this.context,
                (modifier) -> modifier == this.overlay, (modifier, place, env) -> ticks.add(env.tick())
            );

            return ticks.isEmpty() ? Float.NaN : ticks.get(0);
        }
    }

    /** A modifier that takes part in every walk over a stack and keeps the tick each one gave it. */
    private static class Probe extends OverlayTransformModifier implements IChannelModifier, IColorModifier
    {
        private final Map<String, Float> ticks = new TreeMap<>();

        @Override
        public void applyPose(PoseTarget target, ModifierEnv env)
        {
            this.ticks.put("pose", env.tick());
        }

        @Override
        public void contributeColor(ColorTarget target, ModifierEnv env)
        {
            this.ticks.put("tables", env.tick());
        }

        @Override
        public void overlayFormProperties(Form form, ModifierEnv env)
        {
            this.ticks.put("properties", env.tick());
        }

        @Override
        public double replayTrackDelta(String trackId, ModifierEnv env)
        {
            this.ticks.put("channels", env.tick());

            return 0D;
        }
    }

    private static VariableRule timeRule(Modifier target, String expression)
    {
        VariableRule rule = new VariableRule("time of " + target.instanceId.get());

        rule.targetModifier.set(target.instanceId.get());
        rule.targetParam.set("time");
        rule.mode.set(RuleMode.EXPRESSION.id);
        rule.expression.set(expression);

        return rule;
    }

    /**
     * Every walk gives a modifier the same time: the pose, the tables, the properties of the form, the channels of the entity and the
     * actions of the model, with a Step that covers all of them. A walk that works the time out by itself is left behind when the
     * recipe changes, which is what happened to the Action Overlay.
     *
     * @param given the tick a generator gave the modifiers for a copy, or {@code NaN}; the actions are read without it, as a copy
     *              replays the pose of the original
     */
    private static void checkEveryWalk(String name, boolean step, String rule, float given, float expected, float actionsExpected)
    {
        ModifierKeyframeContext keys = ModifierKeyframeContext.FILM_REPLAY;
        Form form = new LabelForm();
        ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        Probe probe = new Probe();
        OverlayActionsModifier actions = new OverlayActionsModifier();

        if (step)
        {
            StepModifier modifier = new StepModifier();

            modifier.step.set(STEP);
            modifier.groupMovement.set(true);
            modifier.groupPose.set(true);
            context.addModifier(modifier);
        }

        context.addModifier(probe);
        context.addModifier(actions);

        if (rule != null)
        {
            VariablesModifier variables = new VariablesModifier();

            variables.rules.addRule(timeRule(probe, rule));
            variables.rules.addRule(timeRule(actions, rule));
            context.addModifier(variables);
        }

        /* A key on every tick, whose speed is the tick */
        KeyframeChannel<ActionsOverlay> track = (KeyframeChannel<ActionsOverlay>) maps.getOrCreate(
            OverlayActionsTrack.pathOf(actions.instanceId.get()), KeyframeFactories.ACTIONS_OVERLAY
        );

        for (int tick = 0; tick <= 60; tick++)
        {
            ActionConfigPatch patch = new ActionConfigPatch();
            ActionsOverlay overlay = new ActionsOverlay();

            patch.speed = (float) tick;
            overlay.slots.put("walking", patch);
            track.insert((float) tick, overlay);
        }

        Map<Modifier, Float> ticks = Float.isNaN(given) ? null : new IdentityHashMap<>(Map.of(probe, given, actions, given));

        form.modifierPlayback.set(keys, maps, AT, context);
        form.modifierPlayback.setModifierTicks(ticks);

        ModifierPosePlayback.applyToFormTransform(new Transform(), form, keys, maps, AT, context);
        ModifierStackWalk.walk(
            form, keys, maps, AT, context, (modifier) -> modifier instanceof IColorModifier,
            (modifier, place, env) -> ((IColorModifier) modifier).contributeColor(null, env)
        );
        ModifierReplayOverlay.applyPropertyOverlays(form, keys, maps, AT, context);
        ModifierReplayOverlay.overlayNumericTrack("x", 0F, keys, maps, AT, form.modifiers, context, ticks, InstanceContext.ROOT);

        check(probe.ticks.size() == 4 && probe.ticks.values().stream().allMatch((tick) -> near(tick, expected)), name + ": every walk gives the tick " + expected + ", they gave " + probe.ticks);

        ActionsConfig config = OverlayActionsApplier.apply(new ActionsConfig(), form, context, keys, maps, AT, InstanceContext.ROOT);

        check(near(config.getConfig("walking").speed, actionsExpected), name + ": the Action Overlay reads the tick " + actionsExpected + ", it read " + config.getConfig("walking").speed);
    }

    /** What a Step of a parent form does to a body part, which it finds through the chain that leads to it. */
    private static void checkBodyPart()
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        StepModifier step = new StepModifier();
        ModifierTimeline timeline = ModifierTimeline.of(List.of(step), ModifierKeyframeContext.FILM_REPLAY, maps);
        TimeTarget modifier = TimeTarget.MODIFIER.from("bp/a/");
        TimeTarget arm = TimeTarget.procedural("", "arm").from("bp/a/");

        step.step.set(STEP);
        check(near(timeline.timeOf(modifier, AT), 40D) && near(timeline.timeOf(arm, AT), 40D), "a Step holds the body parts of its form");

        step.targetFilter.includeBodyParts.set(false);
        check(near(timeline.timeOf(modifier, AT), AT) && near(timeline.timeOf(arm, AT), AT), "and leaves them alone when it does not include them");
        check(near(timeline.timeOf(TimeTarget.MODIFIER, AT), 40D), "which does not free its own form");

        step.targetFilter.scope.set(ModifierScope.LIMB.id);
        step.targetFilter.targets.set(Set.of("limb/arm"));
        check(near(timeline.timeOf(arm, AT), AT), "a limb of the form is not the one with the same name in a body part");

        step.targetFilter.targets.set(Set.of("bp/a/limb/arm"));
        check(near(timeline.timeOf(arm, AT), 40D), "a limb of the body part is held when the Step chose it");
    }

    /** A modifier that keeps how strong it was in each walk over the form it was asked for. */
    private static class Mark extends ShakeModifier implements IColorModifier
    {
        private final Map<String, Float> strengths = new TreeMap<>();

        /** It is asked for the form it is in and for the parts of it: it has to be the same for all of them. */
        private void keep(String walk, ModifierEnv env)
        {
            this.strengths.merge(walk, this.strengthAt(env), (before, now) -> before.equals(now) ? now : Float.valueOf(Float.NaN));
        }

        @Override
        public void applyPose(PoseTarget target, ModifierEnv env)
        {
            this.keep("pose", env);
        }

        @Override
        public void contributeColor(ColorTarget target, ModifierEnv env)
        {
            this.keep("tables", env);
        }

        @Override
        public void overlayFormProperties(Form form, ModifierEnv env)
        {
            this.keep("properties", env);
        }
    }

    /** A form with an arm, which has a hand, and a leg, all armed as a film does. Each one has a modifier, and there is one in the film. */
    private static class Body
    {
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final ModifierStack film = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final Map<String, Form> forms = new LinkedHashMap<>();
        private final Map<String, Mark> marks = new LinkedHashMap<>();

        private Body()
        {
            this.add("root", null);
            this.add("arm", "root");
            this.add("hand", "arm");
            this.add("leg", "root");
        }

        private void add(String name, String parent)
        {
            Form form = new LabelForm();
            Mark mark = new Mark();

            form.modifiers.addModifier(mark);
            this.forms.put(name, form);
            this.marks.put(name, mark);

            if (parent != null)
            {
                BodyPart part = new BodyPart(name);

                part.setForm(form);
                this.forms.get(parent).parts.addBodyPart(part);
            }
        }

        private ModifierStack stack(String name)
        {
            return name.equals("film") ? this.film : this.forms.get(name).modifiers;
        }

        private VariablesModifier variables(String in)
        {
            VariablesModifier variables = new VariablesModifier();

            variables.name.set(in);
            this.stack(in).addModifier(variables);

            return variables;
        }

        private static void rule(VariablesModifier variables, Modifier target, String param, String expression)
        {
            VariableRule rule = timeRule(target, expression);

            rule.targetParam.set(param);
            variables.rules.addRule(rule);
        }

        private void arm()
        {
            this.forms.values().forEach((form) -> form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, AT, this.film));
        }

        /** The strengths of the modifiers in every walk over all the forms, in some order and back, so what one leaves ready is seen by the next. */
        private String strengths()
        {
            ModifierKeyframeContext keys = ModifierKeyframeContext.FILM_REPLAY;
            List<Form> order = new ArrayList<>(this.forms.values());

            order.addAll(new ArrayList<>(this.forms.values()).reversed());
            this.arm();
            this.marks.values().forEach((mark) -> mark.strengths.clear());

            StringBuilder out = new StringBuilder();

            for (Form form : order)
            {
                ModifierPosePlayback.applyToFormTransform(new Transform(), form, keys, this.maps, AT, this.film);
                ModifierStackWalk.walk(
                    form, keys, this.maps, AT, this.film, (modifier) -> modifier instanceof IColorModifier,
                    (modifier, place, env) -> ((IColorModifier) modifier).contributeColor(null, env)
                );
            }

            ModifierReplayOverlay.applyPropertyOverlays(this.forms.get("root"), keys, this.maps, AT, this.film);
            this.marks.forEach((name, mark) ->
            {
                check(mark.strengths.size() == 3 && mark.strengths.values().stream().distinct().count() == 1, "every walk of " + name + " gives the same: " + mark.strengths);
                out.append(name).append(' ').append(mark.strengths.get("pose")).append(' ');
            });

            return out.toString().trim();
        }
    }

    /** What a rule reaches: the form whose list it is in and its body parts, whichever of them is being worked out. */
    private static void checkReach()
    {
        for (String in : List.of("film", "root", "arm", "hand", "leg"))
        {
            Body body = new Body();
            VariablesModifier variables = body.variables(in);

            body.marks.values().forEach((mark) -> Body.rule(variables, mark, "envelope", "0.5"));

            String expected = switch (in)
            {
                case "arm" -> "root 1.0 arm 0.5 hand 0.5 leg 1.0";
                case "hand" -> "root 1.0 arm 1.0 hand 0.5 leg 1.0";
                case "leg" -> "root 1.0 arm 1.0 hand 1.0 leg 0.5";
                default -> "root 0.5 arm 0.5 hand 0.5 leg 0.5";
            };

            check(body.strengths().equals(expected), "the rules of " + in + " reach " + expected + ", they gave " + body.strengths());
        }

        /* The closest one has the last word */
        Body body = new Body();

        Body.rule(body.variables("arm"), body.marks.get("arm"), "envelope", "0.25");
        Body.rule(body.variables("root"), body.marks.get("arm"), "envelope", "0.5");
        Body.rule(body.variables("film"), body.marks.get("arm"), "envelope", "0.75");
        check(body.strengths().equals("root 1.0 arm 0.25 hand 1.0 leg 1.0"), "the rule of the arm is the last one: " + body.strengths());

        /* What is left ready after the properties is for the actor, which the channels of the entity read next */
        ModifierReplayOverlay.applyPropertyOverlays(body.forms.get("root"), ModifierKeyframeContext.FILM_REPLAY, body.maps, AT, body.film);
        check(body.maps.getEvaluationOverrides() == null, "the properties of the parts leave the rules of the actor");

        /* Values of a rule: the published ones of what is above, and not the ones of another part */
        Body names = new Body();
        VariablesModifier root = names.variables("root");
        VariablesModifier arm = names.variables("arm");
        VariablesModifier leg = names.variables("leg");
        DeclaredVariable shared = declare(root, "shared", 0.5F);
        MathModifier math = new MathModifier();

        declare(leg, "other", 0.25F);
        names.forms.get("arm").modifiers.addModifier(math);
        Body.rule(arm, names.marks.get("arm"), "envelope", "var.shared");
        Body.rule(arm, names.marks.get("hand"), "envelope", "var.root.shared / 2");
        Body.rule(root, names.marks.get("leg"), "envelope", "var.shared");
        check(names.strengths().equals("root 1.0 arm 0.5 hand 0.25 leg 0.5"), "a published variable goes down: " + names.strengths());
        check(arm.validateFormula("var.other", every(names)) != null && arm.validateFormula("var.shared", every(names)) == null, "and not to another part");
        check(root.validateFormula("var.other", every(names)) != null, "nor up");
        check(math.runtime().formula("var.shared").getError() == null && math.validate("var.other", every(names)) != null, "a formula of the part sees the same ones");

        /* The same names with other values, as after an undo */
        VariablesModifier again = new VariablesModifier();

        again.fromData(root.toData());
        again.variables.getAllTyped().get(0).value.set(1F);
        names.forms.get("root").modifiers.removeModifier(root);
        names.forms.get("root").modifiers.addModifier(again);
        check(shared.uid.get().equals(again.variables.getAllTyped().get(0).uid.get()) && names.strengths().equals("root 1.0 arm 1.0 hand 0.5 leg 1.0"), "the value is the one there is now: " + names.strengths());

        /* A Trail of the part that a rule of the part switches on */
        Body copies = new Body();
        TrailModifier trail = new TrailModifier();

        trail.enabled.set(false);
        copies.forms.get("arm").modifiers.addModifier(trail);
        check(CopySource.of(copies.forms.get("root"), copies.film, ModifierKeyframeContext.FILM_REPLAY, copies.maps, AT).isEmpty(), "a Trail that is off has no copies");
        Body.rule(copies.variables("arm"), trail, "enabled", "1");
        check(CopySource.of(copies.forms.get("root"), copies.film, ModifierKeyframeContext.FILM_REPLAY, copies.maps, AT).size() == 1, "a rule of its part switches it on");
    }

    private static List<Modifier> every(Body body)
    {
        List<Modifier> all = new ArrayList<>();

        body.forms.values().forEach((form) -> all.addAll(form.modifiers.getAllTyped()));

        return all;
    }

    private static DeclaredVariable declare(VariablesModifier owner, String name, float value)
    {
        DeclaredVariable variable = new DeclaredVariable();

        variable.name.set(name);
        variable.value.set(value);
        variable.published.set(true);
        owner.variables.addVariable(variable);

        return variable;
    }

    /** A modifier that is off is not called by any walk, whatever switches it off. */
    private static void checkSwitch()
    {
        ModifierKeyframeContext keys = ModifierKeyframeContext.FILM_REPLAY;

        for (String how : List.of("on", "eye", "stored", "keyed", "rule"))
        {
            Form form = new LabelForm();
            ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
            ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
            Probe probe = new Probe();

            context.addModifier(probe);

            switch (how)
            {
                case "eye" -> probe.muted.set(true);
                case "stored" -> probe.enabled.set(false);
                case "keyed" -> ((KeyframeChannel<Boolean>) maps.getOrCreate(ModifierKeyframePaths.path(probe.instanceId.get(), "enabled"), KeyframeFactories.BOOLEAN)).insert(0F, false);
                case "rule" ->
                {
                    VariablesModifier variables = new VariablesModifier();
                    VariableRule rule = timeRule(probe, "0");

                    rule.targetParam.set("enabled");
                    variables.rules.addRule(rule);
                    context.addModifier(variables);
                }
                default ->
                {}
            }

            form.modifierPlayback.set(keys, maps, AT, context);
            ModifierPosePlayback.applyToFormTransform(new Transform(), form, keys, maps, AT, context);
            ModifierStackWalk.walk(
                form, keys, maps, AT, context, (modifier) -> modifier instanceof IColorModifier,
                (modifier, place, env) -> ((IColorModifier) modifier).contributeColor(null, env)
            );
            ModifierReplayOverlay.applyPropertyOverlays(form, keys, maps, AT, context);
            ModifierReplayOverlay.overlayNumericTrack("x", 0F, keys, maps, AT, form.modifiers, context, null, InstanceContext.ROOT);

            check(probe.ticks.size() == (how.equals("on") ? 4 : 0), "switched by " + how + ": the walks that called it are " + probe.ticks.keySet());
        }
    }

    /** A keyed track on a modifier. */
    private static KeyframeChannel<Float> track(ModifierKeyframeMaps maps, Modifier modifier, String param)
    {
        return (KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.path(modifier.instanceId.get(), param), KeyframeFactories.FLOAT);
    }

    /** A rule on the time of a Step moves where the Step reads its own keys, not the time it steps. */
    private static void checkStepOwnTime()
    {
        ModifierKeyframeContext keys = ModifierKeyframeContext.FILM_REPLAY;
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        StepModifier step = new StepModifier();
        VariablesModifier variables = new VariablesModifier();
        List<Modifier> order = List.of(step, variables);
        KeyframeChannel<Float> size = track(maps, step, "step");

        size.insert(0F, 7F);
        size.insert(30F, 16F);

        ModifierRuleHost.prepare(maps, keys, AT, order);
        check(near(ModifierTimeline.of(order, keys, maps).timeOf(TimeTarget.MODIFIER, AT), 32D), "a keyed Step reads its keys at the time that reaches it (16: 45 gives 32)");

        variables.rules.addRule(timeRule(step, "0"));
        ModifierRuleHost.prepare(maps, keys, AT, order);
        check(near(ModifierTimeline.of(order, keys, maps).timeOf(TimeTarget.MODIFIER, AT), 42D), "a rule on its time moves its own keys only (7: 45 gives 42)");
    }

    /** A generator reads its keys at the time of the Steps above it: the count of an Array goes past one between two steps. */
    private static void checkGeneratorTime()
    {
        ModifierKeyframeContext keys = ModifierKeyframeContext.FILM_REPLAY;
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ArrayModifier array = new ArrayModifier();
        StepModifier step = new StepModifier();
        KeyframeChannel<Float> count = track(maps, array, "count");

        step.step.set(STEP);
        count.insert(0F, 1F);
        count.insert(41F, 1F);
        count.insert(44F, 5F);

        check(array.drawsCopies(List.of(array, step), keys, maps, AT), "an Array above a Step reads the real time");
        check(!array.drawsCopies(List.of(step, array), keys, maps, AT), "an Array below a Step holds between two steps");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "rule-time-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        /* After the Trail: each copy reads the track at its age, the original at the tick it shows */
        Setup after = new Setup(true, false, 10F);

        for (int i = 1; i < COPIES; i++)
        {
            double age = i * LAG;

            check(near(after.group(i), age / 10D), "after the Trail: the copy " + i + " reads the track at its age " + age);
            check(near(after.visited(i), age), "after the Trail: the stack walk hands the copy " + i + " the same tick (" + after.visited(i) + ")");
            check(near(after.source(i), 0D), "after the Trail: nothing inside the form of the copy " + i);
        }

        check(near(after.group(0), PRESENT / 10D), "after the Trail: the original keeps the tick it shows");
        check(near(after.visited(0), PRESENT), "after the Trail: the stack walk hands the original its own tick");

        /* The same rule disabled changes nothing: every copy reads the tick it was given (here, with no Trail timing armed, the one it shows) */
        Setup off = new Setup(true, false, 10F);

        off.rule.enabled.set(false);

        for (int i = 0; i < COPIES; i++)
        {
            double shows = PRESENT - i * LAG;

            check(near(off.group(i), shows / 10D) && near(off.visited(i), shows), "without the rule the copy " + i + " reads the tick it was given (" + shows + ")");
        }

        /* Before the Trail the overlay is part of what is copied: the rule moves its time inside the form */
        Setup before = new Setup(false, false, 10F);

        for (int i = 1; i < COPIES; i++)
        {
            check(near(before.source(i), i * LAG / 10D), "before the Trail: the copy " + i + " carries the track read at its age");
            check(near(before.group(i), 0D), "before the Trail: nothing is added to the group of the copy " + i);
        }

        /* A shift and a loop, written the way the guide shows them */
        Setup shifted = new Setup(true, false, 10F);

        shifted.rule.expression.set("20 + (var.tick - var.copy.time)");
        check(near(shifted.group(1), 3D) && near(shifted.group(2), 4D), "start at tick 20: the copy 1 reads 30, the copy 2 reads 40");

        Setup loop = new Setup(true, false, 10F);

        loop.rule.expression.set("mod(var.tick - var.copy.time, 25)");
        check(near(loop.group(3), 0.5D), "loop every 25 ticks: the copy 3 (age 30) reads 5");

        /* The add operation shifts the tick the walk chose (the default is the tick the copy shows) */
        Setup add = new Setup(true, false, 10F);

        add.rule.op.set("add");
        add.rule.expression.set("-10");
        check(near(add.group(1), (PRESENT - LAG - 10D) / 10D), "add shifts the tick the copy shows (30 - 10)");

        /* Order against the Step (D-T3): the rule gives the time, then the Step snaps it, so the overlay reads the stepped age */
        Setup stepped = new Setup(true, true, STEP);

        for (int i = 1; i < COPIES; i++)
        {
            double snapped = Math.floor(i * LAG / STEP) * STEP;

            check(near(stepped.group(i), snapped / 10D), "a Step before the overlay snaps the time the rule gave: the copy " + i + " reads " + snapped);
        }

        checkEveryWalk("plain", false, null, Float.NaN, 45F, 45F);
        checkEveryWalk("a rule on the time", false, "10", Float.NaN, 10F, 10F);
        checkEveryWalk("a Step before", true, null, Float.NaN, 40F, 40F);
        checkEveryWalk("a Step over what the rule gave", true, "21", Float.NaN, 16F, 16F);
        checkEveryWalk("a copy of a Trail", false, null, 30F, 30F, 45F);
        checkEveryWalk("a copy of a Trail, with a Step before", true, null, 30F, 24F, 40F);
        checkStepOwnTime();
        checkGeneratorTime();
        checkSwitch();
        checkBodyPart();
        checkReach();

        /* The same with what a frame of the client keeps */
        ModifierFrameClock.advance();
        checkReach();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("RuleTimeCheck ok");
    }
}
