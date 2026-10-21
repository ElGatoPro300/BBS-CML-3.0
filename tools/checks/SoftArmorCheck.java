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

        check(order[0] == SoftArmorPolicy.Layer.TRIM_INNER && order[1] == SoftArmorPolicy.Layer.BASE && order[2] == SoftArmorPolicy.Layer.TRIM_OUTER && order[3] == SoftArmorPolicy.Layer.GLINT, "layers far to near, glint last");
        check(SoftArmorPolicy.Layer.TRIM_INNER.faces() == SoftArmorPolicy.Faces.BACK && SoftArmorPolicy.Layer.TRIM_OUTER.faces() == SoftArmorPolicy.Faces.FRONT && SoftArmorPolicy.Layer.BASE.faces() == SoftArmorPolicy.Faces.BOTH, "faces per layer");
        check(SoftArmorPolicy.Layer.TRIM_INNER.scale() < 1F && SoftArmorPolicy.Layer.TRIM_OUTER.scale() > 1F, "shell scales");
        check(SoftArmorPolicy.Layer.TRIM_INNER.tieBreak() < SoftArmorPolicy.Layer.GLINT.tieBreak(), "tie-break follows the order");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("SoftArmorCheck OK");
    }
}
