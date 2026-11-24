import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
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
        BakedPose first = BakedPose.capture(List.of(group), List.of(), EntityAngleOffsets.NONE);
        BakedPose second = BakedPose.capture(List.of(group), List.of(), new EntityAngleOffsets(10F, 4F, 6F));

        check(plain.offsets().isNone() && second.offsets().bodyYaw() == 10F && second.offsets().headYaw() == 4F && second.offsets().pitch() == 6F, "a baked pose keeps the angle offsets of its draw (none by default)");
        check(near(BakedPose.blend(first, second, 0.5D).offsets().bodyYaw(), 5D) && near(BakedPose.blend(first, second, 0.5D).offsets().pitch(), 3D), "blending two baked poses blends the offsets");

        /* Head yaw and pitch of a copy: against the body yaw for the yaw, and with the flipped sign for the pitch */
        ModelGroup turned = new ModelGroup("head");

        turned.current.rotate.set(8F, 20F, 0F);
        HeadYawCompensation.apply(turned, false, new EntityAngleOffsets(5F, 2F, 3F));

        check(near(turned.current.rotate.y, 23D) && near(turned.current.rotate.x, 5D), "the head yaw turns by body minus head, the pitch against its offset");

        ModelGroup flipped = new ModelGroup("head");

        HeadYawCompensation.apply(flipped, true, new EntityAngleOffsets(0F, 0F, 3F));

        check(near(flipped.current.rotate.x, 3D), "a rig that faces the other way flips the pitch");
        HeadYawCompensation.apply(flipped, true, EntityAngleOffsets.NONE);
        check(near(flipped.current.rotate.x, 3D), "no offsets, no turn");

        if (failures > 0)
        {
            System.out.println("HeadYawCompensationCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("HeadYawCompensationCheck OK");
    }
}
