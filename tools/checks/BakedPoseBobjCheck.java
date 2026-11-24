import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.BakedPose;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Map;

/** Checks that the baked pose of a Trail copy keeps the bones of a BOBJ model (they have no groups). */
public class BakedPoseBobjCheck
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

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.0001F;
    }

    public static void main(String[] args)
    {
        BOBJArmature armature = new BOBJArmature("rig");
        BOBJBone root = new BOBJBone(0, "root", "", new Matrix4f());
        BOBJBone arm = new BOBJBone(1, "arm", "root", new Matrix4f());

        armature.addBone(arm);
        armature.addBone(root);
        armature.initArmature();

        arm.transform.translate.set(1F, 2F, 3F);
        arm.transform.rotate.set(0.5F, 0F, 0F);
        arm.alpha = 0.4F;
        arm.visible = false;
        arm.offset = new org.joml.Vector3f(0F, 1F, 0F);

        BakedPose pose = BakedPose.capture(List.of(), armature.orderedBones);

        check(pose.size() == 2, "a BOBJ pose keeps its bones, not an empty list of groups");

        armature.orderedBones.forEach(BOBJBone::reset);

        check(near(arm.alpha, 1F) && arm.visible && arm.transform.translate.x == 0F, "resetting clears the pose");
        check(pose.apply(List.of(), armature.orderedBones), "every bone has a baked entry");
        check(near(arm.transform.translate.y, 2F) && near(arm.transform.rotate.x, 0.5F), "the transform comes back");
        check(near(arm.alpha, 0.4F) && !arm.visible && arm.offset != null && near(arm.offset.y, 1F), "alpha, visibility and offset come back");

        arm.transform.translate.set(3F, 0F, 0F);

        BakedPose later = BakedPose.capture(List.of(), armature.orderedBones);
        BakedPose half = BakedPose.blend(pose, later, 0.5D);

        arm.transform.translate.set(0F, 0F, 0F);
        half.apply(List.of(), armature.orderedBones);

        check(near(arm.transform.translate.x, 2F), "two baked poses blend");

        BakedPose weighted = pose.filtered(Map.of("arm", 0.5F));

        weighted.apply(List.of(), armature.orderedBones);

        check(near(arm.alpha, 0.2F), "a limb weight scales the alpha of the bone");

        BOBJBone fresh = new BOBJBone(2, "fresh", "", new Matrix4f());
        Quaternionf delta = new Quaternionf().rotateY(0.5F);

        fresh.composeOrient(delta);

        check(fresh.orient != null && fresh.orient.equals(new Quaternionf().rotateY(0.5F), 0.0001F), "composing a rotation on a bone with no orientation keeps the rotation");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("BakedPoseBobjCheck OK");
    }
}
