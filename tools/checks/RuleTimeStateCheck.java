import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.forms.states.StatePlayer;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;

/**
 * Checks (TM4) a Transform Overlay with a rule on its time inside an animation state: the rule reads the keys of the state, the fade
 * in of the state scales the overlay, a Trail copy that holds the frame keeps its age while the state is applied again, and the
 * frame a state leaves armed is cleared when the last state ends. Nothing here needs the client.
 */
public class RuleTimeStateCheck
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

    /** A state with [Variables, Transform Overlay] and a track on translate_y whose value is the tick divided by 10. */
    private static class Setup
    {
        private final Form form = new LabelForm();
        private final AnimationState state = new AnimationState("state");
        private final OverlayTransformModifier overlay = new OverlayTransformModifier();
        private final VariablesModifier variables = new VariablesModifier();
        private final VariableRule rule = new VariableRule("time");

        private Setup(String condition, String expression, int fadeIn)
        {
            String id = this.overlay.instanceId.get();
            KeyframeChannel<Float> channel = (KeyframeChannel<Float>) this.state.modifierKeyframes.getOrCreate(
                ModifierKeyframePaths.path(id, this.state.modifierKeyframes.getActiveBank(id), "translate_y"), KeyframeFactories.FLOAT
            );

            for (int tick = 0; tick <= 120; tick++)
            {
                channel.insert((float) tick, tick / 10F);
            }

            this.rule.targetModifier.set(id);
            this.rule.targetParam.set("time");
            this.rule.mode.set(RuleMode.EXPRESSION.id);
            this.rule.condition.set(condition);
            this.rule.expression.set(expression);
            this.variables.rules.addRule(this.rule);
            this.state.contextModifiers.addModifier(this.variables);
            this.state.contextModifiers.addModifier(this.overlay);
            this.state.fadeIn.set(fadeIn);
            this.state.duration.set(100);
        }

        /** The player advanced to {@code tick}; applying it arms the frame of the form as the render does. */
        private StatePlayer player(int tick)
        {
            StatePlayer player = new StatePlayer(this.state);

            for (int i = 0; i < tick; i++)
            {
                player.update();
            }

            return player;
        }

        /** What the overlay adds to the form transform, read from the frame as {@code FormRenderer#applyModifiers} does. */
        private double transformY()
        {
            ModifierPlaybackFrame frame = this.form.modifierPlayback;
            Transform transform = new Transform();

            ModifierPosePlayback.applyToFormTransform(
                transform, this.form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers()
            );

            return transform.translate.y;
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "rule-time-state-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        /* The rule sets the time the overlay reads to tick 10 whatever the state tick is */
        Setup constant = new Setup("1", "10", 0);

        constant.player(5).assignValues(constant.form, 0F);
        check(constant.form.modifierPlayback.getContext() == ModifierKeyframeContext.ANIMATION_STATE, "the state arms the frame with its own context");
        check(near(constant.transformY(), 1D), "state: the rule moves the time the overlay reads to tick 10 (value 1)");

        constant.rule.enabled.set(false);
        constant.player(20).assignValues(constant.form, 0F);
        check(near(constant.transformY(), 2D), "state: without the rule the overlay reads the tick of the state (20)");

        /* The fade in of the state scales the overlay (blend 0.5 at tick 5 of 10) */
        Setup fading = new Setup("1", "10", 10);

        fading.player(5).assignValues(fading.form, 0F);
        check(near(fading.form.modifierPlayback.getBlend(), 0.5D), "state: the fade in is kept on the frame");
        check(near(fading.transformY(), 0.5D), "state: the fade in scales what the rule made the overlay read (1 * 0.5)");

        fading.player(20).assignValues(fading.form, 0F);
        check(near(fading.transformY(), 1D), "state: after the fade in the overlay is whole");

        /* A Trail copy holds its frame: the state applied again must not arm it back to the present */
        Setup copy = new Setup("var.tick - var.copy.time > 0", "var.tick - var.copy.time", 0);
        StatePlayer player = copy.player(30);
        ModifierPlaybackFrame frame = copy.form.modifierPlayback;
        InstanceContext age = InstanceContext.builder(null, 1, 3).timeOffset(7D).build();

        frame.set(ModifierKeyframeContext.ANIMATION_STATE, copy.state.modifierKeyframes, 23F, copy.state.contextModifiers);
        frame.setInstance(age);
        frame.hold(true);
        player.assignValues(copy.form, 0F);

        check(frame.getTick() == 23F && frame.getInstance() == age, "a held frame is not armed again by the state");
        check(near(copy.transformY(), 0.7D), "the held copy reads its track at its age (7)");

        frame.hold(false);
        player.assignValues(copy.form, 0F);
        check(frame.getTick() == 30F && frame.getInstance() == InstanceContext.ROOT, "once released the state arms the frame for the present");
        check(near(copy.transformY(), 3D), "the original of the state reads the tick of the state (30)");

        /* When the last state ends the form goes back to its own modifiers */
        Setup ending = new Setup("1", "10", 0);

        ending.state.duration.set(2);
        ending.form.playState(ending.state);
        ending.form.applyStates(0F);
        check(ending.form.modifierPlayback.getContext() == ModifierKeyframeContext.ANIMATION_STATE, "a playing state arms the frame");

        for (int i = 0; i < 3; i++)
        {
            ending.form.update(null);
        }

        check(ending.form.modifierPlayback.getContext() == ModifierKeyframeContext.FORM_DEFAULTS && !ending.form.modifierPlayback.isExplicit(),
            "the frame is cleared when the last state ends");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("RuleTimeStateCheck ok");
    }
}
