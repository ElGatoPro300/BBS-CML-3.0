import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.step.StepModifier;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPhases;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks (TM1) that a rule on the time of a modifier moves the tick it reads its own keys at, through the walks the renderers use,
 * and that two of them agree: the pose walk (a Transform Overlay on the transform of the form) and the stack walk of the visitors
 * (Color, Glint, Outline). The example is the one of the blueprint: each copy of a Trail plays a keyed track from its own age
 * (<code>var.tick - var.copy.time</code>), the original is left alone, and a Step before the overlay snaps the time the rule gave.
 */
public class RuleTimeCheck
{
    private static final int COPIES = 4;
    private static final double LAG = 10D;
    private static final float PRESENT = 40F;
    private static final float STEP = 8F;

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
                ModifierKeyframePaths.path(id, this.maps.getActiveBank(id), "translate_y"), KeyframeFactories.FLOAT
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
                this.form.modifierPlayback.setResultSide(TrailPhases.resultSide(this.ordered(), this.trail));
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
                TrailPhases.resultOnly(TrailPhases.resultSide(this.ordered(), this.trail))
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
                TrailPhases.sourceOnly(TrailPhases.resultSide(this.ordered(), this.trail))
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
                (modifier) -> modifier == this.overlay, (modifier, prefix, env) -> ticks.add(env.tick())
            );

            return ticks.isEmpty() ? Float.NaN : ticks.get(0);
        }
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

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("RuleTimeCheck ok");
    }
}
