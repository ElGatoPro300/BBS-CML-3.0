import mchorse.bbs_mod.film.capture.VanillaBonePose;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

/** Checks how a vanilla bone angle becomes a pose transform and which bones are kept. */
public final class VanillaBonePoseCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        PoseTransform rest = VanillaBonePose.fromAngles(0.2F, 0.3F, 0.1F, 1F, 2F, 3F, 0.2F, 0.3F, 0.1F, 1F, 2F, 3F, 1F, 1F, 1F);

        expect("rest has no rotation", rest.rotate.x == 0F && rest.rotate.y == 0F && rest.rotate.z == 0F);
        expect("rest has no translation", rest.translate.x == 0F && rest.translate.y == 0F && rest.translate.z == 0F);
        expect("rest did not move", !VanillaBonePose.moved(rest));

        PoseTransform swing = VanillaBonePose.fromAngles(0F, 0F, 0F, 0F, 0F, 0F, 0.5F, -0.25F, 0.125F, 0F, 0F, 0F, 1F, 1F, 1F);

        expect("pitch changes sign", swing.rotate.x == -0.5F);
        expect("yaw changes sign", swing.rotate.y == 0.25F);
        expect("roll keeps its sign", swing.rotate.z == 0.125F);
        expect("a swing is kept", VanillaBonePose.worthKeeping(swing, false));

        PoseTransform twitch = VanillaBonePose.fromAngles(0F, 0F, 0F, 0F, 0F, 0F, 0.01F, 0F, 0F, 0F, 0F, 0F, 1F, 1F, 1F);

        expect("a twitch is not kept alone", !VanillaBonePose.worthKeeping(twitch, false));
        expect("a twitch is kept when forced", VanillaBonePose.worthKeeping(twitch, true));
        expect("no movement is never kept", !VanillaBonePose.worthKeeping(rest, true));

        PoseTransform grown = VanillaBonePose.fromAngles(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1.5F, 1F, 1F);

        expect("a scale is kept", VanillaBonePose.worthKeeping(grown, false));

        Pose a = new Pose();
        Pose b = new Pose();

        a.get("head").rotate.set(0.1F, 0F, 0F);
        b.get("head").rotate.set(0.1005F, 0F, 0F);

        expect("close poses are equal", VanillaBonePose.approximatelyEqual(a, b));

        b.get("head").rotate.set(0.2F, 0F, 0F);

        expect("far poses differ", !VanillaBonePose.approximatelyEqual(a, b));

        b.get("head").rotate.set(0.1F, 0F, 0F);
        b.get("body");

        expect("a bone more differs", !VanillaBonePose.approximatelyEqual(a, b));

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("VanillaBonePoseCheck passed");
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
