import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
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
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.List;
import java.util.Set;

/**
 * Checks the Replace modifier in the pose walk (MR3): the Form and Limb scopes, the envelope as a mix, the switch, the mask, the base
 * value ({@code var.value}), the value of a copy, the order against a Math modifier, a real walk, and what it does after a Trail (a
 * set relative to the identity, reduced to the deltas the copies receive).
 */
public class ReplacePoseCheck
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

    private static ReplaceModifier replace(String formula)
    {
        ReplaceModifier replace = new ReplaceModifier();

        replace.formula.set(formula);

        return replace;
    }

    private static ModifierEnv env(InstanceContext instance)
    {
        return new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, instance);
    }

    private static Transform based()
    {
        Transform transform = new Transform();

        transform.translate.set(1F, 2F, 3F);

        return transform;
    }

    private static PoseTarget form(Transform transform)
    {
        return new PoseTarget(null, transform, null, null, null, "", "");
    }

    private static void formScope()
    {
        ReplaceModifier replace = replace("10, 20, 30");
        Transform transform = based();

        replace.applyPose(form(transform), env(InstanceContext.ROOT));

        check(near(transform.translate.x, 10D) && near(transform.translate.y, 20D) && near(transform.translate.z, 30D), "in the Form scope the formula replaces the base value, by axis");

        replace.envelope.set(0.5F);

        Transform half = based();

        replace.applyPose(form(half), env(InstanceContext.ROOT));

        check(near(half.translate.x, 5.5D) && near(half.translate.y, 11D) && near(half.translate.z, 16.5D), "the envelope mixes from the base (0) to the formula (1)");

        replace.envelope.set(0F);

        Transform none = based();

        replace.applyPose(form(none), env(InstanceContext.ROOT));

        check(near(none.translate.x, 1D), "an envelope of 0 keeps the base");

        replace.envelope.set(1F);
        replace.enabled.set(false);

        Transform off = based();

        replace.applyPose(form(off), env(InstanceContext.ROOT));

        check(near(off.translate.x, 1D), "a modifier that is switched off keeps the base");

        replace.enabled.set(true);
        replace.muted.set(true);

        Transform muted = based();

        replace.applyPose(form(muted), env(InstanceContext.ROOT));

        check(near(muted.translate.x, 1D), "and one that is muted");

        replace.muted.set(false);

        Transform nested = based();

        replace.applyPose(new PoseTarget(null, nested, null, null, null, "bp/a/", ""), env(InstanceContext.ROOT));

        check(near(nested.translate.x, 1D), "the Form scope belongs to the owner form: a nested form is not replaced");

        ReplaceModifier scale = replace("2");

        scale.componentMask.setSelected(List.of("scale_x"));

        Transform scaled = based();

        scale.applyPose(form(scaled), env(InstanceContext.ROOT));

        check(near(scaled.scale.x, 2D) && near(scaled.scale.y, 1D) && near(scaled.translate.x, 1D), "only the components of the mask are replaced, and a scale is replaced by the factor");

        Transform kept = based();

        replace("var.value").applyPose(form(kept), env(InstanceContext.ROOT));

        check(near(kept.translate.x, 1D) && near(kept.translate.y, 2D) && near(kept.translate.z, 3D), "a new Replace (formula var.value) changes nothing");
    }

    private static void baseValue()
    {
        Transform transform = based();

        replace("var.value * 2").applyPose(form(transform), env(InstanceContext.ROOT));

        check(near(transform.translate.x, 2D) && near(transform.translate.y, 4D) && near(transform.translate.z, 6D), "var.value is the base value of each component being written");

        ReplaceModifier mixed = replace("var.value * 2");

        mixed.envelope.set(0.5F);

        Transform half = based();

        mixed.applyPose(form(half), env(InstanceContext.ROOT));

        check(near(half.translate.x, 1.5D) && near(half.translate.z, 4.5D), "and the envelope mixes it with the base");

        Transform clamped = based();

        replace("clamp(var.value, 0, 1.5), 7, var.value").applyPose(form(clamped), env(InstanceContext.ROOT));

        check(near(clamped.translate.x, 1D) && near(clamped.translate.y, 7D) && near(clamped.translate.z, 3D), "each axis has its own expression, and may or may not read the base");

        ReplaceModifier turn = replace("var.value + 10");

        turn.componentMask.setSelected(List.of("rotate_y"));

        Transform rotated = new Transform();

        rotated.rotate.set(0F, 0.5F, 0F);
        rotated.rotationMode = Transform.RotationMode.EULER;
        turn.applyPose(form(rotated), env(InstanceContext.ROOT));

        check(near(Math.toDegrees(rotated.rotate.y), Math.toDegrees(0.5D) + 10D), "a rotation is read and written in degrees");
    }

    private static void limbScope()
    {
        ReplaceModifier replace = replace("9");

        replace.targetFilter.scope.set(ModifierScope.LIMB.id);
        replace.targetFilter.targets.set(Set.of(LimbTarget.boneId("head")));

        Pose pose = new Pose();
        Transform form = based();

        pose.get("head").translate.set(1F, 1F, 1F);
        pose.get("arm").translate.set(1F, 1F, 1F);
        replace.applyPose(new PoseTarget(null, form, pose, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(pose.get("head").translate.x, 9D) && near(pose.get("arm").translate.x, 1D), "in the Limb scope only the ticked bones are replaced");
        check(near(form.translate.x, 1D), "and the form is not");

        replace.targetFilter.targets.set(Set.of(LimbTarget.SELF_SEGMENT));

        Transform self = based();

        replace.applyPose(form(self), env(InstanceContext.ROOT));

        check(near(self.translate.x, 9D), "the base transform of the owner is the self target");
    }

    private static void copiesAndOrder()
    {
        ReplaceModifier replace = replace("var.index");
        InstanceContext copy = InstanceContext.builder(null, 3, 5).timeOffset(4D).build();
        Transform third = based();

        replace.applyPose(form(third), env(copy));

        check(near(third.translate.x, 3D), "a copy is replaced with the value of its own index");

        Transform transform = based();

        MathModifier math = new MathModifier();

        math.formula.set("1");
        math.applyPose(form(transform), env(InstanceContext.ROOT));
        replace("5").applyPose(form(transform), env(InstanceContext.ROOT));

        check(near(transform.translate.x, 5D), "a Replace after a Math hides it (stack order)");

        Transform other = based();

        replace("5").applyPose(form(other), env(InstanceContext.ROOT));
        math.applyPose(form(other), env(InstanceContext.ROOT));

        check(near(other.translate.x, 6D), "and a Math after a Replace adds to the replaced value");
    }

    private static void walk()
    {
        Form form = new LabelForm();
        ModifierStack stack = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        MathModifier math = new MathModifier();

        math.formula.set("1");
        stack.addModifier(math);
        stack.addModifier(replace("var.tick"));

        Transform transform = based();

        ModifierPosePlayback.applyToFormTransform(transform, form, ModifierKeyframeContext.FILM_REPLAY, maps, 5F, stack);

        check(near(transform.translate.x, 5D), "a real walk runs a Math and then a Replace in stack order, at the tick of the walk");
    }

    /** After a Trail the walk is made onto an empty pose and reduced to deltas: a Replace there is a set relative to the identity. */
    private static void afterTrail()
    {
        ReplaceModifier replace = replace("4, 0, 0");

        replace.targetFilter.scope.set(ModifierScope.LIMB.id);
        replace.targetFilter.targets.set(Set.of(LimbTarget.boneId("head")));

        Pose empty = new Pose();

        empty.get("head");
        replace.applyPose(new PoseTarget(null, null, empty, null, null, "", ""), env(InstanceContext.ROOT));

        CopyLimbDeltas deltas = CopyLimbDeltas.fromPose(empty);

        check(deltas.bones().containsKey("head") && near(deltas.bones().get("head").translate(0), 4D), "after a Trail a Replace becomes the delta that is added on every copy (a set from the identity)");

        ReplaceModifier half = replace("4");

        half.envelope.set(0.5F);

        Transform group = new Transform();

        half.applyPose(form(group), env(InstanceContext.ROOT));

        check(near(group.translate.x, 2D), "on the frame of the group it mixes from the identity by the envelope");

        ReplaceModifier base = replace("var.value + 1");

        Transform identity = new Transform();

        base.applyPose(form(identity), env(InstanceContext.ROOT));

        check(near(identity.translate.x, 1D), "and var.value reads the identity there");

        ReplaceModifier scale = replace("2");

        scale.componentMask.setSelected(List.of("scale_x"));
        scale.targetFilter.scope.set(ModifierScope.LIMB.id);
        scale.targetFilter.targets.set(Set.of(LimbTarget.boneId("head")));

        Pose scaled = new Pose();

        scaled.get("head");
        scale.applyPose(new PoseTarget(null, null, scaled, null, null, "", ""), env(InstanceContext.ROOT));

        check(near(CopyLimbDeltas.fromPose(scaled).bones().get("head").scale(0), 2D), "a scale becomes the factor the copy is multiplied by");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "replace-pose-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        formScope();
        baseValue();
        limbScope();
        copiesAndOrder();
        walk();
        afterTrail();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ReplacePoseCheck ok");
    }
}
