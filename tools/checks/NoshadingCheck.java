import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.rendering.soft.NoshadingPolicy;
import mchorse.bbs_mod.utils.pose.PoseTransform;

/** Checks the no shading rules and the limb flag of the pose transform (copy, add, lerp, equals, serialization). */
public class NoshadingCheck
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

    public static void main(String[] args)
    {
        check(!NoshadingPolicy.needsPostComposite(0.5F, false, true, true, false), "no flag, no deferral");
        check(!NoshadingPolicy.needsPostComposite(0.5F, true, true, false, false), "outside the Iris world pass");
        check(!NoshadingPolicy.needsPostComposite(0.5F, true, true, true, true), "never in the shadow pass");
        check(NoshadingPolicy.needsPostComposite(0.5F, true, true, true, false), "soft with the flag");
        check(NoshadingPolicy.needsPostComposite(1F, true, true, true, false), "opaque allowed by the setting");
        check(!NoshadingPolicy.needsPostComposite(1F, true, false, true, false), "opaque not allowed by the setting");
        check(NoshadingPolicy.needsPostComposite(0.5F, true, false, true, false), "soft always allowed");
        check(!NoshadingPolicy.needsPostComposite(0F, true, true, true, false), "invisible is never deferred");
        check(NoshadingPolicy.effectiveFlag(false, true) && NoshadingPolicy.effectiveFlag(true, false) && !NoshadingPolicy.effectiveFlag(false, false), "form or any limb");

        PoseTransform a = new PoseTransform();
        PoseTransform b = new PoseTransform();

        b.noshadingOpacity = true;

        check(!a.equals(b), "flag takes part in equals");
        check(a.isDefault() && !b.isDefault(), "default pose has no flag");

        PoseTransform copy = (PoseTransform) b.copy();

        check(copy.noshadingOpacity, "copy keeps the flag");

        MapType data = new MapType();

        b.toData(data);

        check(data.has("noshading_opacity"), "written when true");

        MapType off = new MapType();

        a.toData(off);

        check(!off.has("noshading_opacity"), "not written when false");

        PoseTransform read = new PoseTransform();

        read.fromData(data);

        check(read.noshadingOpacity, "read back");

        PoseTransform sum = new PoseTransform();

        sum.add(b);

        check(sum.noshadingOpacity, "add keeps a set flag");

        PoseTransform lerp = new PoseTransform();

        lerp.lerp(b, 0.4F);
        check(!lerp.noshadingOpacity, "lerp below half keeps the old flag");
        lerp.lerp(b, 0.6F);
        check(lerp.noshadingOpacity, "lerp past half takes the new flag");

        b.identity();
        check(!b.noshadingOpacity, "identity clears it");

        System.out.println(failures == 0 ? "ALL OK" : failures + " failures");
    }
}
