import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftFacePolicy;
import mchorse.bbs_mod.rendering.soft.SoftInside;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.rendering.soft.SoftSortOrder;

import java.util.ArrayList;
import java.util.List;

/** Checks the pure soft transparency domain: policy, sort keys and order. */
public class SoftOpacityCheck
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
        return Math.abs(a - b) < 1.0E-9D;
    }

    public static void main(String[] args)
    {
        check(SoftOpacityPolicy.classify(0F) == SoftClass.HIDDEN, "alpha 0 is hidden");
        check(SoftOpacityPolicy.classify(0.001F) == SoftClass.HIDDEN, "min visible is still hidden");
        check(SoftOpacityPolicy.classify(0.5F) == SoftClass.SOFT, "half is soft");
        check(SoftOpacityPolicy.classify(0.998F) == SoftClass.SOFT, "just under live is soft");
        check(SoftOpacityPolicy.classify(0.999F) == SoftClass.OPAQUE, "live threshold is opaque");
        check(SoftOpacityPolicy.classify(1F) == SoftClass.OPAQUE, "one is opaque");
        check(near(SoftOpacityPolicy.effectiveAlpha(0.5F, 0.5F), 0.25D), "effective alpha multiplies");
        check(near(SoftOpacityPolicy.minVisibleBoneAlpha(1F, 0.4F, 0.8F), 0.4F), "lowest bone alpha");
        check(near(SoftOpacityPolicy.minVisibleBoneAlpha(1F, 0F, 0.0005F), 1D), "transparent anchors do not count");
        check(near(SoftOpacityPolicy.minVisibleBoneAlpha(), 1D), "no bones means one");
        check(SoftOpacityPolicy.writesDepth(0.2F) && !SoftOpacityPolicy.writesDepth(0F), "depth only when visible");

        SoftDrawSpec spec = SoftDrawSpec.forAlpha(0.5F, SoftSortKey.of(0D, 4D));

        check(spec.depthWrite() && spec.depthTest(), "spec follows the policy");

        check(near(SoftSortKey.lengthSq(1D, 2D, 2D), 9D), "length squared");
        check(near(SoftSortKey.lookDepth(0D, 0D, 5D, 0D, 0D, 1D, 0D, 0D, 1D), 4D), "look depth along z");
        check(near(SoftSortKey.lookDepth(3D, 0D, 1D, 0D, 0D, 1D, 0D, 0D, 1D), 0D), "sideways point has no depth");

        List<SoftSortKey> keys = new ArrayList<>(List.of(
            SoftSortKey.of(1D, 1D),
            SoftSortKey.of(0D, 1D),
            SoftSortKey.of(0D, 9D),
            SoftSortKey.of(0D, 4D).withTieBreak(2),
            SoftSortKey.of(0D, 4D).withTieBreak(1)
        ));

        keys.sort(SoftSortOrder.comparator());

        check(keys.get(0).distanceSq() == 9D && keys.get(0).renderDepth() == 0D, "farthest of the lowest depth first");
        check(keys.get(1).tieBreak() == 1 && keys.get(2).tieBreak() == 2, "tie-break lower first");
        check(keys.get(3).distanceSq() == 1D && keys.get(3).renderDepth() == 0D, "nearest of the lowest depth last");
        check(keys.get(4).renderDepth() == 1D, "higher render depth after everything");

        /* A 2x2 face in the plane z = 10, facing the camera at the origin, looking along z. */
        double[] o = {-1D, -1D, 10D};
        double[] u = {2D, 0D, 0D};
        double[] v = {0D, 2D, 0D};
        double[] camera = {0D, 0D, 0D};

        check(near(SoftSortKey.faceLookDepth(o, u, v, camera, new double[] {0D, 0D, 1D}), 10D), "ray through the face");
        /* The ray hits the plane far to the side: the point is clamped to the edge x = 1, y = 0. */
        check(near(SoftSortKey.faceLookDepth(o, u, v, camera, new double[] {1D, 0D, 0.2D}), 1D + 10D * 0.2D), "oblique ray clamps to the edge");
        check(near(SoftSortKey.faceLookDepth(o, u, v, camera, new double[] {0.5D, 0D, 0.5D}), 0.5D + 10D * 0.5D), "second clamped ray");
        /* Looking parallel to the face: the point of the face closest to the camera is used. */
        double parallel = SoftSortKey.faceLookDepth(o, u, v, camera, new double[] {1D, 0D, 0D});
        check(near(parallel, 0D), "parallel ray uses the closest point");

        /* The batch drains once, back to front, stable for equal keys. */
        SoftBatch<String> batch = new SoftBatch<>();

        batch.add(SoftDrawSpec.forAlpha(0.5F, SoftSortKey.of(0D, 1D)), "near");
        batch.add(SoftDrawSpec.forAlpha(0.5F, SoftSortKey.of(0D, 9D)), "far");
        batch.add(SoftDrawSpec.forAlpha(0.5F, SoftSortKey.of(0D, 4D)), "first");
        batch.add(SoftDrawSpec.forAlpha(0.5F, SoftSortKey.of(0D, 4D)), "second");

        List<SoftBatch.Entry<String>> drained = batch.drain();

        check(drained.size() == 4 && batch.isEmpty(), "drain empties the batch");
        check(drained.get(0).payload().equals("far") && drained.get(3).payload().equals("near"), "far first, near last");
        check(drained.get(1).payload().equals("first") && drained.get(2).payload().equals("second"), "equal keys keep submit order");
        check(batch.drain().isEmpty(), "second drain is empty");

        /* Bones: the class is the product of form and bone alpha. */
        check(SoftOpacityPolicy.classifyBone(1F, 0.5F) == SoftClass.SOFT, "soft bone in an opaque form");
        check(SoftOpacityPolicy.classifyBone(1F, 1F) == SoftClass.OPAQUE, "opaque bone");
        check(SoftOpacityPolicy.classifyBone(1F, 0F) == SoftClass.HIDDEN, "transparent bone is hidden");
        check(SoftOpacityPolicy.classifyBone(0.5F, 0.0015F) == SoftClass.HIDDEN, "product below the minimum is hidden");
        check(SoftOpacityPolicy.boneColorWritesDepth(1) && !SoftOpacityPolicy.boneColorWritesDepth(2), "a single soft bone writes depth");
        check(!SoftOpacityPolicy.needsDepthStamp(1) && SoftOpacityPolicy.needsDepthStamp(3), "several soft bones need the stamp");

        /* Faces: Iris follows the setting, no shaders follows the model culling. */
        check(SoftFacePolicy.decide(true, true, true) == SoftFaceMode.TWO_SIDED, "Iris with backfaces on");
        check(SoftFacePolicy.decide(true, false, false) == SoftFaceMode.ONE_SIDED, "Iris with backfaces off ignores culling");
        check(SoftFacePolicy.decide(false, true, false) == SoftFaceMode.TWO_SIDED, "no shaders, culling off shows back faces");
        check(SoftFacePolicy.decide(false, false, true) == SoftFaceMode.ONE_SIDED, "no shaders, culling on");
        check(SoftFacePolicy.decide(true, false, true, true) == SoftFaceMode.TWO_SIDED && SoftFacePolicy.decide(false, false, true, true) == SoftFaceMode.TWO_SIDED, "a camera inside a one-sided piece sees its faces from within");
        check(SoftFacePolicy.decide(true, false, true, false) == SoftFaceMode.ONE_SIDED && SoftFacePolicy.decide(true, true, true, true) == SoftFaceMode.TWO_SIDED, "outside, one-sided stays one-sided");

        float[] box = {-1F, 0F, -1F, 1F, 2F, 1F};

        check(SoftInside.contains(0F, 1F, 0F, box, 0, 0F) && !SoftInside.contains(1.5F, 1F, 0F, box, 0, 0F) && SoftInside.contains(1.01F, 1F, 0F, box, 0, 0.02F), "a point is inside the box of a limb, with a margin");
        check(!SoftInside.contains(0F, 0F, 0F, new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE}, 0, 0.02F), "an empty box contains nothing");

        /* Face key: comparable with a model root distance, pulled toward the camera by the bias. */
        double direct = SoftSortKey.faceDistanceSq(o, u, v, camera, new double[] {0D, 0D, 1D}, 0D);

        check(near(direct, 100D), "face straight ahead is at distance 10");
        check(near(SoftSortKey.faceDistanceSq(o, u, v, camera, new double[] {0D, 0D, 1D}, 0.5D), 9.5D * 9.5D), "bias pulls toward the camera");
        check(SoftSortKey.faceDistanceSq(o, u, v, camera, new double[] {0D, 0D, 1D}, 20D) == 0D, "bias never passes the camera");

        check(Math.abs(SoftOpacityPolicy.stampDistanceSq(4D, 0.5D) - 2.25D) < 0.0001D && SoftOpacityPolicy.stampDistanceSq(0.09D, 0.6D) == 0D, "the stamp sorts a little nearer than the nearest piece and never behind the camera");
        check(SoftOpacityPolicy.isNearlyOpaque(0.99F) && SoftOpacityPolicy.isNearlyOpaque(0.9F) && !SoftOpacityPolicy.isNearlyOpaque(0.89F), "nearly opaque from 90 percent");

        System.out.println(failures == 0 ? "ALL OK" : failures + " failures");
    }
}
