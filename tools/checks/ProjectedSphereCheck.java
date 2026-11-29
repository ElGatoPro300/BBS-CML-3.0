import mchorse.bbs_mod.utils.ProjectedSphere;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Run with python tools/check_java_fixture.py ProjectedSphereCheck after compiling. */
public class ProjectedSphereCheck
{
    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void checkSurface(Matrix4f mvp)
    {
        Vector3f center = mvp.transformProject(new Vector3f());
        float bound = ProjectedSphere.screenRadius(mvp, 1F, 800F, 450F);

        for (int latitude = 1; latitude < 18; latitude++)
        {
            double phi = Math.PI * latitude / 18D;

            for (int longitude = 0; longitude < 72; longitude++)
            {
                double theta = Math.PI * longitude / 36D;
                Vector3f point = new Vector3f((float) (Math.sin(phi) * Math.cos(theta)),
                    (float) Math.cos(phi), (float) (Math.sin(phi) * Math.sin(theta)));
                Vector3f screen = mvp.transformProject(new Vector3f(point));
                Vector3f inside = mvp.transformProject(point.mul(0.999F));

                check(ProjectedSphere.contains(mvp, 1F, inside.x, inside.y), "Visible sphere surface lost at " + inside);
                check(Math.hypot((screen.x - center.x) * 400D, (screen.y - center.y) * 225D) <= bound + 0.01D,
                    "Highlight bounds cropped the sphere");
            }
        }
    }

    public static void main(String[] args)
    {
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(60D), 800F / 450F, 0.1F, 100F);
        Matrix4f diagonal = new Matrix4f(projection).lookAt(4F, 4F, 4F, 0F, 0F, 0F, 0F, 1F, 0F);
        Vector3f center = diagonal.transformProject(new Vector3f());
        float oldRadius = 0F;

        for (Vector3f axis : new Vector3f[] {new Vector3f(1F, 0F, 0F), new Vector3f(0F, 1F, 0F), new Vector3f(0F, 0F, 1F)})
        {
            Vector3f edge = diagonal.transformProject(axis);
            oldRadius = Math.max(oldRadius, (float) Math.hypot((edge.x - center.x) * 400D, (edge.y - center.y) * 225D));
        }

        Vector3f missed = diagonal.transformProject(new Vector3f(0.95F / (float) Math.sqrt(2D), 0F, -0.95F / (float) Math.sqrt(2D)));
        check(Math.hypot((missed.x - center.x) * 400D, (missed.y - center.y) * 225D) > oldRadius,
            "Fixture must reproduce a dead zone in the old three-axis radius");
        check(ProjectedSphere.contains(diagonal, 1F, missed.x, missed.y), "Regression: diagonal camera dead zone");
        checkSurface(diagonal);
        checkSurface(new Matrix4f(projection).translate(2F, -0.5F, -5F).rotateXYZ(0.4F, 0.8F, 1.2F).scale(1.3F, 0.6F, 1.1F));
        checkSurface(new Matrix4f().ortho(-4F, 4F, -3F, 3F, 0.1F, 100F).translate(1F, 0.5F, -5F).rotateXYZ(0.6F, 0.9F, 0.3F));

        Matrix4f front = new Matrix4f(projection).translate(0F, 0F, -5F);
        check(!ProjectedSphere.contains(front, 1F, 0.9F, 0.9F), "Outside cursor must miss");
        check(!ProjectedSphere.contains(new Matrix4f(projection).translate(0F, 0F, 5F), 1F, 0F, 0F), "Sphere behind camera must miss");
        check(!ProjectedSphere.contains(new Matrix4f(projection).translate(0F, 0F, -200F), 1F, 0F, 0F), "Sphere beyond far plane must miss");
        check(!ProjectedSphere.contains(new Matrix4f().zero(), 1F, 0F, 0F), "Singular matrix must miss");
        check(!ProjectedSphere.contains(front, 0F, 0F, 0F), "Zero radius must miss");
        check(ProjectedSphere.contains(new Matrix4f(projection).translate(0F, 0F, -0.5F), 1F, 0F, 0F), "Near-plane intersection must work");
        check(Float.isInfinite(ProjectedSphere.screenRadius(new Matrix4f(projection).translate(0F, 0F, -0.5F), 1F, 800F, 450F)),
            "Eye-plane crossing must use viewport bounds");
        System.out.println("ProjectedSphereCheck passed: dead-zone regression, 3672 surface samples, perspective, orthographic, scale and clipping.");
    }
}
