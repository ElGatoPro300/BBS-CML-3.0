import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;

/** Checks the soft armor rules: when it is soft, depth, the glint cut-off and factor, and the layer order. */
public class SoftArmorCheck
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
        check(!SoftArmorPolicy.isSoft(1F) && !SoftArmorPolicy.isSoft(0.9995F), "opaque forms keep the live path");
        check(SoftArmorPolicy.isSoft(0.5F) && SoftArmorPolicy.isSoft(0.95F), "below 99.9 % is soft");
        check(!SoftArmorPolicy.isSoft(0F) && !SoftArmorPolicy.isVisible(0F), "invisible is not drawn");
        check(SoftArmorPolicy.isVisible(0.01F), "faint is drawn");
        check(SoftArmorPolicy.writesDepth(0.95F) && !SoftArmorPolicy.writesDepth(0.5F), "depth only when nearly opaque");
        check(!SoftArmorPolicy.glintVisible(0.04F) && SoftArmorPolicy.glintVisible(0.05F), "glint cut-off");
        check(SoftArmorPolicy.glintFactor(0.04F) == 0F && Math.abs(SoftArmorPolicy.glintFactor(0.25F) - 0.5F) < 0.0001F && SoftArmorPolicy.glintFactor(1F) == 1F, "glint factor is the square root");

        SoftArmorPolicy.Layer[] order = SoftArmorPolicy.Layer.values();

        check(order[0] == SoftArmorPolicy.Layer.BASE_BACK && order[1] == SoftArmorPolicy.Layer.TRIM_INNER && order[2] == SoftArmorPolicy.Layer.BASE_FRONT && order[3] == SoftArmorPolicy.Layer.TRIM_OUTER && order[4] == SoftArmorPolicy.Layer.GLINT, "layers far to near, glint last");
        check(SoftArmorPolicy.Layer.BASE_BACK.isFar() && SoftArmorPolicy.Layer.TRIM_INNER.isFar() && !SoftArmorPolicy.Layer.BASE_FRONT.isFar() && !SoftArmorPolicy.Layer.TRIM_OUTER.isFar() && !SoftArmorPolicy.Layer.GLINT.isFar(), "far and near layers");
        check(SoftArmorPolicy.Layer.TRIM_INNER.scale() < 1F && SoftArmorPolicy.Layer.TRIM_OUTER.scale() > 1F, "shell scales");
        check(SoftArmorPolicy.Layer.BASE_BACK.tieBreak() < SoftArmorPolicy.Layer.GLINT.tieBreak(), "tie-break follows the order");
        check(SoftArmorPolicy.Layer.BASE_BACK.reversesWinding() != SoftArmorPolicy.Layer.BASE_FRONT.reversesWinding(), "exactly one side is written backwards");
        check(SoftArmorPolicy.sortDistance(SoftArmorPolicy.Layer.BASE_BACK, 10D, 1D) > 10D && SoftArmorPolicy.sortDistance(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 1D) < 10D, "far faces sort behind the center, near faces in front");
        check(SoftArmorPolicy.sortDistance(SoftArmorPolicy.Layer.BASE_FRONT, 0.5D, 1D) == 0D, "the distance never goes negative");

        double nan = Double.NaN;
        double[] none = new double[0];

        check(SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 2D, 4D, nan, nan, none) == 64D && SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_BACK, 10D, 2D, 4D, nan, nan, none) == 144D, "own geometry when nothing is enclosed");
        check(SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_BACK, 10D, 2D, 4D, 90D, 110D, none) == 144D && SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_BACK, 10D, 2D, 4D, 90D, 200D, none) == 200D, "far faces stay behind the farthest enclosed piece");
        check(SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 2D, 4D, 90D, 110D, none) == 64D && SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 2D, 4D, 40D, 110D, none) == 40D, "near faces stay in front of the nearest enclosed piece");

        /* A piece of another bone at squared distance 100 (10) lies inside the span 6..14 of the cube: the armor takes the order its limb (at 110, farther) has with it, so it stays behind it. */
        double near = SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 2D, 4D, 110D, 110D, new double[] {100D});

        check(near > 100D, "an ambiguous neighbor is ordered like the limb orders it (limb behind it)");

        /* Same neighbor but the limb is in front of it (at 90): the armor stays in front of it. */
        double front = SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_BACK, 10D, 2D, 4D, 90D, 90D, new double[] {100D});

        check(front < 100D, "an ambiguous neighbor is ordered like the limb orders it (limb in front)");

        /* A neighbor outside the span (squared distance 400) does not matter: the geometry of the armor decides. */
        check(SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_FRONT, 10D, 2D, 4D, 90D, 110D, new double[] {400D}) == 64D, "a neighbor outside the span is ignored");
        check(SoftArmorPolicy.layerTieBreak(SoftArmorPolicy.Layer.TRIM_INNER, true) < 0 && SoftArmorPolicy.layerTieBreak(SoftArmorPolicy.Layer.BASE_FRONT, true) > 1 && SoftArmorPolicy.layerTieBreak(SoftArmorPolicy.Layer.BASE_FRONT, false) == SoftArmorPolicy.Layer.BASE_FRONT.tieBreak(), "tie-breaks bracket the limb draws only when enclosing");
        check(!SoftArmorPolicy.MODEL_WINDING_FLIPPED && SoftArmorPolicy.Layer.BASE_BACK.reversesWinding() && !SoftArmorPolicy.Layer.BASE_FRONT.reversesWinding() && SoftArmorPolicy.Layer.TRIM_INNER.reversesWinding() && !SoftArmorPolicy.Layer.TRIM_OUTER.reversesWinding(), "only the far layers are written backwards");

        /* Glint rectangles: a 4x3 region with a hole, covered once and only where opaque. */
        boolean[] texels = {
            true, true, true, true,
            true, false, false, true,
            true, true, true, true
        };
        boolean[] covered = new boolean[texels.length];
        int rects = 0;

        for (int[] r : mchorse.bbs_mod.rendering.armor.GlintTexelRects.merge(texels, 4, 3, 0, 0, 4, 3))
        {
            rects += 1;

            for (int y = r[1]; y < r[3]; y++)
            {
                for (int x = r[0]; x < r[2]; x++)
                {
                    check(texels[y * 4 + x] && !covered[y * 4 + x], "a glint rectangle covers only opaque texels, once");
                    covered[y * 4 + x] = true;
                }
            }
        }

        boolean all = true;

        for (int i = 0; i < texels.length; i++)
        {
            all &= texels[i] == covered[i];
        }

        check(all && rects <= 4, "the glint rectangles cover every opaque texel with few rectangles");
        check(mchorse.bbs_mod.rendering.armor.GlintTexelRects.merge(texels, 4, 3, 1, 1, 3, 2).isEmpty(), "a region with no opaque texel has no rectangle");

        check(SoftArmorPolicy.armorAlpha(false, false, 0.5F, 0.5F) == 1F, "armor stays opaque when neither the form nor the limb asks");
        check(Math.abs(SoftArmorPolicy.armorAlpha(true, false, 0.5F, 0.5F) - 0.25F) < 0.0001F && Math.abs(SoftArmorPolicy.armorAlpha(false, true, 0.5F, 1F) - 0.5F) < 0.0001F, "armor takes the opacity of the form times the alpha of its limb when asked by either");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("SoftArmorCheck OK");
    }
}
