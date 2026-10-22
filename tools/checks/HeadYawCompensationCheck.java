import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.cubic.HeadYawCompensation;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;

/** Checks the turn of the head of a copy by the difference of body yaw, and that a baked pose remembers the offset it was baked with. */
public class HeadYawCompensationCheck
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

    public static void main(String[] args)
    {
        /* A cubic group: rotation in degrees */
        ModelGroup head = new ModelGroup("head");

        head.current.rotate.set(3F, 10F, 0F);
        HeadYawCompensation.apply(head, 5F);

        check(near(head.current.rotate.y, 15D) && near(head.current.rotate.x, 3D), "a cubic head turns its yaw by the difference, in degrees, and keeps its pitch");

        HeadYawCompensation.apply(head, 0F);
        HeadYawCompensation.apply(null, 5F);

        check(near(head.current.rotate.y, 15D), "no difference, or no head, changes nothing");

        /* A head that holds an orientation (IK): the yaw is turned in front of it */
        ModelGroup solved = new ModelGroup("head");

        solved.orient = new Quaternionf().rotationY((float) Math.toRadians(20D));
        HeadYawCompensation.apply(solved, 5F);

        check(near(Math.toDegrees(solved.orient.angle()), 25D), "a head with an orientation is turned in front of it");

        /* A BOBJ bone: rotation in radians */
        BOBJBone bone = new BOBJBone(0, "head", null, new Matrix4f());

        bone.transform.rotate.y = 0.1F;
        HeadYawCompensation.apply(bone, 5F);

        check(near(bone.transform.rotate.y, 0.1D + Math.toRadians(5D)), "a bone in radians turns by the same angle");

        /* A baked pose remembers the offset it was baked with, and blends it */
        ModelGroup group = new ModelGroup("head");
        BakedPose plain = BakedPose.capture(List.of(group));
        BakedPose first = BakedPose.capture(List.of(group), List.of(), 0F);
        BakedPose second = BakedPose.capture(List.of(group), List.of(), 10F);

        check(plain.bodyYawOffset() == 0F && second.bodyYawOffset() == 10F, "a baked pose keeps the body yaw offset of its draw (0 by default)");
        check(near(BakedPose.blend(first, second, 0.5D).bodyYawOffset(), 5D), "blending two baked poses blends the offset");

        if (failures > 0)
        {
            System.out.println("HeadYawCompensationCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("HeadYawCompensationCheck OK");
    }
}
