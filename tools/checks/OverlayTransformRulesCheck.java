import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPhases;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.List;
import java.util.Set;

/**
 * Checks that a rule of a Variables modifier gives an Overlay Transform a different value for each copy of a Trail, through
 * the same walk the renderers use: the instance of the copy armed on the frame of the form, the rules evaluated for it, and
 * the split of the stack by the Trail. The example is the one of the blueprint: the copies rise as they age.
 */
public class OverlayTransformRulesCheck
{
    private static final int COPIES = 4;
    private static final double LAG = 2D;
    private static final float PRESENT = 20F;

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

    /** A replay stack [first, second, third] on a form, as a film replay holds it. */
    private static class Setup
    {
        private final Form form = new LabelForm();
        private final ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final TrailModifier trail = new TrailModifier();
        private final OverlayTransformModifier overlay = new OverlayTransformModifier();
        private final VariablesModifier variables = new VariablesModifier();

        private Setup(boolean overlayAfterTrail)
        {
            /* The rule: the rise of the copy is its position over the copies, 0 for the original and 1 for the oldest */
            VariableRule rise = new VariableRule("rise");

            rise.targetModifier.set(this.overlay.instanceId.get());
            rise.targetParam.set("translate_y");
            rise.mode.set(RuleMode.CURVE.id);
            rise.fromValue.set(0F);
            rise.toValue.set(1F);
            this.variables.rules.addRule(rise);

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

        /** Arms the frame of the form as the Trail does for the copy {@code index} (0 is the original), and returns the tick it shows. */
        private float arm(int index)
        {
            InstanceContext instance = index == 0
                ? InstanceContext.ROOT
                : InstanceContext.builder(null, index, COPIES).timeOffset(index * LAG).build();
            float shows = (float) (PRESENT - instance.getTimeOffset());

            this.form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, new ModifierKeyframeMaps("modifier_keyframes"), shows, this.context);
            this.form.modifierPlayback.setInstance(instance);

            if (index > 0)
            {
                this.form.modifierPlayback.setResultSide(TrailPhases.resultSide(this.ordered(), this.trail));
            }

            return shows;
        }

        /** The transform of the group (what the modifiers after the Trail add, in the frame of the group). */
        private Transform group(int index)
        {
            float shows = this.arm(index);
            Transform transform = new Transform();

            ModifierPosePlayback.applyToFormTransform(
                transform, this.form, ModifierKeyframeContext.FILM_REPLAY, this.form.modifierPlayback.getMaps(), shows, this.context,
                TrailPhases.resultOnly(TrailPhases.resultSide(this.ordered(), this.trail))
            );

            return transform;
        }

        /** The transform of the form itself (what the modifiers before the Trail add, inside the copy). */
        private Transform source(int index)
        {
            float shows = this.arm(index);
            Transform transform = new Transform();

            ModifierPosePlayback.applyToFormTransform(
                transform, this.form, ModifierKeyframeContext.FILM_REPLAY, this.form.modifierPlayback.getMaps(), shows, this.context,
                TrailPhases.sourceOnly(TrailPhases.resultSide(this.ordered(), this.trail))
            );

            return transform;
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "overlay-rules-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        /* After the Trail: the copies rise by their place; the original keeps its own (t = 0) */
        Setup after = new Setup(true);

        for (int i = 1; i < COPIES; i++)
        {
            double expected = (double) i / (COPIES - 1);

            check(near(after.group(i).translate.y, expected), "after the Trail: the copy " + i + " of " + COPIES + " rises " + expected + " in the group");
            check(near(after.source(i).translate.y, 0D), "after the Trail: the copy " + i + " has nothing inside the form (it acts on the group)");
        }

        check(near(after.group(0).translate.y, 0D), "after the Trail: the original has no rise (t = 0)");
        check(near(after.source(0).translate.y, 0D), "after the Trail: the original, without a generator above, has the value of t = 0");

        /* Before the Trail: the overlay is part of what is copied, and the rule reads the same instance */
        Setup before = new Setup(false);

        for (int i = 1; i < COPIES; i++)
        {
            double expected = (double) i / (COPIES - 1);

            check(near(before.source(i).translate.y, expected), "before the Trail: the copy " + i + " carries its own rise " + expected + " inside the form");
            check(near(before.group(i).translate.y, 0D), "before the Trail: nothing is added to the group of the copy " + i);
        }

        /* The rule changes only what it targets: the other values keep the stored one, and the stored value is the one a rule replaces */
        Setup stored = new Setup(true);

        stored.overlay.channel("translate_x").set(3F);
        stored.overlay.channel("translate_y").set(7F);
        check(near(stored.group(2).translate.x, 3D), "a rule leaves the other values as they are");
        check(near(stored.group(2).translate.y, 2D / (COPIES - 1)), "a rule that sets a value replaces the stored one");

        /* The same rule on the envelope fades the whole overlay without touching its values */
        Setup fade = new Setup(true);
        VariableRule half = new VariableRule("half");

        fade.overlay.channel("translate_y").set(4F);
        fade.overlay.channel("translate_x").set(2F);
        fade.variables.rules.getAllTyped().get(0).enabled.set(false);
        half.targetModifier.set(fade.overlay.instanceId.get());
        half.targetParam.set("envelope");
        half.mode.set(RuleMode.CURVE.id);
        half.fromValue.set(1F);
        half.toValue.set(0F);
        fade.variables.rules.addRule(half);

        check(near(fade.group(1).translate.x, 2D * (1D - 1D / (COPIES - 1))), "a rule on the envelope fades the copy by its place");
        check(near(fade.group(COPIES - 1).translate.x, 0D), "the oldest copy is faded out");
        check(near(fade.group(0).translate.x, 2D), "the original keeps the full overlay");

        /* A rule that switches the overlay off for the original only */
        Setup copiesOnly = new Setup(true);
        VariableRule off = new VariableRule("off");

        copiesOnly.overlay.channel("translate_z").set(1F);
        copiesOnly.variables.rules.getAllTyped().get(0).enabled.set(false);
        off.targetModifier.set(copiesOnly.overlay.instanceId.get());
        off.targetParam.set("enabled");
        off.mode.set(RuleMode.RANGE.id);
        off.from.set(1);
        off.to.set(COPIES);
        off.value.set(0F);
        copiesOnly.variables.rules.addRule(off);

        check(near(copiesOnly.group(0).translate.z, 1D), "a rule over the range 1 to N leaves the original alone");
        check(near(copiesOnly.group(1).translate.z, 0D) && near(copiesOnly.group(COPIES - 1).translate.z, 0D), "the same rule switches the copies off");

        /* The target set of the Limb scope is a target too: the base transform joins the overlay only for the copies */
        Setup reach = new Setup(true);
        VariableRule join = new VariableRule("join");

        reach.overlay.targetFilter.scope.set(ModifierScope.LIMB.id);
        reach.overlay.channel("translate_x").set(2F);
        reach.variables.rules.getAllTyped().get(0).enabled.set(false);
        join.targetModifier.set(reach.overlay.instanceId.get());
        join.targetParam.set(ModifierTargetWeights.TARGETS_PARAM);
        join.mode.set(RuleMode.RANGE.id);
        join.from.set(1);
        join.to.set(COPIES);
        join.limbs.set(LimbTarget.SELF_SEGMENT);
        reach.variables.rules.addRule(join);

        check(near(reach.group(0).translate.x, 0D), "limb scope with a rule that adds the base transform for the copies: the original is not reached");
        check(near(reach.group(1).translate.x, 2D) && near(reach.group(COPIES - 1).translate.x, 2D), "the copies reach the base transform");

        Setup plain = new Setup(true);

        plain.overlay.targetFilter.scope.set(ModifierScope.LIMB.id);
        plain.overlay.targetFilter.targets.set(Set.of(LimbTarget.SELF_SEGMENT));
        plain.overlay.channel("translate_x").set(2F);
        plain.variables.rules.getAllTyped().get(0).enabled.set(false);
        check(near(plain.group(1).translate.x, 2D) && near(plain.group(0).translate.x, 2D), "limb scope with the base transform in its set reaches the original and the copies");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("OverlayTransformRulesCheck ok");
    }
}
