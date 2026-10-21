import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;

import org.joml.Matrix4f;

/** Checks the alpha a skinned mesh gets from the alpha of its bones. */
public class BobjSoftCheck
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
        /* Three vertices, four slots each: unused slots have weight 0 and index -1. */
        float[] weights = {
            1F, 0F, 0F, 0F,
            0.5F, 0.5F, 0F, 0F,
            0.5F, 0.25F, 0F, 0F
        };
        int[] bones = {
            0, -1, -1, -1,
            0, 1, -1, -1,
            0, 1, -1, -1
        };
        float[] neutral = {1F, 1F, 1F};

        check(BOBJVertexAlpha.isNeutral(neutral) && !BOBJVertexAlpha.isNeutral(new float[] {1F, 0.9F}), "neutral only when every bone is opaque");

        float[] out = new float[3];

        check(near(BOBJVertexAlpha.fill(weights, bones, neutral, out), 1F) && near(out[0], 1F) && near(out[1], 1F) && near(out[2], 1F), "opaque bones leave the mesh opaque");

        float[] translucent = {0.2F, 1F, 0F};

        check(near(BOBJVertexAlpha.of(weights, bones, 0, translucent), 0.2F), "a vertex on one bone takes its alpha");
        check(near(BOBJVertexAlpha.of(weights, bones, 1, translucent), 0.6F), "a vertex on two bones takes the mix by weight");
        check(near(BOBJVertexAlpha.of(weights, bones, 2, translucent), (0.5F * 0.2F + 0.25F * 1F) / 0.75F), "weights are normalized when they do not add up to one");
        check(near(BOBJVertexAlpha.fill(weights, bones, translucent, out), 0.2F), "the lowest alpha of the mesh is returned");

        float[] unused = {1F, 1F, 0F};

        check(near(BOBJVertexAlpha.fill(weights, bones, unused, out), 1F), "a translucent bone that deforms nothing does not count");
        check(near(BOBJVertexAlpha.of(new float[] {0F, 0F, 0F, 0F}, new int[] {-1, -1, -1, -1}, 0, translucent), 1F), "a vertex with no bone is opaque");
        check(near(BOBJVertexAlpha.of(new float[] {1F, 0F, 0F, 0F}, new int[] {7, -1, -1, -1}, 0, translucent), 1F), "a bone index outside the list is opaque");
        check(near(BOBJVertexAlpha.of(new float[] {1F, 0F, 0F, 0F}, new int[] {0, -1, -1, -1}, 0, new float[] {2F}), 1F) && near(BOBJVertexAlpha.of(new float[] {1F, 0F, 0F, 0F}, new int[] {0, -1, -1, -1}, 0, new float[] {-1F}), 0F), "the result stays between 0 and 1");

        check(near(BOBJVertexAlpha.lowestVisible(new float[] {0F, 0.4F, 1F}), 0.4F) && near(BOBJVertexAlpha.lowestVisible(new float[] {0F, 0F}), 1F), "hidden vertices are ignored when looking for the lowest visible alpha");
        check(near(BOBJVertexAlpha.gateAlpha(0.3F, 0.3F), 0.3F) && near(BOBJVertexAlpha.gateAlpha(1F, 1F), 1F), "the gate uses the lowest alpha when nothing is hidden");
        check(BOBJVertexAlpha.gateAlpha(0F, 1F) < 0.9F && near(BOBJVertexAlpha.gateAlpha(0F, 0.2F), 0.2F), "a mesh with hidden vertices counts as translucent and never writes depth");

        BOBJArmature armature = new BOBJArmature("rig");
        BOBJBone first = new BOBJBone(0, "root", "", new Matrix4f());
        BOBJBone second = new BOBJBone(1, "arm", "root", new Matrix4f());

        armature.addBone(second);
        armature.addBone(first);
        armature.initArmature();
        second.alpha = 0.3F;

        float[] alphas = BOBJVertexAlpha.boneAlphas(armature, null);

        check(alphas.length == 2 && near(alphas[0], 1F) && near(alphas[1], 0.3F), "bone alphas are listed by bone index");
        check(BOBJVertexAlpha.boneAlphas(armature, alphas) == alphas, "the array is reused when it fits");

        second.reset();

        check(near(second.alpha, 1F), "resetting a bone makes it opaque again");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("BobjSoftCheck OK");
    }
}
