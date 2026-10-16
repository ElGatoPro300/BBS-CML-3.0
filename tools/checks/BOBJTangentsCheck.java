import mchorse.bbs_mod.utils.iris.IrisUtils;

/** Uses Iris's actual tangent calculator on a triangle with distinct third-vertex Y and Z. */
public class BOBJTangentsCheck
{
    public static void main(String[] args)
    {
        float normal = (float) Math.sqrt(0.5D);
        float[] tangents = IrisUtils.calculateTangents(new float[12],
            new float[] {0F, 0F, 0F, 1F, 0F, 1F, 0F, 2F, 0F},
            new float[] {-normal, 0F, normal, -normal, 0F, normal, -normal, 0F, normal},
            new float[] {0F, 0F, 0F, 1F, 1F, 0F});

        for (int vertex = 0; vertex < 3; vertex++)
        {
            if (Math.abs(tangents[vertex * 4]) > 0.01F || Math.abs(tangents[vertex * 4 + 1] - 1F) > 0.01F || Math.abs(tangents[vertex * 4 + 2]) > 0.01F)
            {
                throw new AssertionError("Iris tangent uses the wrong triangle coordinates");
            }
        }

        System.out.println("PASS: actual Iris tangent calculation with third-vertex Z");
    }
}
