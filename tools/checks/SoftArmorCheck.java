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

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("SoftArmorCheck OK");
    }
}
