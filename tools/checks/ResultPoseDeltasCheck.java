import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.trail.TrailLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPhases;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import org.joml.Quaternionf;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks the pose of changes that stands for the modifiers after a Trail: the filter of the pose walk and its conversion to deltas. */
public class ResultPoseDeltasCheck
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

    private static ShakeModifier limbShake(float amount)
    {
        ShakeModifier shake = new ShakeModifier();

        shake.amount.set(amount);
        shake.targetFilter.scope.set(ModifierScope.LIMB.id);
        shake.targetFilter.targets.set(new HashSet<>(List.of("limb/head")));

        return shake;
    }

    private static Pose walk(Form form, java.util.function.Predicate<Modifier> accept)
    {
        Pose pose = new Pose();

        pose.get("head");
        pose.get("arm");

        ModifierPosePlayback.applyToPose(pose, form, ModifierKeyframeContext.FORM_DEFAULTS, null, 3.3F, null, accept);

        return pose;
    }

    public static void main(String[] args)
    {
        /* The conversion of a pose to deltas */
        Pose pose = new Pose();
        PoseTransform moved = pose.get("head");
        PoseTransform turned = pose.get("arm");
        PoseTransform scaled = pose.get("leg");

        pose.get("untouched");

        moved.translate.set(1F, 2F, 3F);
        turned.rotate.set((float) Math.toRadians(10D), (float) Math.toRadians(20D), (float) Math.toRadians(30D));
        scaled.scale.set(2F, 1F, 0.5F);

        TrailLimbDeltas deltas = TrailLimbDeltas.fromPose(pose);
        TrailLimbDeltas.Bone head = deltas.bones().get("head");
        TrailLimbDeltas.Bone arm = deltas.bones().get("arm");
        TrailLimbDeltas.Bone leg = deltas.bones().get("leg");

        check(deltas.bones().size() == 3 && !deltas.bones().containsKey("untouched"), "a bone the pose leaves alone is not in the deltas");
        check(head != null && near(head.translate(0), 1D) && near(head.translate(1), 2D) && near(head.translate(2), 3D) && near(head.scale(0), 1D), "the translation passes as it is");
        check(arm != null && near(arm.rotate(0), 10D) && near(arm.rotate(1), 20D) && near(arm.rotate(2), 30D), "the rotation goes from radians to degrees");
        check(leg != null && near(leg.scale(0), 2D) && near(leg.scale(1), 1D) && near(leg.scale(2), 0.5D) && near(leg.translate(0), 0D), "the scale is a factor");
        check(TrailLimbDeltas.fromPose(null).isEmpty() && TrailLimbDeltas.fromPose(new Pose()).isEmpty(), "no pose, no deltas");

        PoseTransform quaternion = new Pose().get("q");

        quaternion.setModeQuaternion();
        quaternion.quat.rotationZ((float) Math.toRadians(40D));

        Pose quaternionPose = new Pose();

        quaternionPose.transforms.put("q", quaternion);

        TrailLimbDeltas.Bone fromQuaternion = TrailLimbDeltas.fromPose(quaternionPose).bones().get("q");

        check(fromQuaternion != null && near(fromQuaternion.rotate(2), 40D), "a quaternion rotation is read as Euler angles");

        /* The rotation of a cubic group is in degrees: composing a delta keeps it */
        ModelGroup rotated = new ModelGroup("arm");

        rotated.current.rotate.set(30F, 0F, 0F);
        rotated.composeOrient(new Quaternionf().rotationX((float) Math.toRadians(10D)));

        check(near(Math.toDegrees(rotated.getOrient().angle()), 40D), "a delta composed on a group rotated 30 degrees gives 40 degrees");

        ModelGroup resting = new ModelGroup("head");

        resting.composeOrient(new Quaternionf());

        check(near(resting.getOrient().angle(), 0D), "a group without rotation stays at rest");

        /* The walk of the side after the Trail */
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "result-pose-deltas-check.json")));
        BBSSettings.modifiersEnabled.set(true);

        TrailModifier trail = new TrailModifier();
        ShakeModifier before = limbShake(1F);
        ShakeModifier after = limbShake(2F);
        Form form = new LabelForm();

        form.modifiers.add(before);
        form.modifiers.add(trail);
        form.modifiers.add(after);

        Set<Modifier> resultSide = TrailPhases.resultSide(List.of(before, trail, after), trail);
        TrailLimbDeltas all = TrailLimbDeltas.fromPose(walk(form, null));
        TrailLimbDeltas source = TrailLimbDeltas.fromPose(walk(form, TrailPhases.sourceOnly(resultSide)));
        TrailLimbDeltas result = TrailLimbDeltas.fromPose(walk(form, TrailPhases.resultOnly(resultSide)));
        TrailLimbDeltas nothing = TrailLimbDeltas.fromPose(walk(form, modifier -> false));

        check(!all.isEmpty() && nothing.isEmpty(), "the shakes move the limb and an empty filter moves nothing");
        check(!source.isEmpty() && !result.isEmpty() && all.bones().containsKey("head") && !all.bones().containsKey("arm"), "each side moves only the limb it targets");
        check(!sameBone(source, result, "head"), "the two sides give different deltas (each one has its own shake)");
        check(near(result.bones().get("head").translate(0) + source.bones().get("head").translate(0), all.bones().get("head").translate(0))
            || near(result.bones().get("head").rotate(0) + source.bones().get("head").rotate(0), all.bones().get("head").rotate(0))
            || near(result.bones().get("head").translate(1) + source.bones().get("head").translate(1), all.bones().get("head").translate(1)), "the two sides add up to the whole walk");

        if (failures > 0)
        {
            System.out.println("ResultPoseDeltasCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("ResultPoseDeltasCheck OK");
    }

    private static boolean sameBone(TrailLimbDeltas a, TrailLimbDeltas b, String bone)
    {
        return java.util.Arrays.equals(a.bones().get(bone).values(), b.bones().get(bone).values());
    }
}
