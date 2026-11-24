import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.Set;

/**
 * Checks the Math modifier in the pose walk (MR2): the Form and Limb scopes, the envelope and the switch, the mask, the value of a
 * copy, the order of two modifiers in a stack, and a real walk of a form with a context stack.
 */
public class MathPoseCheck
{
    private static final float EPS = 1.0E-4F;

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
        return Math.abs(a - b) < EPS;
    }

    private static MathModifier math(String formula)
    {
        MathModifier math = new MathModifier();

        math.formula.set(formula);

        return math;
    }

    private static ModifierEnv env(InstanceContext instance)
    {
        return new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, instance);
    }

    private static void formScope()
    {
        MathModifier math = math("1, 2, 3");
        Transform transform = new Transform();

        math.applyPose(new PoseTarget(null, transform, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(transform.translate.x, 1D) && near(transform.translate.y, 2D) && near(transform.translate.z, 3D), "in the Form scope the formula is added to the form transform, by axis");

        math.envelope.set(0.5F);

        Transform half = new Transform();

        math.applyPose(new PoseTarget(null, half, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(half.translate.x, 0.5D) && near(half.translate.y, 1D) && near(half.translate.z, 1.5D), "the envelope scales it");

        math.envelope.set(1F);
        math.enabled.set(false);

        Transform off = new Transform();

        math.applyPose(new PoseTarget(null, off, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(off.translate.x, 0D), "a modifier that is switched off adds nothing");

        math.enabled.set(true);
        math.muted.set(true);

        Transform muted = new Transform();

        math.applyPose(new PoseTarget(null, muted, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(muted.translate.x, 0D), "and one that is muted");

        math.muted.set(false);

        Transform nested = new Transform();

        math.applyPose(new PoseTarget(null, nested, null, null, null, "bp/a/", ""), env(InstanceContext.ROOT));

        check(near(nested.translate.x, 0D), "the Form scope belongs to the owner form: a nested form gets nothing");

        MathModifier scale = math("0.5");

        scale.componentMask.setSelected(java.util.List.of("scale_x"));

        Transform scaled = new Transform();

        scale.applyPose(new PoseTarget(null, scaled, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(scaled.scale.x, 1.5D) && near(scaled.translate.x, 0D), "only the components of the mask take the value");
    }

    private static void limbScope()
    {
        MathModifier math = math("1");

        math.targetFilter.scope.set(ModifierScope.LIMB.id);
        math.targetFilter.targets.set(Set.of(LimbTarget.boneId("head")));

        Pose pose = new Pose();
        Transform form = new Transform();

        pose.get("head");
        pose.get("arm");
        math.applyPose(new PoseTarget(null, form, pose, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(pose.get("head").translate.x, 1D) && near(pose.get("arm").translate.x, 0D), "in the Limb scope only the ticked bones move");
        check(near(form.translate.x, 0D), "and the form does not (its scope weight is 0, and its base is not ticked)");

        math.targetFilter.targets.set(Set.of(LimbTarget.SELF_SEGMENT));

        Transform self = new Transform();

        math.applyPose(new PoseTarget(null, self, null, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(self.translate.x, 1D), "the base transform of the owner is the self target");
    }

    private static void copies()
    {
        MathModifier math = math("var.index");
        InstanceContext copy = InstanceContext.builder(null, 3, 5).timeOffset(4D).build();
        Transform original = new Transform();
        Transform third = new Transform();

        math.applyPose(new PoseTarget(null, original, null, null, null, "", ""), env(InstanceContext.ROOT));
        math.applyPose(new PoseTarget(null, third, null, null, null, "", ""), env(copy));

        check(near(original.translate.x, 0D) && near(third.translate.x, 3D), "a copy gets the value of its own index");
    }

    private static void order()
    {
        MathModifier first = math("1");
        MathModifier second = math("2");
        Transform transform = new Transform();
        PoseTarget target = new PoseTarget(null, transform, null, null, null, "", "");

        first.applyPose(target, env(InstanceContext.ROOT));
        second.applyPose(target, env(InstanceContext.ROOT));

        check(near(transform.translate.x, 3D), "two Math modifiers add one after the other");

        MathModifier turn = math("0");

        turn.componentMask.setSelected(java.util.List.of("rotate_y"));
        turn.formula.set("1.5707964");

        Transform rotated = new Transform();
        PoseTarget rotatedTarget = new PoseTarget(null, rotated, null, null, null, "", "");

        turn.applyPose(rotatedTarget, env(InstanceContext.ROOT));
        math("1, 0, 0").applyPose(rotatedTarget, env(InstanceContext.ROOT));

        check(Math.abs(rotated.translate.x) < 0.01D && near(Math.abs(rotated.translate.z), 1D), "an addition after a rotation is composed in the running local frame, as the Shake does");
    }

    private static void walk()
    {
        Form form = new LabelForm();
        ModifierStack stack = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        stack.addModifier(math("1"));
        stack.addModifier(math("var.tick"));

        Transform transform = new Transform();

        ModifierPosePlayback.applyToFormTransform(transform, form, ModifierKeyframeContext.FILM_REPLAY, maps, 5F, stack);

        check(near(transform.translate.x, 6D), "a real walk of a form with a replay stack runs both modifiers in order, at the tick of the walk (1 + 5)");

        Transform none = new Transform();

        ModifierPosePlayback.applyToFormTransform(none, form, ModifierKeyframeContext.FILM_REPLAY, maps, 5F, new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY));

        check(near(none.translate.x, 0D), "and an empty stack adds nothing");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "math-pose-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        formScope();
        limbScope();
        copies();
        order();
        walk();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("MathPoseCheck ok");
    }
}
